package dev.podhod.app.update

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads the latest published release of a public GitHub repository through the unauthenticated REST API
 * (60 requests an hour per IP, far above one check every six hours). GitHub's `releases/latest` already skips
 * drafts and prereleases.
 */
class GitHubReleaseSource(
    private val repository: String = REPOSITORY,
    private val userAgent: String,
) {

    /** The latest release, or `null` when the repository has none yet. Throws [IOException] on network trouble. */
    suspend fun latest(): GitHubRelease? = withContext(Dispatchers.IO) {
        val connection = URL("https://api.github.com/repos/$repository/releases/latest").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            connection.setRequestProperty("User-Agent", userAgent)
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> {
                    val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    try {
                        Releases.parseRelease(text)
                    } catch (e: IllegalArgumentException) {
                        throw IOException("Unexpected release JSON", e)
                    }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("GitHub answered $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val REPOSITORY = "KenseiTheOne/podhod"
        private const val TIMEOUT_MILLIS = 15_000
    }
}
