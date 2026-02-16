package velopack.sources

import velopack.VelopackAsset
import velopack.VelopackAssetFeed
import velopack.logging.IVelopackLogger
import velopack.logging.debug
import velopack.logging.info
import velopack.util.HttpUtil
import java.util.UUID

/**
 * Retrieves updates from a simple web server using HTTP/HTTPS.
 *
 * The server is expected to serve a `releases.{channel}.json` file at the base URL.
 *
 * @param baseUrl The base URL where release feeds and packages are hosted.
 */
class SimpleWebSource(
    private val baseUrl: String,
) : IUpdateSource {

    private val normalizedBaseUrl = baseUrl.trimEnd('/')

    override suspend fun getReleaseFeed(
        logger: IVelopackLogger,
        appId: String?,
        channel: String,
        stagingId: UUID?,
        latestLocalRelease: VelopackAsset?,
    ): VelopackAssetFeed {
        val feedUrl = "$normalizedBaseUrl/releases.$channel.json"
        logger.info("Downloading release feed from: $feedUrl")

        val json = HttpUtil.downloadString(feedUrl)
        logger.debug("Release feed downloaded (${json.length} bytes).")

        return VelopackAssetFeed.fromJson(json)
    }

    override suspend fun downloadReleaseEntry(
        logger: IVelopackLogger,
        releaseEntry: VelopackAsset,
        localFile: String,
        progress: (Int) -> Unit,
    ) {
        val fileUrl = "$normalizedBaseUrl/${releaseEntry.fileName}"
        logger.info("Downloading release: $fileUrl -> $localFile")
        HttpUtil.downloadFile(fileUrl, localFile, progress)
    }
}
