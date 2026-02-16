package velopack.util

import velopack.exceptions.AcquireLockFailedException
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock

/**
 * A file-based lock to prevent concurrent update operations.
 *
 * Usage:
 * ```
 * LockFile.acquire("/path/to/.velopack_lock").use {
 *     // perform update operations
 * }
 * ```
 */
class LockFile private constructor(
    private val file: RandomAccessFile,
    private val lock: FileLock,
) : Closeable {

    override fun close() {
        try { lock.release() } catch (_: Exception) { }
        try { file.close() } catch (_: Exception) { }
    }

    companion object {
        /**
         * Acquire an exclusive lock on the given file path.
         *
         * @throws AcquireLockFailedException if the lock cannot be acquired.
         */
        fun acquire(lockPath: String): LockFile {
            try {
                val parent = File(lockPath).parentFile
                if (parent != null && !parent.exists()) {
                    parent.mkdirs()
                }
                val raf = RandomAccessFile(lockPath, "rw")
                val lock = raf.channel.tryLock()
                    ?: throw AcquireLockFailedException()
                return LockFile(raf, lock)
            } catch (e: AcquireLockFailedException) {
                throw e
            } catch (e: Exception) {
                throw AcquireLockFailedException(cause = e)
            }
        }
    }
}
