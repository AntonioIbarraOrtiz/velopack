package velopack.locators

import velopack.SemanticVersion
import velopack.VelopackAsset
import velopack.VelopackAssetType
import velopack.logging.ConsoleLogger
import velopack.logging.IVelopackLogger
import velopack.logging.info
import velopack.util.IoUtil
import velopack.util.PathUtil
import java.io.File
import java.util.UUID

/**
 * Factory and holder for the current application's [IVelopackLocator].
 *
 * Call [getDefault] to create a platform-appropriate locator, or provide your own
 * via [setCurrent] for testing.
 */
object VelopackLocator {

    @Volatile
    private var _current: IVelopackLocator? = null

    /** Returns true if a current locator has been set. */
    val isCurrentSet: Boolean get() = _current != null

    /** The current locator instance. Creates a default one if not set. */
    val current: IVelopackLocator
        get() = _current ?: getDefault().also { _current = it }

    /** Set a custom locator (useful for testing). */
    fun setCurrent(locator: IVelopackLocator) {
        _current = locator
    }

    /** Create a default locator based on the current platform. */
    fun getDefault(logger: IVelopackLogger? = null): IVelopackLocator {
        return DefaultVelopackLocator(logger ?: ConsoleLogger())
    }
}

/**
 * A default locator that auto-detects paths based on the current working directory
 * and platform conventions.
 */
internal class DefaultVelopackLocator(
    override val log: IVelopackLogger,
) : IVelopackLocator {

    override val processExePath: String = ProcessHandle.current().info().command().orElse("")
    override val processId: Long = ProcessHandle.current().pid()

    private val rootDir: File? = detectRootDir()
    private val metadataDir: File? = rootDir

    override val appId: String? = readMetadata("id")
    override val rootAppDir: String? = rootDir?.absolutePath
    override val packagesDir: String? = rootDir?.let { File(it, "packages").absolutePath }
    override val appContentDir: String? = rootDir?.let { File(it, "current").absolutePath }
    override val appTempDir: String? = rootDir?.let { File(it, "temp").absolutePath }
    override val updateExePath: String? = detectUpdateExe()
    override val currentlyInstalledVersion: SemanticVersion? = readMetadata("version")?.let {
        SemanticVersion.tryParse(it)
    }
    override val thisExeRelativePath: String? = null
    override val channel: String? = readMetadata("channel")
    override val isPortable: Boolean = readMetadata("portable")?.toBoolean() ?: false

    override fun getLocalPackages(): List<VelopackAsset> {
        val pkgDir = packagesDir?.let { File(it) } ?: return emptyList()
        if (!pkgDir.isDirectory) return emptyList()

        return pkgDir.listFiles { f -> f.extension == "nupkg" }
            ?.mapNotNull { file -> parseLocalNupkg(file) }
            ?.sortedBy { it.version }
            ?: emptyList()
    }

    override fun getLatestLocalFullPackage(): VelopackAsset? {
        return getLocalPackages()
            .filter { it.type == VelopackAssetType.Full }
            .maxByOrNull { it.version }
    }

    override fun getLocalPackagePath(asset: VelopackAsset): String {
        return File(packagesDir ?: "packages", asset.fileName).absolutePath
    }

    override fun getOrCreateStagedUserId(): UUID? {
        val dir = metadataDir ?: return null
        val file = File(dir, ".velopack_staging_id")
        return try {
            if (file.exists()) {
                UUID.fromString(file.readText().trim())
            } else {
                val id = UUID.randomUUID()
                file.writeText(id.toString())
                id
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun detectRootDir(): File? {
        // Walk up from the process exe path looking for a Velopack metadata file
        var dir = File(processExePath).parentFile
        repeat(5) {
            if (dir == null) return null
            val sq = File(dir, "sq.version")
            if (sq.exists()) return dir
            dir = dir?.parentFile
        }
        return null
    }

    private fun detectUpdateExe(): String? {
        val root = rootDir ?: return null
        // Windows: Update.exe at root; Linux/macOS: UpdateNix in root
        val candidates = listOf(
            File(root, "Update.exe"),
            File(root, "UpdateNix"),
            File(root, "update"),
        )
        return candidates.firstOrNull { it.exists() }?.absolutePath
    }

    private fun readMetadata(key: String): String? {
        val root = rootDir ?: return null
        return try {
            val file = File(root, "sq.version")
            if (!file.exists()) return null
            val lines = file.readLines()
            when (key) {
                "id" -> lines.getOrNull(0)?.trim()
                "version" -> lines.getOrNull(1)?.trim()
                "channel" -> lines.getOrNull(2)?.trim()?.ifEmpty { null }
                "portable" -> lines.getOrNull(3)?.trim()
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseLocalNupkg(file: File): VelopackAsset? {
        val name = file.nameWithoutExtension
        // Attempt to parse version from filename pattern: {id}-{version}[-delta]
        val isDelta = VelopackAsset.isDeltaFile(file.name)
        val cleanName = if (isDelta) name.removeSuffix("-delta") else name

        val dashIdx = cleanName.indexOfFirst { it == '-' && cleanName.indexOf('.', cleanName.indexOf(it)) > 0 }
        if (dashIdx < 0) return null

        val versionStr = cleanName.substring(dashIdx + 1)
        val version = SemanticVersion.tryParse(versionStr) ?: return null
        val pkgId = cleanName.substring(0, dashIdx)

        return VelopackAsset(
            packageId = pkgId,
            version = version,
            type = if (isDelta) VelopackAssetType.Delta else VelopackAssetType.Full,
            fileName = file.name,
            sha1 = IoUtil.calculateFileSHA1(file.absolutePath),
            size = file.length(),
        )
    }
}
