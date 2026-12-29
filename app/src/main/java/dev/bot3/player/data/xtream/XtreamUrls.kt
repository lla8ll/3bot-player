package dev.bot3.player.data.xtream

import dev.bot3.player.data.library.PlaybackTarget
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
    fun seriesEpisode(creds: XtreamCredentials, episodeId: String, containerExtension: String): String =
        "${creds.baseUrl}/series/${creds.username}/${creds.password}/$episodeId.$containerExtension"

    fun forTarget(creds: XtreamCredentials, target: PlaybackTarget): String = when (target.type) {
        ContentType.LIVE -> live(creds, target.streamId.toIntOrNull() ?: 0)
        ContentType.VOD -> vod(creds, target.streamId.toIntOrNull() ?: 0, target.containerExtension.ifBlank { "mp4" })
        ContentType.SERIES -> seriesEpisode(creds, target.streamId, target.containerExtension.ifBlank { "mp4" })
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
