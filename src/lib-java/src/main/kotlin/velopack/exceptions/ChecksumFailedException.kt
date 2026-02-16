package velopack.exceptions

/**
 * Represents an error that occurs when a package does not match its expected SHA checksum.
 */
class ChecksumFailedException(
    /** The path of the file which failed validation. */
    val filePath: String,
    message: String = "Checksum failed",
) : RuntimeException("$message ($filePath)")
