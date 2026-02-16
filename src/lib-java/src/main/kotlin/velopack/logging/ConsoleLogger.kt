package velopack.logging

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * A simple console logger that writes Velopack diagnostic messages to stdout/stderr.
 */
class ConsoleLogger(
    private val minLevel: VelopackLogLevel = VelopackLogLevel.Information,
) : IVelopackLogger {

    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    override fun log(level: VelopackLogLevel, message: String?, exception: Throwable?) {
        if (level < minLevel) return

        val timestamp = LocalDateTime.now().format(formatter)
        val levelTag = level.name.take(4).uppercase().padEnd(4)
        val text = buildString {
            append("[$timestamp $levelTag] ")
            if (message != null) append(message)
            if (exception != null) {
                if (message != null) append(" | ")
                append(exception)
            }
        }

        if (level >= VelopackLogLevel.Error) {
            System.err.println(text)
        } else {
            println(text)
        }
    }
}
