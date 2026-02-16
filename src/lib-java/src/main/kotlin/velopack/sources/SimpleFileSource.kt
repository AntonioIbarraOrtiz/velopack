package velopack.sources

import velopack.VelopackAsset
import velopack.VelopackAssetFeed
import velopack.logging.IVelopackLogger
import velopack.logging.debug
import velopack.logging.info
import java.io.File
import java.util.UUID

/**
 * Retrieves updates from a local directory on disk.
 *
 * The directory is expected to contain a `releases.{channel}.json` file and the
 * corresponding .nupkg package files.
 *
 * @param directory The local directory where releases and packages are stored.
 */
class SimpleFileSource(
    private val directory: File,
) : IUpdateSource {

    init {
        require(directory.isDirectory) { "Path is not a valid directory: ${directory.absolutePath}" }
    }

    override suspend fun getReleaseFeed(
        logger: IVelopackLogger,
        appId: String?,
        channel: String,
        stagingId: UUID?,
        latestLocalRelease: VelopackAsset?,
    ): VelopackAssetFeed {
        val feedFile = File(directory, "releases.$channel.json")
        logger.info("Reading release feed from: ${feedFile.absolutePath}")

        if (!feedFile.exists()) {
            logger.debug("Release feed file not found: ${feedFile.absolutePath}")
            return VelopackAssetFeed()
        }

        val json = feedFile.readText(Charsets.UTF_8)
        logger.debug("Release feed read (${json.length} bytes).")
        return VelopackAssetFeed.fromJson(json)
    }

    override suspend fun downloadReleaseEntry(
        logger: IVelopackLogger,
        releaseEntry: VelopackAsset,
        localFile: String,
        progress: (Int) -> Unit,
    ) {
        val sourceFile = File(directory, releaseEntry.fileName)
        logger.info("Copying release: ${sourceFile.absolutePath} -> $localFile")

        if (!sourceFile.exists()) {
            throw RuntimeException("Release file not found: ${sourceFile.absolutePath}")
        }

        sourceFile.copyTo(File(localFile), overwrite = true)
        progress(100)
    }
}
