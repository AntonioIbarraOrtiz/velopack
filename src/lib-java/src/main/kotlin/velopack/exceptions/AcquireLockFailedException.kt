package velopack.exceptions

/**
 * Thrown when an exclusive lock for an application cannot be acquired. Usually this means
 * another instance of the application is running Velopack operations and the current
 * instance cannot proceed.
 */
class AcquireLockFailedException(
    message: String = DEFAULT_MESSAGE,
    cause: Throwable? = null,
) : RuntimeException(message, cause) {

    companion object {
        private const val DEFAULT_MESSAGE =
            "Failed to acquire exclusive lock file. Is another operation currently running?"
    }
}
