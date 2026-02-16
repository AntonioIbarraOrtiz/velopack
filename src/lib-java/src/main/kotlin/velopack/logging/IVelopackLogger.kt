package velopack.logging

/**
 * Interface for Velopack diagnostic logging.
 */
fun interface IVelopackLogger {
    fun log(level: VelopackLogLevel, message: String?, exception: Throwable?)
}

// -- Extension functions for convenient logging --

fun IVelopackLogger.trace(message: String) = log(VelopackLogLevel.Trace, message, null)
fun IVelopackLogger.trace(ex: Throwable, message: String) = log(VelopackLogLevel.Trace, message, ex)

fun IVelopackLogger.debug(message: String) = log(VelopackLogLevel.Debug, message, null)
fun IVelopackLogger.debug(ex: Throwable, message: String) = log(VelopackLogLevel.Debug, message, ex)

fun IVelopackLogger.info(message: String) = log(VelopackLogLevel.Information, message, null)
fun IVelopackLogger.info(ex: Throwable, message: String) = log(VelopackLogLevel.Information, message, ex)

fun IVelopackLogger.warn(message: String) = log(VelopackLogLevel.Warning, message, null)
fun IVelopackLogger.warn(ex: Throwable, message: String) = log(VelopackLogLevel.Warning, message, ex)

fun IVelopackLogger.error(message: String) = log(VelopackLogLevel.Error, message, null)
fun IVelopackLogger.error(ex: Throwable, message: String) = log(VelopackLogLevel.Error, message, ex)

fun IVelopackLogger.critical(message: String) = log(VelopackLogLevel.Critical, message, null)
fun IVelopackLogger.critical(ex: Throwable, message: String) = log(VelopackLogLevel.Critical, message, ex)
