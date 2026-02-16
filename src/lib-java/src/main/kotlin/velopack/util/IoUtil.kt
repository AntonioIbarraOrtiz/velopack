package velopack.util

import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

/**
 * File I/O utility functions for Velopack.
 */
object IoUtil {

    /**
     * Calculate the SHA1 checksum of a file.
     */
    fun calculateFileSHA1(filePath: String): String = hashFile(filePath, "SHA-1")

    /**
     * Calculate the SHA256 checksum of a file.
     */
    fun calculateFileSHA256(filePath: String): String = hashFile(filePath, "SHA-256")

    /**
     * Move a file from [source] to [destination], optionally overwriting the destination.
     */
    fun moveFile(source: String, destination: String, overwrite: Boolean = false) {
        val src = File(source)
        val dst = File(destination)
        if (overwrite && dst.exists()) {
            dst.delete()
        }
        if (!src.renameTo(dst)) {
            // Fallback: copy then delete (handles cross-device moves)
            src.copyTo(dst, overwrite = overwrite)
            src.delete()
        }
    }

    /**
     * Delete a file or directory. If a directory, recursively deletes all contents.
     */
    fun deleteFileOrDirectoryHard(path: String) {
        val file = File(path)
        if (file.isDirectory) {
            file.deleteRecursively()
        } else {
            file.delete()
        }
    }

    /**
     * Retry an operation with exponential backoff.
     */
    inline fun <T> retry(
        maxAttempts: Int = 3,
        initialDelayMs: Long = 250,
        block: () -> T,
    ): T {
        var lastException: Throwable? = null
        var delay = initialDelayMs
        repeat(maxAttempts) { attempt ->
            try {
                return block()
            } catch (e: Throwable) {
                lastException = e
                if (attempt < maxAttempts - 1) {
                    Thread.sleep(delay)
                    delay *= 2
                }
            }
        }
        throw lastException!!
    }

    private fun hashFile(filePath: String, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        val buffer = ByteArray(8192)
        FileInputStream(filePath).use { fis ->
            var bytesRead: Int
            while (fis.read(buffer).also { bytesRead = it } != -1) {
                digest.update(buffer, 0, bytesRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
