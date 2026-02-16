package velopack.sources

import velopack.VelopackAsset
import velopack.VelopackAssetFeed
import velopack.logging.IVelopackLogger
import java.util.UUID

/**
 * Abstraction for finding and downloading updates from a package source / repository.
 *
 * An implementation may copy a file from a local repository, download from a web address,
 * or even use third party services and parse proprietary data to produce a package feed.
 */
interface IUpdateSource {

    /**
     * Retrieve the list of available remote releases from the package source. These releases
     * can subsequently be downloaded with [downloadReleaseEntry].
     *
     * @param logger The logger to use for any diagnostic messages.
     * @param appId The application identifier.
     * @param channel Release channel to filter packages by.
     * @param stagingId A persistent user-id, used for calculating whether a specific
     *   release should be available to this user or not.
     * @param latestLocalRelease The latest / current local release. If specified,
     *   metadata from this package may be provided to the remote server.
     * @return A [VelopackAssetFeed] of available releases.
     */
    suspend fun getReleaseFeed(
        logger: IVelopackLogger,
        appId: String?,
        channel: String,
        stagingId: UUID? = null,
        latestLocalRelease: VelopackAsset? = null,
    ): VelopackAssetFeed

    /**
     * Download the specified [VelopackAsset] to the provided local file path.
     *
     * @param logger The logger to use for any diagnostic messages.
     * @param releaseEntry The release to download.
     * @param localFile The path on the local disk to store the file.
     * @param progress This callback will be executed with values from 0-100.
     */
    suspend fun downloadReleaseEntry(
        logger: IVelopackLogger,
        releaseEntry: VelopackAsset,
        localFile: String,
        progress: (Int) -> Unit,
    )
}
