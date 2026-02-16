package velopack.logging

/**
 * A no-op logger that discards all messages.
 */
object NullLogger : IVelopackLogger {
    override fun log(level: VelopackLogLevel, message: String?, exception: Throwable?) {
        // intentionally empty
    }
}
