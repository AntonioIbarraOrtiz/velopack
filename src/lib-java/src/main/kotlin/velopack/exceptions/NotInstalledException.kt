package velopack.exceptions

/**
 * Thrown when an operation cannot be performed in an application that is not installed.
 */
class NotInstalledException(
    message: String = DEFAULT_MESSAGE,
    cause: Throwable? = null,
) : RuntimeException(message, cause) {

    companion object {
        private const val DEFAULT_MESSAGE =
            "This operation cannot be performed in an application that is not installed. " +
                "Please install the application and try again."
    }
}
