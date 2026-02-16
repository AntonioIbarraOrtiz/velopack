package velopack

import velopack.locators.IVelopackLocator
import velopack.locators.VelopackLocator
import velopack.logging.IVelopackLogger
import velopack.logging.debug
import velopack.logging.info
import java.io.File

/**
 * A static helper to assist in running the Update executable CLI commands.
 *
 * You probably should not invoke this directly; instead, use the relevant methods
 * on [UpdateManager], such as [UpdateManager.applyUpdatesAndRestart] or
 * [UpdateManager.applyUpdatesAndExit].
 */
object UpdateExe {

    /**
     * Runs Update executable with the 'start' command which will start the application.
     * Combined with [waitPid], this can be used to gracefully restart the application.
     *
     * @param locator The locator to find Update executable and packages directory.
     * @param waitPid Optionally wait for the specified process to exit before continuing.
     * @param startArgs The arguments to pass to the application when it is restarted.
     */
    fun start(
        locator: IVelopackLocator? = null,
        waitPid: Long = 0,
        startArgs: Array<String>? = null,
    ) {
        val loc = locator ?: VelopackLocator.current
        val args = mutableListOf("start")

        if (waitPid > 0) {
            args.add("--waitPid")
            args.add(waitPid.toString())
        }

        if (startArgs != null && startArgs.isNotEmpty()) {
            args.add("--")
            args.addAll(startArgs)
        }

        startUpdateExe(loc.log, loc, args)
    }

    /**
     * Runs Update executable in the current working directory to apply updates,
     * optionally restarting the application.
     *
     * @param locator The locator to find Update executable and packages directory.
     * @param toApply The update package to apply, can be null to auto-detect.
     * @param silent If true, no dialogs will be shown during the update process.
     * @param waitPid Optionally wait for the specified process to exit before continuing.
     * @param restart If true, restarts the application after updates are applied.
     * @param restartArgs The arguments to pass to the application when restarted.
     */
    fun apply(
        locator: IVelopackLocator? = null,
        toApply: VelopackAsset? = null,
        silent: Boolean = false,
        waitPid: Long = 0,
        restart: Boolean = true,
        restartArgs: Array<String>? = null,
    ) {
        val loc = locator ?: VelopackLocator.current
        val args = mutableListOf<String>()

        if (silent) args.add("--silent")
        args.add("apply")

        val entry = toApply ?: loc.getLatestLocalFullPackage()
        if (entry != null && loc.packagesDir != null) {
            val pkg = File(loc.packagesDir!!, entry.fileName)
            if (pkg.exists()) {
                args.add("--package")
                args.add(pkg.absolutePath)
            }
        }

        if (waitPid > 0) {
            args.add("--waitPid")
            args.add(waitPid.toString())
        }

        if (!restart) args.add("--norestart")

        if (restart && restartArgs != null && restartArgs.isNotEmpty()) {
            args.add("--")
            args.addAll(restartArgs)
        }

        val process = startUpdateExe(loc.log, loc, args)

        Thread.sleep(500)
        if (!process.isAlive) {
            throw RuntimeException("Update.exe process exited too soon (${process.exitValue()}).")
        }
    }

    private fun startUpdateExe(logger: IVelopackLogger, locator: IVelopackLocator, args: List<String>): Process {
        val exePath = locator.updateExePath
            ?: throw RuntimeException("Update executable not found.")

        logger.debug("Running: $exePath ${args.joinToString(" ")}")

        val pb = ProcessBuilder(listOf(exePath) + args)
            .directory(File(exePath).parentFile)
            .redirectErrorStream(true)

        val process = pb.start()
        logger.info("Update executable launched successfully.")
        return process
    }
}
