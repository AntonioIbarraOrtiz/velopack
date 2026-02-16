package velopack

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Represents the type of a Velopack asset.
 */
enum class VelopackAssetType(val value: Int) {
    Full(1),
    Delta(2),
    Portable(3),
    Installer(4),
    MsiDeploymentTool(5);

    companion object {
        fun fromValue(value: Int): VelopackAssetType =
            entries.first { it.value == value }
    }
}

/**
 * Serializer to handle [VelopackAssetType] as a string in JSON feeds.
 */
@Serializable
private data class VelopackAssetJson(
    @SerialName("PackageId") val packageId: String? = null,
    @SerialName("Version") val version: String? = null,
    @SerialName("Type") val type: String? = null,
    @SerialName("FileName") val fileName: String? = null,
    @SerialName("SHA1") val sha1: String? = null,
    @SerialName("SHA256") val sha256: String? = null,
    @SerialName("Size") val size: Long = 0,
    @SerialName("NotesMarkdown") val notesMarkdown: String? = null,
    @SerialName("NotesHTML") val notesHtml: String? = null,
)

/**
 * An individual Velopack asset, could refer to an asset on-disk or in a remote package feed.
 */
data class VelopackAsset(
    /** The name or Id of the package containing this release. */
    val packageId: String = "",
    /** The version of this release. */
    val version: SemanticVersion = SemanticVersion(0, 0, 0),
    /** The type of asset (e.g. full or delta). */
    val type: VelopackAssetType = VelopackAssetType.Full,
    /** The filename of the update package containing this release. */
    val fileName: String = "",
    /** The SHA1 checksum of the update package containing this release. */
    val sha1: String = "",
    /** The SHA256 checksum (if available) of the update package containing this release. */
    val sha256: String = "",
    /** The size in bytes of the update package containing this release. */
    val size: Long = 0,
    /** The release notes in markdown format. */
    val notesMarkdown: String = "",
    /** The release notes in HTML format. */
    val notesHtml: String = "",
) {
    companion object {
        /**
         * Returns true if the given filename represents a delta package.
         */
        fun isDeltaFile(filePath: String): Boolean {
            val nameWithoutExt = filePath.substringBeforeLast(".")
            return nameWithoutExt.endsWith("-delta", ignoreCase = true)
        }
    }
}

/**
 * A feed of Velopack assets, usually returned from an [velopack.sources.IUpdateSource].
 */
data class VelopackAssetFeed(
    val assets: List<VelopackAsset> = emptyList(),
) {
    companion object {
        /**
         * Parse a JSON string into a [VelopackAssetFeed].
         */
        fun fromJson(json: String): VelopackAssetFeed {
            return try {
                val jsonArray = kotlinx.serialization.json.Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                }.decodeFromString<List<VelopackAssetJson>>(json)

                val assets = jsonArray.mapNotNull { it.toAsset() }
                VelopackAssetFeed(assets)
            } catch (_: Exception) {
                try {
                    // Try parsing as an object with an "assets" field
                    val wrapper = kotlinx.serialization.json.Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    }.decodeFromString<VelopackAssetFeedJson>(json)
                    VelopackAssetFeed(wrapper.assets.mapNotNull { it.toAsset() })
                } catch (_: Exception) {
                    VelopackAssetFeed()
                }
            }
        }
    }
}

@Serializable
private data class VelopackAssetFeedJson(
    @SerialName("Assets") val assets: List<VelopackAssetJson> = emptyList(),
)

private fun VelopackAssetJson.toAsset(): VelopackAsset? {
    val ver = version?.let { SemanticVersion.tryParse(it) } ?: return null
    val assetType = when (type?.lowercase()) {
        "full" -> VelopackAssetType.Full
        "delta" -> VelopackAssetType.Delta
        "portable" -> VelopackAssetType.Portable
        "installer" -> VelopackAssetType.Installer
        "msideploymenttool" -> VelopackAssetType.MsiDeploymentTool
        else -> {
            // Try to infer from filename
            if (fileName != null && VelopackAsset.isDeltaFile(fileName)) {
                VelopackAssetType.Delta
            } else {
                VelopackAssetType.Full
            }
        }
    }
    return VelopackAsset(
        packageId = packageId ?: "",
        version = ver,
        type = assetType,
        fileName = fileName ?: "",
        sha1 = sha1 ?: "",
        sha256 = sha256 ?: "",
        size = size,
        notesMarkdown = notesMarkdown ?: "",
        notesHtml = notesHtml ?: "",
    )
}
