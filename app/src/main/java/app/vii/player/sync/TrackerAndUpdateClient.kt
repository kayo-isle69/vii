package app.vii.player.sync

import app.vii.player.BuildConfig
import app.vii.player.data.local.SecurityUtils
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

data class AppReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val notes: String,
    val isNewer: Boolean,
)

/**
 * Handles per-profile AniList / Trakt watch progress syncing and
 * non-intrusive GitHub Releases update checks.
 */
class TrackerAndUpdateClient(private val http: HttpClient) {

    suspend fun syncAniListProgress(
        oauthToken: String,
        anilistMediaId: Int,
        episodeProgress: Int,
    ): Boolean {
        if (oauthToken.isBlank()) return false
        val body = buildJsonObject {
            put(
                "query",
                JsonPrimitive(
                    """
                    mutation (${"$"}mediaId: Int, ${"$"}progress: Int) {
                      SaveMediaListEntry(mediaId: ${"$"}mediaId, progress: ${"$"}progress, status: CURRENT) {
                        id progress
                      }
                    }
                    """.trimIndent(),
                ),
            )
            put(
                "variables",
                buildJsonObject {
                    put("mediaId", JsonPrimitive(anilistMediaId))
                    put("progress", JsonPrimitive(episodeProgress))
                },
            )
        }
        return runCatching {
            http.post("https://graphql.anilist.co") {
                header("Authorization", "Bearer $oauthToken")
                contentType(ContentType.Application.Json)
                setBody(body)
            }.status.value in 200..299
        }.getOrDefault(false)
    }

    suspend fun checkLatestRelease(
        currentVersion: String = BuildConfig.VERSION_NAME,
        githubRepo: String = BuildConfig.GITHUB_REPO,
    ): AppReleaseInfo? {
        val url = "https://api.github.com/repos/$githubRepo/releases/latest"
        if (!SecurityUtils.isSafeOutboundUrl(url, requireHttps = true)) return null
        val resp = runCatching {
            http.get(url) {
                header("Accept", "application/vnd.github+json")
            }.body<GitHubRelease>()
        }.getOrNull() ?: return null

        return AppReleaseInfo(
            tagName = resp.tag_name,
            releaseUrl = resp.html_url,
            notes = resp.body.orEmpty().take(280),
            isNewer = isNewerSemver(resp.tag_name, currentVersion),
        )
    }

    companion object {
        fun isNewerSemver(candidate: String, current: String): Boolean {
            fun parse(v: String): List<Int> =
                v.trim().removePrefix("v").substringBefore("-")
                    .split(".")
                    .map { it.toIntOrNull() ?: 0 }
                    .let { list -> list + List((3 - list.size).coerceAtLeast(0)) { 0 } }
            val a = parse(candidate)
            val b = parse(current)
            for (i in 0..2) {
                if (a[i] != b[i]) return a[i] > b[i]
            }
            return false
        }
    }

    @Serializable
    private data class GitHubRelease(
        val tag_name: String,
        val html_url: String,
        val body: String? = null,
    )
}
