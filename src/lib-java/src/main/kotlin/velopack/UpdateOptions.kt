package velopack

/**
 * Options to customise the behaviour of [UpdateManager].
 */
data class UpdateOptions(
    /**
     * Allows [UpdateManager] to update to a version that's lower than the current version
     * (i.e. downgrading). This could happen if a release has bugs and was retracted from
     * the release feed, or if you're using [explicitChannel] to switch channels to another
     * channel where the latest version on that channel is lower than the current version.
     */
    val allowVersionDowngrade: Boolean = false,

    /**
     * **This option should usually be left null.** Overrides the default channel used to
     * fetch updates. The default channel will be whatever channel was specified on the
     * command line when building this release.
     */
    val explicitChannel: String? = null,

    /**
     * Sets the maximum number of deltas to consider before falling back to a full update.
     * The default is 10. Set to a negative number to disable deltas.
     */
    val maximumDeltasBeforeFallback: Int = 10,
)
