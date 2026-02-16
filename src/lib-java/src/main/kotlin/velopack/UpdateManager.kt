package velopack

import velopack.exceptions.ChecksumFailedException
import velopack.exceptions.NotInstalledException
import velopack.locators.IVelopackLocator
import velopack.locators.VelopackLocator
import velopack.logging.IVelopackLogger
import velopack.logging.debug
import velopack.logging.error
import velopack.logging.info
import velopack.logging.warn
import velopack.sources.IUpdateSource
import velopack.sources.SimpleFileSource
import velopack.sources.SimpleWebSource
import velopack.util.HttpUtil
import velopack.util.IoUtil
import velopack.util.LockFile
import velopack.util.PathUtil
import java.io.File
import kotlin.math.roundToInt

/**
 * Provides functionality for checking for updates, downloading updates, and applying
 * updates to the current application.
 *
 * ## Usage
 *
 * ```kotlin
 * val manager = UpdateManager("https://releases.example.com")
 *
 * // Check for updates
 * val updateInfo = manager.checkForUpdates()
 *
 * if (updateInfo != null) {
 *     // Download the update
 *     manager.downloadUpdates(updateInfo) { progress ->
 *         println("Download progress: $progress%")
 *     }
 *
 *     // Apply and restart
 *     manager.applyUpdatesAndRestart(updateInfo.targetFullRelease)
 * }
 * ```
 */
open class UpdateManager private constructor(
    protected val source: IUpdateSource,
    protected val locator: IVelopackLocator,
    protected val log: IVelopackLogger,
    protected val channel: String,
    protected val shouldAllowVersionDowngrade: Boolean,
    protected val maximumDeltasBeforeFallback: Int,
) {
    /** The currently installed application Id. */
    open val appId: String? get() = locator.appId

    /** True if this application is currently installed. */
    open val isInstalled: Boolean get() = locator.currentlyInstalledVersion != null

    /** Whether the application is a portable build. */
    open val isPortable: Boolean get() = locator.isPortable

    /** The currently installed app version. Null if this is not currently installed. */
    open val currentVersion: SemanticVersion? get() = locator.currentlyInstalledVersion

    /**
     * Returns a [VelopackAsset] if there is a local update prepared that requires
     * a call to [applyUpdatesAndRestart] to be applied. Returns null otherwise.
     */
    open val updatePendingRestart: VelopackAsset?
        get() {
            val latestLocal = locator.getLatestLocalFullPackage()
            val current = currentVersion
            if (latestLocal != null && current != null && latestLocal.version > current) {
                return latestLocal
            }
            return null
        }

    /** The default channel for this installation. */
    protected val defaultChannel: String
        get() = locator.channel ?: PathUtil.getOsShortName()

    /** True if an explicit channel was provided that differs from the default. */
    protected val isNonDefaultChannel: Boolean
        get() = locator.channel != null && channel != defaultChannel

    // -- Constructors --

    /**
     * Creates a new [UpdateManager] using the specified URL or file path to the releases feed.
     */
    constructor(
        urlOrPath: String,
        options: UpdateOptions? = null,
        locator: IVelopackLocator? = null,
    ) : this(
        source = createSimpleSource(urlOrPath),
        options = options,
        locator = locator,
    )

    /**
     * Creates a new [UpdateManager] using a custom [IUpdateSource].
     */
    constructor(
        source: IUpdateSource,
        options: UpdateOptions? = null,
        locator: IVelopackLocator? = null,
    ) : this(
        source = source,
        locator = (locator ?: VelopackLocator.current),
        log = (locator ?: VelopackLocator.current).log,
        channel = options?.explicitChannel
            ?: (locator ?: VelopackLocator.current).channel
            ?: PathUtil.getOsShortName(),
        shouldAllowVersionDowngrade = options?.allowVersionDowngrade ?: false,
        maximumDeltasBeforeFallback = options?.maximumDeltasBeforeFallback ?: 10,
    )

    // -- Public API --

    /**
     * Checks for updates, returning null if there are none available. If there are
     * updates available, returns an [UpdateInfo] containing the latest available release,
     * and any delta updates that can be applied.
     */
    open suspend fun checkForUpdates(): UpdateInfo? {
        ensureInstalled()
        val installedVer = currentVersion!!
        val stagedUserId = locator.getOrCreateStagedUserId()
        val latestLocalFull = locator.getLatestLocalFullPackage()

        log.debug("Retrieving latest release feed.")
        val feedObj = source.getReleaseFeed(log, appId, channel, stagedUserId, latestLocalFull)
        val feed = feedObj.assets

        val latestRemoteFull = feed
            .filter { it.type == VelopackAssetType.Full }
            .maxByOrNull { it.version }

        if (latestRemoteFull == null) {
            log.info("No remote full releases found.")
            return null
        }

        // There's a newer version available
        if (latestRemoteFull.version > installedVer) {
            log.info("Found newer remote release available ($installedVer -> ${latestRemoteFull.version}).")
            return createDeltaUpdateStrategy(feed, latestLocalFull, latestRemoteFull)
        }

        // Remote version is older than current, downgrade enabled
        if (latestRemoteFull.version < installedVer && shouldAllowVersionDowngrade) {
            log.info("Latest remote release is older than current, and downgrade is enabled ($installedVer -> ${latestRemoteFull.version}).")
            return UpdateInfo(latestRemoteFull, isDowngrade = true)
        }

        // Same version but different channel, downgrade enabled
        if (shouldAllowVersionDowngrade && isNonDefaultChannel) {
            if (latestRemoteFull.version.compareByVersionOnly(installedVer) == 0) {
                log.info("Latest remote release is the same version of a different channel, and downgrade is enabled ($installedVer: $defaultChannel -> $channel).")
                return UpdateInfo(latestRemoteFull, isDowngrade = true)
            }
        }

        log.info("No updates, remote version (${latestRemoteFull.version}) is not newer than current version ($installedVer) and/or downgrade is not enabled.")
        return null
    }

    /**
     * Downloads the specified updates to the local app packages directory. If the update
     * contains delta packages, this method will attempt to use them. If delta application
     * fails, this method will fall back to downloading the full version.
     *
     * @param updates The updates to download (from [checkForUpdates]).
     * @param progress Progress callback, called with values from 0-100.
     */
    open suspend fun downloadUpdates(updates: UpdateInfo, progress: ((Int) -> Unit)? = null) {
        val reportProgress = createThrottledProgress(progress)

        val targetRelease = updates.targetFullRelease
        ensureInstalled()

        LockFile.acquire(File(locator.packagesDir!!, ".velopack_lock").absolutePath).use {
            val completeFile = locator.getLocalPackagePath(targetRelease)
            val incompleteFile = "$completeFile.partial"

            // Already downloaded
            if (File(completeFile).exists()) {
                log.info("Package already exists on disk: '$completeFile', nothing to do.")
                return
            }

            try {
                val deltasSize = updates.deltasToTarget.sumOf { it.size }
                val deltasCount = updates.deltasToTarget.size

                try {
                    if (updates.baseRelease?.fileName?.isNotEmpty() == true && deltasCount > 0) {
                        if (deltasCount > maximumDeltasBeforeFallback || deltasSize > targetRelease.size) {
                            log.info(
                                "There are too many deltas ($deltasCount > $maximumDeltasBeforeFallback) or the sum " +
                                    "of their size ($deltasSize > ${targetRelease.size}) is too large. Only full update will be available."
                            )
                        } else {
                            downloadAndApplyDeltaUpdates(updates, incompleteFile, reportProgress)
                            IoUtil.moveFile(incompleteFile, completeFile, overwrite = true)
                            log.info("Delta update download complete. Package moved to: $completeFile")
                            return
                        }
                    }
                } catch (ex: Exception) {
                    log.warn(ex, "Unable to apply delta updates, falling back to full update.")
                }

                log.info("Downloading full release (${targetRelease.fileName})")
                File(incompleteFile).delete()
                source.downloadReleaseEntry(log, targetRelease, incompleteFile, reportProgress)
                log.info("Verifying package checksum...")
                verifyPackageChecksum(targetRelease, incompleteFile)

                IoUtil.moveFile(incompleteFile, completeFile, overwrite = true)
                log.info("Full release download complete. Package moved to: $completeFile")
                reportProgress(100)
            } finally {
                cleanPackagesExcept(completeFile)
            }
        }
    }

    /**
     * This will exit your app immediately, apply updates, and then relaunch the app
     * using the specified restart arguments. If you need to save state or clean up,
     * you should do that before calling this method.
     */
    fun applyUpdatesAndRestart(toApply: VelopackAsset? = null, restartArgs: Array<String>? = null) {
        waitExitThenApplyUpdates(toApply, silent = false, restart = true, restartArgs = restartArgs)
        Runtime.getRuntime().exit(0)
    }

    /**
     * This will exit your app immediately and apply updates without relaunching.
     */
    fun applyUpdatesAndExit(toApply: VelopackAsset? = null) {
        waitExitThenApplyUpdates(toApply, silent = true, restart = false)
        Runtime.getRuntime().exit(0)
    }

    /**
     * Launch the Velopack updater and tell it to wait for this program to exit gracefully.
     * You should then clean up any state and exit your app. The updater will apply updates
     * and then optionally restart your app. The updater will only wait for 60 seconds before
     * giving up.
     */
    fun waitExitThenApplyUpdates(
        toApply: VelopackAsset? = null,
        silent: Boolean = false,
        restart: Boolean = true,
        restartArgs: Array<String>? = null,
    ) {
        UpdateExe.apply(locator, toApply, silent, locator.processId, restart, restartArgs)
    }

    // -- Protected internals --

    /**
     * Given a feed of releases, builds a delta update strategy.
     */
    protected open fun createDeltaUpdateStrategy(
        feed: List<VelopackAsset>,
        latestLocalFull: VelopackAsset?,
        latestRemoteFull: VelopackAsset,
    ): UpdateInfo {
        if (latestLocalFull == null) {
            log.info("There is no local/base package available for this update, so delta updates will be disabled.")
            return UpdateInfo(latestRemoteFull, isDowngrade = false)
        }

        ensureInstalled()

        val matchingRemoteDelta = feed.firstOrNull {
            it.type == VelopackAssetType.Delta && it.version == latestRemoteFull.version
        }
        if (matchingRemoteDelta == null) {
            log.info("Unable to find any delta matching version ${latestRemoteFull.version}, so delta updates will be disabled.")
            return UpdateInfo(latestRemoteFull, isDowngrade = false)
        }

        val deltaFromVer = latestLocalFull.version
        val deltas = feed
            .filter { it.type == VelopackAssetType.Delta && it.version > deltaFromVer && it.version <= latestRemoteFull.version }
            .sortedBy { it.version }

        log.debug("Found ${deltas.size} delta release(s) between $deltaFromVer and ${latestRemoteFull.version}.")
        return UpdateInfo(latestRemoteFull, isDowngrade = false, baseRelease = latestLocalFull, deltasToTarget = deltas)
    }

    /**
     * Downloads and applies delta updates to reconstruct the target package.
     */
    protected open suspend fun downloadAndApplyDeltaUpdates(
        updates: UpdateInfo,
        targetFile: String,
        progress: (Int) -> Unit,
    ) {
        val releasesToDownload = updates.deltasToTarget.sortedBy { it.version }
        val updateExe = locator.updateExePath!!

        var currentProgress = 0.0
        val toIncrement = 100.0 / releasesToDownload.size

        // Download delta packages (0%-70% of overall progress)
        for (release in releasesToDownload) {
            val deltaFile = locator.getLocalPackagePath(release)
            var component = 0.0
            log.info("Downloading delta ${release.version}")

            source.downloadReleaseEntry(log, release, deltaFile) { p ->
                currentProgress -= component
                component = toIncrement / 100.0 * p
                currentProgress += component
                val progressOfStep = currentProgress.roundToInt()
                progress(calculateProgress(progressOfStep, 0, 70))
            }

            verifyPackageChecksum(release, deltaFile)
            log.debug("Download complete for delta version ${release.version}")
        }

        log.info("All delta packages downloaded and verified.")
        log.info("Applying ${releasesToDownload.size} patches to ${updates.baseRelease?.fileName}.")

        // Apply delta patches (70%-100% of overall progress)
        val baseFile = locator.getLocalPackagePath(updates.baseRelease!!)
        val args = mutableListOf("patch", "--old", baseFile, "--output", targetFile)
        for (release in releasesToDownload) {
            args.add("--delta")
            args.add(locator.getLocalPackagePath(release))
        }

        val process = ProcessBuilder(listOf(updateExe) + args)
            .redirectErrorStream(true)
            .start()

        val exited = process.waitFor(5, java.util.concurrent.TimeUnit.MINUTES)
        if (!exited) {
            process.destroyForcibly()
            throw RuntimeException("Patch process timed out (5min).")
        }
        if (process.exitValue() != 0) {
            throw RuntimeException("Patch process failed with exit code ${process.exitValue()}.")
        }
        progress(100)
    }

    /**
     * Removes incomplete and unused packages from the packages directory.
     */
    protected open fun cleanPackagesExcept(assetToKeep: String?) {
        try {
            log.info("Cleaning up incomplete and delta packages from packages directory.")
            val pkgDir = File(locator.packagesDir!!)

            pkgDir.listFiles { f -> f.extension == "nupkg" }?.forEach { file ->
                try {
                    if (assetToKeep != null && PathUtil.fullPathEquals(file.absolutePath, assetToKeep)) return@forEach
                    file.delete()
                    log.debug("${file.name} deleted.")
                } catch (ex: Exception) {
                    log.warn(ex, "Failed to delete package: ${file.name}")
                }
            }

            pkgDir.listFiles { f -> f.extension == "partial" }?.forEach { file ->
                try {
                    file.delete()
                    log.debug("${file.name} deleted.")
                } catch (ex: Exception) {
                    log.warn(ex, "Failed to delete partial package: ${file.name}")
                }
            }
        } catch (ex: Exception) {
            log.warn(ex, "Failed to clean up incomplete and delta packages.")
        }
    }

    /**
     * Verify a package checksum against the expected values in the release entry.
     */
    protected open fun verifyPackageChecksum(release: VelopackAsset, filePathOverride: String? = null) {
        val targetPath = filePathOverride ?: locator.getLocalPackagePath(release)
        val targetFile = File(targetPath)

        if (!targetFile.exists()) {
            throw ChecksumFailedException(targetPath, "File doesn't exist")
        }

        if (targetFile.length() != release.size) {
            throw ChecksumFailedException(targetPath, "Size doesn't match (${targetFile.length()} != ${release.size})")
        }

        if (release.sha256.isNotEmpty()) {
            val hash = IoUtil.calculateFileSHA256(targetPath)
            if (!hash.equals(release.sha256, ignoreCase = false)) {
                throw ChecksumFailedException(targetPath, "SHA256 doesn't match (${release.sha256} != $hash)")
            }
        } else if (release.sha1.isNotEmpty()) {
            val hash = IoUtil.calculateFileSHA1(targetPath)
            if (!hash.equals(release.sha1, ignoreCase = true)) {
                throw ChecksumFailedException(targetPath, "SHA1 doesn't match (${release.sha1} != $hash)")
            }
        }
    }

    /**
     * Throws an exception if the current application is not installed.
     */
    protected open fun ensureInstalled() {
        if (appId == null || !isInstalled) {
            throw NotInstalledException()
        }
    }

    // -- Companion / helpers --

    companion object {
        private fun createSimpleSource(urlOrPath: String): IUpdateSource {
            require(urlOrPath.isNotBlank()) { "Must pass a valid URL or file path to UpdateManager" }
            return if (HttpUtil.isHttpUrl(urlOrPath)) {
                SimpleWebSource(urlOrPath)
            } else {
                SimpleFileSource(File(urlOrPath))
            }
        }

        private fun calculateProgress(current: Int, min: Int, max: Int): Int {
            return (min + (current.toDouble() / 100.0 * (max - min))).roundToInt().coerceIn(min, max)
        }

        private fun createThrottledProgress(progress: ((Int) -> Unit)?): (Int) -> Unit {
            if (progress == null) return {}
            var lastReported = -1
            return { value ->
                val rounded = (Math.round(value / 2.0) * 2).toInt()
                if (rounded != lastReported) {
                    lastReported = rounded
                    progress(rounded)
                }
            }
        }
    }
}
