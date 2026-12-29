package dev.bot3.player.data.library

import androidx.room.Entity
import dev.bot3.player.data.xtream.ContentType

/**
 * Everything needed to start playback of one item, WITHOUT any stream URL.
 * The URL is rebuilt from the stored credentials at play time, so neither
 * favorites nor history ever persist credential-bearing URLs.
 */
data class PlaybackTarget(
    val type: ContentType,
    /** Live/VOD: numeric stream id as string. Series: episode id. */
    val streamId: String,
    val name: String,
    val imageUrl: String = "",
    val containerExtension: String = "",
    /** Set for series episodes (the parent series). */
    val seriesId: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null
) {
    /** Stable identity used by favorites and history. */
    val key: String get() = "${type.name}:$streamId"
}

@Entity(tableName = "favorites", primaryKeys = ["itemKey"])
data class FavoriteEntity(
    val itemKey: String,
    val type: ContentType,
    val streamId: String,
    val name: String,
    val imageUrl: String = "",
    val containerExtension: String = "",
    val seriesId: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val addedAt: Long = System.currentTimeMillis()
) {
    fun toTarget(): PlaybackTarget = PlaybackTarget(
        type = type,
        streamId = streamId,
        name = name,
        imageUrl = imageUrl,
        containerExtension = containerExtension,
        seriesId = seriesId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber
    )

    companion object {
        fun fromTarget(target: PlaybackTarget): FavoriteEntity = FavoriteEntity(
            itemKey = target.key,
            type = target.type,
            streamId = target.streamId,
            name = target.name,
            imageUrl = target.imageUrl,
            containerExtension = target.containerExtension,
            seriesId = target.seriesId,
            seasonNumber = target.seasonNumber,
            episodeNumber = target.episodeNumber
        )
    }
}

@Entity(tableName = "watch_history", primaryKeys = ["itemKey"])
data class WatchHistoryEntity(
    val itemKey: String,
    val type: ContentType,
    val streamId: String,
    val name: String,
    val imageUrl: String = "",
    val containerExtension: String = "",
    val seriesId: Int? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    /** Last playback position in milliseconds (resume point). */
    val positionMs: Long = 0,
    /** Total duration in milliseconds; 0 for live streams. */
    val durationMs: Long = 0,
    val lastWatchedAt: Long = System.currentTimeMillis()
) {
    fun toTarget(): PlaybackTarget = PlaybackTarget(
        type = type,
        streamId = streamId,
        name = name,
        imageUrl = imageUrl,
        containerExtension = containerExtension,
        seriesId = seriesId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber
    )

    /** A resume point only makes sense for on-demand content, not live TV. */
    val resumablePositionMs: Long
        get() = when {
            type == ContentType.LIVE -> 0
            durationMs <= 0 -> positionMs
            positionMs < 10_000 -> 0                       // barely started
            positionMs > durationMs - 30_000 -> 0          // effectively finished
            else -> positionMs
        }

    companion object {
        fun fromTarget(target: PlaybackTarget, positionMs: Long, durationMs: Long): WatchHistoryEntity =
            WatchHistoryEntity(
                itemKey = target.key,
                type = target.type,
                streamId = target.streamId,
                name = target.name,
                imageUrl = target.imageUrl,
                containerExtension = target.containerExtension,
                seriesId = target.seriesId,
                seasonNumber = target.seasonNumber,
                episodeNumber = target.episodeNumber,
                positionMs = positionMs,
                durationMs = durationMs
            )
    }
}
