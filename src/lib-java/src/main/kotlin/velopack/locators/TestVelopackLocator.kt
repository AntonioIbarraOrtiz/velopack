package velopack.locators

import velopack.SemanticVersion
import velopack.VelopackAsset
import velopack.VelopackAssetType
import velopack.logging.IVelopackLogger
import velopack.logging.NullLogger
import java.io.File
import java.util.UUID

/**
 * A test/mock locator that allows you to provide custom values for all paths and metadata.
 * Useful for unit testing without needing a real Velopack installation.
 *
 * ## Usage
 *
 * ```kotlin
 * val locator = TestVelopackLocator(
 *     appId = "com.example.myapp",
 *     currentVersion = SemanticVersion.parse("1.0.0"),
 *     packagesDir = "/tmp/test-packages",
 * )
 * val manager = UpdateManager(source, locator = locator)
 * ```
 */
class TestVelopackLocator(
    override val appId: String? = null,
    override val rootAppDir: String? = null,
    override val packagesDir: String? = null,
    override val appContentDir: String? = null,
    override val appTempDir: String? = null,
    override val updateExePath: String? = null,
    override val currentlyInstalledVersion: SemanticVersion? = null,
    override val thisExeRelativePath: String? = null,
    override val channel: String? = null,
    override val log: IVelopackLogger = NullLogger,
    override val isPortable: Boolean = false,
    override val processExePath: String = "",
    override val processId: Long = 0,
    private val localPackages: List<VelopackAsset> = emptyList(),
    private val stagingId: UUID? = null,
) : IVelopackLocator {

    override fun getLocalPackages(): List<VelopackAsset> = localPackages

    override fun getLatestLocalFullPackage(): VelopackAsset? =
        localPackages
            .filter { it.type == VelopackAssetType.Full }
            .maxByOrNull { it.version }

    override fun getLocalPackagePath(asset: VelopackAsset): String =
        File(packagesDir ?: "packages", asset.fileName).absolutePath

    override fun getOrCreateStagedUserId(): UUID? = stagingId
}
