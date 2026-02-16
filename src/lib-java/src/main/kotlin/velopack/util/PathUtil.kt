package velopack.util

import java.io.File

/**
 * Path utility functions for Velopack.
 */
object PathUtil {

    /**
     * Returns true if two paths point to the same file location (case-insensitive on Windows).
     */
    fun fullPathEquals(a: String, b: String): Boolean {
        val fileA = File(a).canonicalFile
        val fileB = File(b).canonicalFile
        return fileA == fileB
    }

    /**
     * Returns the short OS name for the current platform.
     */
    fun getOsShortName(): String = when {
        isWindows -> "win"
        isMacOs -> "osx"
        isLinux -> "linux"
        else -> "unknown"
    }

    val isWindows: Boolean
        get() = System.getProperty("os.name").lowercase().contains("win")

    val isMacOs: Boolean
        get() = System.getProperty("os.name").lowercase().let {
            it.contains("mac") || it.contains("darwin")
        }

    val isLinux: Boolean
        get() = System.getProperty("os.name").lowercase().contains("linux")
}
