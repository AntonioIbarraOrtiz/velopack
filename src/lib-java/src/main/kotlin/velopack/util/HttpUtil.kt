package velopack.util

import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI

/**
 * HTTP utility functions for Velopack.
 */
object HttpUtil {

    /**
     * Returns true if the given string looks like an HTTP or HTTPS URL.
     */
    fun isHttpUrl(urlOrPath: String): Boolean {
        val lower = urlOrPath.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    /**
     * Download the content at [url] as a UTF-8 string.
     */
    fun downloadString(url: String): String {
        val connection = openConnection(url)
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.setRequestProperty("Accept", "application/json")

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw RuntimeException("HTTP request failed with status $responseCode: $url")
            }

            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Download a file from [url] to [localPath], reporting progress via the [progress] callback.
     */
    fun downloadFile(url: String, localPath: String, progress: (Int) -> Unit) {
        val connection = openConnection(url)
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 30_000
            connection.readTimeout = 120_000

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw RuntimeException("HTTP download failed with status $responseCode: $url")
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L
            val buffer = ByteArray(8192)

            connection.inputStream.use { input ->
                FileOutputStream(localPath).use { output ->
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        if (totalBytes > 0) {
                            val pct = ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                            progress(pct)
                        }
                    }
                }
            }
            progress(100)
        } finally {
            connection.disconnect()
        }
    }

    private fun openConnection(url: String): HttpURLConnection {
        val uri = URI(url)
        return uri.toURL().openConnection() as HttpURLConnection
    }
}
