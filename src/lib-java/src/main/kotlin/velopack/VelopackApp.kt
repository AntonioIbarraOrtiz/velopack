package velopack

import velopack.locators.IVelopackLocator
import velopack.locators.VelopackLocator
import velopack.logging.IVelopackLogger
import velopack.logging.error
import velopack.logging.info
import java.io.File

/**
 * A callback type for handling Velopack startup events.
 */
fun interface VelopackHook {
    fun invoke(version: SemanticVersion)
}

/**
 * VelopackApp helps you handle app activation events correctly.
 * This should be used as early as possible in your application startup code.
 *
 * ## Usage
 *
 * ```kotlin
 * fun main(args: Array<String>) {
 *     VelopackApp.build()
 *         .onFirstRun { version -> println("First run of $version!") }
 *         .onRestarted { version -> println("Restarted after update to $version") }
 *         .run()
 *
 *     // ... rest of your application
 * }
 * ```
 */
class VelopackApp private constructor() {

    private var installHook: VelopackHook? = null
    private var updateHook: VelopackHook? = null
    private var obsoleteHook: VelopackHook? = null
    private var uninstallHook: VelopackHook? = null
    private var firstRunHook: VelopackHook? = null
    private var restartedHook: VelopackHook? = null
    private var customArgs: Array<String>? = null
    private var autoApply: Boolean = true
    private var customLocator: IVelopackLocator? = null
    private var customLogger: IVelopackLogger? = null

    /**
     * Override the command line arguments used to determine the Velopack hook to run.
     * If this is not set, the command line arguments passed to the application will be used.
     */
    fun setArgs(args: Array<String>) = apply { customArgs = args }

    /**
     * Set whether to automatically apply downloaded updates on startup. Default is true.
     */
    fun setAutoApplyOnStartup(autoApply: Boolean) = apply { this.autoApply = autoApply }

    /**
     * Override the default [IVelopackLocator] used to search for application paths.
     */
    fun setLocator(locator: IVelopackLocator) = apply { customLocator = locator }

    /**
     * Adds a custom logger for Velopack diagnostic messages.
     */
    fun setLogger(logger: IVelopackLogger) = apply { customLogger = logger }

    /**
     * This hook is triggered when the application is started for the first time after installation.
     */
    fun onFirstRun(hook: VelopackHook) = apply { firstRunHook = hook }

    /**
     * This hook is triggered when the application is restarted by Velopack after installing updates.
     */
    fun onRestarted(hook: VelopackHook) = apply { restartedHook = hook }

    /**
     * **WARNING**: FastCallback hooks are run during critical stages of Velopack operations.
     * Your code will be run and then the process will exit. If your code has not completed
     * within 30 seconds, it will be terminated.
     * Only supported on Windows; on other operating systems, this will never be called.
     */
    fun onAfterInstallFastCallback(hook: VelopackHook) = apply { installHook = hook }

    /**
     * **WARNING**: FastCallback hooks are run during critical stages of Velopack operations.
     * Your code will be run and then the process will exit. If your code has not completed
     * within 15 seconds, it will be terminated.
     * Only supported on Windows; on other operating systems, this will never be called.
     */
    fun onAfterUpdateFastCallback(hook: VelopackHook) = apply { updateHook = hook }

    /**
     * **WARNING**: FastCallback hooks are run during critical stages of Velopack operations.
     * Your code will be run and then the process will exit. If your code has not completed
     * within 15 seconds, it will be terminated.
     * Only supported on Windows; on other operating systems, this will never be called.
     */
    fun onBeforeUpdateFastCallback(hook: VelopackHook) = apply { obsoleteHook = hook }

    /**
     * **WARNING**: FastCallback hooks are run during critical stages of Velopack operations.
     * Your code will be run and then the process will exit. If your code has not completed
     * within 30 seconds, it will be terminated.
     * Only supported on Windows; on other operating systems, this will never be called.
     */
    fun onBeforeUninstallFastCallback(hook: VelopackHook) = apply { uninstallHook = hook }

    /**
     * Runs the Velopack application startup code and triggers any configured hooks.
     */
    fun run() {
        val args = customArgs ?: getProcessArgs()

        if (VelopackLocator.isCurrentSet) {
            VelopackLocator.current.log.error(
                "VelopackApp.build().run() was called more than once. This is not allowed and can lead to unexpected behaviour."
            )
        }

        if (customLocator != null) {
            VelopackLocator.setCurrent(customLocator!!)
        }

        val locator = if (customLocator != null) {
            customLocator!!
        } else {
            VelopackLocator.getDefault(customLogger)
        }

        val log = locator.log
        log.info("Starting VelopackApp.run().")

        // Handle fast exit hooks (Windows Velopack lifecycle commands)
        val noOpHook = VelopackHook { }
        val fastExitLookup = mapOf(
            "--veloapp-install" to (installHook ?: noOpHook),
            "--veloapp-updated" to (updateHook ?: noOpHook),
            "--veloapp-obsolete" to (obsoleteHook ?: noOpHook),
            "--veloapp-uninstall" to (uninstallHook ?: noOpHook),
            // Ignore legacy hooks
            "--squirrel-install" to noOpHook,
            "--squirrel-updated" to noOpHook,
            "--squirrel-obsolete" to noOpHook,
            "--squirrel-uninstall" to noOpHook,
        )

        if (args.size >= 2) {
            val hookKey = args[0].lowercase()
            val hook = fastExitLookup.entries.firstOrNull { it.key.equals(hookKey, ignoreCase = true) }?.value
            if (hook != null) {
                try {
                    log.info("Found fast exit hook: ${args[0]}")
                    val version = SemanticVersion.parse(args[1])
                    hook.invoke(version)
                    log.info("Completed hook, exiting...")
                    Runtime.getRuntime().exit(0)
                    return
                } catch (ex: Exception) {
                    log.error(ex, "Error occurred executing user defined Velopack hook. (${args[0]})")
                    Runtime.getRuntime().exit(-1)
                    return
                }
            }
        }

        // Normal startup logic
        val myVersion = locator.currentlyInstalledVersion ?: return

        val isFirstRun = System.getenv("VELOPACK_FIRSTRUN")?.isNotBlank() == true
        val isRestarted = System.getenv("VELOPACK_RESTART")?.isNotBlank() == true
        val localPackages = locator.getLocalPackages()
        val latestLocal = locator.getLatestLocalFullPackage()

        // Clear environment variables
        clearEnvVar("VELOPACK_FIRSTRUN")
        clearEnvVar("VELOPACK_RESTART")

        // If there's a pending update and we weren't just restarted, apply it
        if (latestLocal != null && latestLocal.version > myVersion) {
            log.info("Launching app is out-dated. Current: $myVersion, Newest Local Available: ${latestLocal.version}")
            if (!isRestarted && autoApply) {
                log.info("Auto apply is true, so restarting to apply update...")
                UpdateExe.apply(locator, latestLocal, silent = false, waitPid = locator.processId, restart = true, restartArgs = args)
                Runtime.getRuntime().exit(0)
            } else {
                log.info("Pre-condition failed, we will not restart to apply updates. (restarted: $isRestarted, autoApply: $autoApply)")
            }
        }

        // Clean up old packages
        val pkgDir = locator.packagesDir
        if (pkgDir != null) {
            for (pkg in localPackages) {
                if (pkg.type == VelopackAssetType.Full &&
                    (pkg.version == latestLocal?.version || pkg.version == myVersion)
                ) continue

                try {
                    log.info("Removing old package: ${pkg.fileName}")
                    File(pkgDir, pkg.fileName).delete()
                } catch (ex: Exception) {
                    log.error(ex, "Failed to remove old package '${pkg.fileName}'")
                }
            }
        }

        // Run non-exiting user hooks
        if (isFirstRun) {
            try {
                firstRunHook?.invoke(myVersion)
            } catch (ex: Exception) {
                log.error(ex, "Error occurred executing user defined Velopack hook. (firstrun)")
            }
        }

        if (isRestarted) {
            try {
                restartedHook?.invoke(myVersion)
            } catch (ex: Exception) {
                log.error(ex, "Error occurred executing user defined Velopack hook. (restarted)")
            }
        }
    }

    companion object {
        /**
         * Creates and returns a new Velopack application builder.
         */
        fun build(): VelopackApp = VelopackApp()

        private fun getProcessArgs(): Array<String> {
            return try {
                val info = ProcessHandle.current().info()
                info.arguments().orElse(emptyArray())
            } catch (_: Exception) {
                emptyArray()
            }
        }

        private fun clearEnvVar(name: String) {
            // Note: In Java, System.getenv() returns an unmodifiable map. Environment
            // variable manipulation is not directly supported. This is a best-effort
            // approach using ProcessBuilder for any child processes.
            // The env vars will be naturally cleared when Update.exe sets them only
            // for the child process.
        }
    }
}
