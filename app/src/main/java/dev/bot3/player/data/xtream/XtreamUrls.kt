package dev.bot3.player.data.xtream

import dev.bot3.player.data.library.PlaybackTarget
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Builds playable stream URLs from the user's own Xtream subscription.
 * URLs embed the account credentials, so they are built in memory at play
 * time and are never persisted (history/favorites store identifiers only).
 */
object XtreamUrls {

    /** Live: {server}/live/{user}/{pass}/{stream_id}.m3u8 */
    fun live(creds: XtreamCredentials, streamId: Int, extension: String = "m3u8"): String =
        "${creds.baseUrl}/live/${creds.username}/${creds.password}/$streamId.$extension"

    /** VOD: {server}/movie/{user}/{pass}/{stream_id}.{container_extension} */
    fun vod(creds: XtreamCredentials, streamId: Int, containerExtension: String): String =
        "${creds.baseUrl}/movie/${creds.username}/${creds.password}/$streamId.$containerExtension"

    /** Series episode: {server}/series/{user}/{pass}/{episode_id}.{container_extension} */
    fun seriesEpisode(creds: XtreamCredentials, episodeId: String, containerExtension: String): String {
        val id = episodeId.trim()
        require(id.isNotEmpty() && id != "0" && !id.equals("null", true)) { "Missing episode identifier" }
        val extension = containerExtension.trim().trimStart('.').lowercase()
            .takeIf { it.matches(Regex("[a-z0-9]{1,12}")) && it != "null" } ?: "mp4"
        return creds.baseUrl.toHttpUrl().newBuilder()
            .query(null).fragment(null)
            .addPathSegment("series")
            .addPathSegment(creds.username)
            .addPathSegment(creds.password)
            .addPathSegment("$id.$extension")
            .build().toString()
    }

    fun forTarget(creds: XtreamCredentials, target: PlaybackTarget): String = when (target.type) {
        ContentType.LIVE -> live(creds, target.streamId.toIntOrNull() ?: 0)
        ContentType.VOD -> vod(creds, target.streamId.toIntOrNull() ?: 0, target.containerExtension.ifBlank { "mp4" })
        ContentType.SERIES -> {
            require(target.episodeNumber != null) { "Choose an episode first" }
            seriesEpisode(creds, target.streamId, target.containerExtension)
        }
    }

    fun isValidServerUrl(raw: String): Boolean {
        val normalized = normalizeServerUrl(raw) ?: return false
        return normalized.toHttpUrlOrNull() != null
    }

    /** Accepts "example.com:8080", "http://example.com:8080/" etc. Returns null when unusable. */
    fun normalizeServerUrl(raw: String): String? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
            s = "http://$s"
        }
        return s.trimEnd('/').ifBlank { null }
    }
}
