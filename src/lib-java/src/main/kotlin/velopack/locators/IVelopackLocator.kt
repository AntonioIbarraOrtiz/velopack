package velopack.locators

import velopack.SemanticVersion
import velopack.VelopackAsset
import velopack.logging.IVelopackLogger
import java.util.UUID

/**
 * An interface describing where Velopack can find key folders and files.
 */
interface IVelopackLocator {

    /** The unique application Id. This is used in various app paths. */
    val appId: String?

    /** The root directory of the application. */
    val rootAppDir: String?

    /** The directory in which nupkg files are stored for this application. */
    val packagesDir: String?

    /** The directory in which versioned application files are stored. */
    val appContentDir: String?

    /** The temporary directory for this application. */
    val appTempDir: String?

    /** The path to the current Update executable or similar on other operating systems. */
    val updateExePath: String?

    /** The currently installed version of the application, or null if the app is not installed. */
    val currentlyInstalledVersion: SemanticVersion?

    /** The path from [appContentDir] to this executable. */
    val thisExeRelativePath: String?

    /** The release channel this package was built for. */
    val channel: String?

    /** The logging interface to use for Velopack diagnostic messages. */
    val log: IVelopackLogger

    /** True if this is a portable build, and settings should be self-contained. */
    val isPortable: Boolean

    /** The current process executable path. */
    val processExePath: String

    /** The current process ID. */
    val processId: Long

    /** Finds .nupkg files in the [packagesDir] and returns a list of assets. */
    fun getLocalPackages(): List<VelopackAsset>

    /** Finds the latest .nupkg file in the [packagesDir] or null if not found. */
    fun getLatestLocalFullPackage(): VelopackAsset?

    /**
     * Returns the full local path where a given asset would be stored.
     */
    fun getLocalPackagePath(asset: VelopackAsset): String

    /**
     * Unique identifier for this user, used to calculate whether this user is eligible
     * for staged roll outs.
     */
    fun getOrCreateStagedUserId(): UUID?
}
