package velopack

/**
 * A lightweight semantic version implementation compatible with SemVer 2.0.
 *
 * Supports versions in the format `MAJOR.MINOR.PATCH[-prerelease][+buildmetadata]`.
 */
data class SemanticVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val prerelease: String = "",
    val buildMetadata: String = "",
) : Comparable<SemanticVersion> {

    init {
        require(major >= 0) { "Major version must be non-negative" }
        require(minor >= 0) { "Minor version must be non-negative" }
        require(patch >= 0) { "Patch version must be non-negative" }
    }

    override fun compareTo(other: SemanticVersion): Int {
        major.compareTo(other.major).let { if (it != 0) return it }
        minor.compareTo(other.minor).let { if (it != 0) return it }
        patch.compareTo(other.patch).let { if (it != 0) return it }

        // A version with no prerelease has higher precedence than one with a prerelease
        if (prerelease.isEmpty() && other.prerelease.isNotEmpty()) return 1
        if (prerelease.isNotEmpty() && other.prerelease.isEmpty()) return -1
        if (prerelease.isEmpty() && other.prerelease.isEmpty()) return 0

        return comparePrerelease(prerelease, other.prerelease)
    }

    /**
     * Compare only MAJOR.MINOR.PATCH, ignoring prerelease and build metadata.
     */
    fun compareByVersionOnly(other: SemanticVersion): Int {
        major.compareTo(other.major).let { if (it != 0) return it }
        minor.compareTo(other.minor).let { if (it != 0) return it }
        return patch.compareTo(other.patch)
    }

    override fun toString(): String = buildString {
        append("$major.$minor.$patch")
        if (prerelease.isNotEmpty()) append("-$prerelease")
        if (buildMetadata.isNotEmpty()) append("+$buildMetadata")
    }

    companion object {
        private val VERSION_REGEX = Regex(
            """^(\d+)\.(\d+)\.(\d+)(?:-([a-zA-Z0-9]+(?:\.[a-zA-Z0-9]+)*))?(?:\+([a-zA-Z0-9]+(?:\.[a-zA-Z0-9]+)*))?$"""
        )

        /**
         * Parse a semantic version string. Returns null if the string is not a valid semantic version.
         */
        fun tryParse(version: String): SemanticVersion? {
            val match = VERSION_REGEX.matchEntire(version.trim()) ?: return null
            return SemanticVersion(
                major = match.groupValues[1].toInt(),
                minor = match.groupValues[2].toInt(),
                patch = match.groupValues[3].toInt(),
                prerelease = match.groupValues[4],
                buildMetadata = match.groupValues[5],
            )
        }

        /**
         * Parse a semantic version string. Throws [IllegalArgumentException] if the string is not valid.
         */
        fun parse(version: String): SemanticVersion {
            return tryParse(version)
                ?: throw IllegalArgumentException("Invalid semantic version: '$version'")
        }

        private fun comparePrerelease(a: String, b: String): Int {
            val partsA = a.split(".")
            val partsB = b.split(".")
            val maxLen = maxOf(partsA.size, partsB.size)

            for (i in 0 until maxLen) {
                if (i >= partsA.size) return -1
                if (i >= partsB.size) return 1

                val partA = partsA[i]
                val partB = partsB[i]

                val numA = partA.toIntOrNull()
                val numB = partB.toIntOrNull()

                val cmp = when {
                    numA != null && numB != null -> numA.compareTo(numB)
                    numA != null -> -1 // numeric identifiers have lower precedence
                    numB != null -> 1
                    else -> partA.compareTo(partB)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }
    }
}
