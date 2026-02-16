package velopack

/**
 * Holds information about the current version and pending updates, such as how many
 * there are, and access to release notes.
 */
data class UpdateInfo(
    /** The available version that we are updating to. */
    val targetFullRelease: VelopackAsset,

    /**
     * True if the update is a version downgrade or lateral move (such as when switching
     * channels to the same version number). In this case, only full updates are allowed,
     * and any local packages on disk newer than the downloaded version will be deleted.
     */
    val isDowngrade: Boolean = false,

    /**
     * The base release that we are to apply delta updates from.
     * If null, we can try doing a delta update from the currently installed version.
     */
    val baseRelease: VelopackAsset? = null,

    /**
     * The list of delta versions between the current version and [targetFullRelease].
     * These will be applied in order.
     */
    val deltasToTarget: List<VelopackAsset> = emptyList(),
)
