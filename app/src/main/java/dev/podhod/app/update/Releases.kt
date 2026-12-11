package dev.podhod.app.update

import java.security.MessageDigest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The fields of a GitHub release (`GET /repos/{owner}/{repo}/releases/latest`) the updater reads. */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
)

@Serializable
data class GitHubAsset(
    val name: String,
    val size: Long,
    @SerialName("browser_download_url") val downloadUrl: String,
    /** "uploaded" once the file is complete; "open" while an upload is still running. */
    val state: String = "uploaded",
)

/** A release build newer than the running one. Also cached on the device between checks. */
@Serializable
data class AvailableUpdate(
    val versionName: String,
    val versionCode: Int,
    val downloadUrl: String,
    val size: Long,
    /** The release notes, trimmed to [Releases.MAX_NOTES] characters. */
    val notes: String = "",
)

/** Version name and code read from a release asset name. */
data class AssetVersion(val versionName: String, val versionCode: Int)

/**
 * The release contract and the pure decisions of the updater. A release is tagged `vX.Y.Z` and carries the APK as
 * an asset named `podhod-<versionName>-<versionCode>.apk` (`podhod-0.2.0-57.apk`); the version code in that name
 * is what the app compares with its own.
 */
object Releases {

    const val SIX_HOURS_MILLIS: Long = 6 * 60 * 60 * 1000L
    const val MAX_NOTES = 600

    private val json = Json { ignoreUnknownKeys = true }

    /** Greedy name: "podhod-0.2.0-3-gabc-57.apk" is name "0.2.0-3-gabc", code 57. */
    private val AssetName = Regex("""podhod-(.+)-(\d{1,9})\.apk""")

    fun parseRelease(text: String): GitHubRelease = json.decodeFromString(GitHubRelease.serializer(), text)

    fun parseAssetName(name: String): AssetVersion? {
        val match = AssetName.matchEntire(name) ?: return null
        val code = match.groupValues[2].toIntOrNull() ?: return null
        if (code <= 0) return null
        return AssetVersion(match.groupValues[1], code)
    }

    /** A release build is an update only when its version code is higher than the running one. */
    fun isNewer(candidateCode: Int, currentCode: Int): Boolean = candidateCode > currentCode

    /**
     * The update [release] offers over [currentCode], or `null`. Drafts, prereleases, assets still uploading and
     * assets off the naming contract are ignored; among several matching assets the highest code wins.
     */
    fun findUpdate(release: GitHubRelease, currentCode: Int): AvailableUpdate? {
        if (release.draft || release.prerelease) return null
        val best = release.assets
            .filter { it.state == "uploaded" && it.size > 0 }
            .mapNotNull { asset -> parseAssetName(asset.name)?.let { asset to it } }
            .maxByOrNull { (_, version) -> version.versionCode }
            ?: return null
        val (asset, version) = best
        if (!isNewer(version.versionCode, currentCode)) return null
        return AvailableUpdate(
            versionName = version.versionName,
            versionCode = version.versionCode,
            downloadUrl = asset.downloadUrl,
            size = asset.size,
            notes = shortNotes(release.body),
        )
    }

    /**
     * Release notes as plain text for a small panel: Markdown headings lose their `#`, list items get a "•",
     * blank lines go, and the whole is cut to [MAX_NOTES] characters.
     */
    fun shortNotes(body: String?): String {
        val text = body.orEmpty()
            .replace("\r", "")
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                when {
                    line.startsWith("#") -> line.trimStart('#').trim()
                    line.startsWith("- ") || line.startsWith("* ") -> "• " + line.substring(2).trim()
                    else -> line
                }
            }
            .joinToString("\n")
        return if (text.length <= MAX_NOTES) text else text.take(MAX_NOTES - 1).trimEnd() + "…"
    }

    /**
     * Whether the automatic check at launch should run: never checked, [interval] passed since [lastCheckMillis],
     * or the clock went back (a last check in the future cannot be trusted).
     */
    fun shouldAutoCheck(nowMillis: Long, lastCheckMillis: Long, interval: Long = SIX_HOURS_MILLIS): Boolean =
        lastCheckMillis <= 0 || nowMillis < lastCheckMillis || nowMillis - lastCheckMillis >= interval

    /** The file a download of [update] is kept in. */
    fun fileName(update: AvailableUpdate): String = "podhod-${update.versionName}-${update.versionCode}.apk"

    fun encode(update: AvailableUpdate): String = json.encodeToString(AvailableUpdate.serializer(), update)

    /** A cached update, or `null` when there is none or it no longer parses. */
    fun decode(text: String?): AvailableUpdate? =
        text?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString(AvailableUpdate.serializer(), it) }.getOrNull() }

    /**
     * Whether a downloaded APK is signed by exactly the certificates of the running app. Empty on either side
     * means the signature could not be read, which never counts as a match.
     */
    fun sameSigners(installed: List<ByteArray>, apk: List<ByteArray>): Boolean {
        if (installed.isEmpty() || apk.isEmpty()) return false
        return installed.map(::sha256).toSet() == apk.map(::sha256).toSet()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
