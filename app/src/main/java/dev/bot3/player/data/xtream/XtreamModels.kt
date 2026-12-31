package dev.bot3.player.data.xtream

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Content sections supported by the app. No EPG, no catch-up — by design. */
enum class ContentType { LIVE, VOD, SERIES }

@Serializable
data class XtreamCredentials(
    val serverUrl: String,
    val username: String,
    val password: String
) {
    val baseUrl: String get() = serverUrl.trim().trimEnd('/')
}

@Serializable
data class AuthResponse(
    @SerialName("user_info") val userInfo: UserInfo? = null,
    @SerialName("server_info") val serverInfo: ServerInfo? = null
)

@Serializable
data class UserInfo(
    val username: String = "",
    @Serializable(with = FlexIntSerializer::class)
    val auth: Int = 0,
    val status: String = "",
    @SerialName("exp_date")
    @Serializable(with = FlexStringSerializer::class)
    val expDate: String? = null,
    @SerialName("max_connections")
    @Serializable(with = FlexStringSerializer::class)
    val maxConnections: String = "1",
    @SerialName("allowed_output_formats") val allowedOutputFormats: List<String> = emptyList()
) {
    val isAuthenticated: Boolean get() = auth == 1
}

@Serializable
data class ServerInfo(
    @Serializable(with = FlexStringSerializer::class)
    val url: String = "",
    @Serializable(with = FlexStringSerializer::class)
    val port: String = "",
    @SerialName("https_port")
    @Serializable(with = FlexStringSerializer::class)
    val httpsPort: String = "",
    @SerialName("server_protocol") val serverProtocol: String = "http",
    @Serializable(with = FlexStringSerializer::class)
    val timezone: String = ""
)

@Serializable
data class Category(
    @SerialName("category_id")
    @Serializable(with = FlexStringSerializer::class)
    val categoryId: String = "",
    @SerialName("category_name") val categoryName: String = "",
    @SerialName("parent_id")
    @Serializable(with = FlexIntSerializer::class)
    val parentId: Int = 0
)

/** One row of get_live_streams. */
@Serializable
data class LiveStream(
    @Serializable(with = FlexIntSerializer::class)
    val num: Int = 0,
    val name: String = "",
    @SerialName("stream_id")
    @Serializable(with = FlexIntSerializer::class)
    val streamId: Int = 0,
    @SerialName("stream_icon") val streamIcon: String = "",
    @SerialName("category_id")
    @Serializable(with = FlexStringSerializer::class)
    val categoryId: String = ""
)

/** One row of get_vod_streams. */
@Serializable
data class VodStream(
    @Serializable(with = FlexIntSerializer::class)
    val num: Int = 0,
    val name: String = "",
    @SerialName("stream_id")
    @Serializable(with = FlexIntSerializer::class)
    val streamId: Int = 0,
    @SerialName("stream_icon") val streamIcon: String = "",
    @SerialName("category_id")
    @Serializable(with = FlexStringSerializer::class)
    val categoryId: String = "",
    @SerialName("container_extension") val containerExtension: String = "mp4",
    @Serializable(with = FlexStringSerializer::class)
    val rating: String = ""
)

/** One row of get_series. */
@Serializable
data class SeriesItem(
    @Serializable(with = FlexIntSerializer::class)
    val num: Int = 0,
    val name: String = "",
    @SerialName("series_id")
    @Serializable(with = FlexIntSerializer::class)
    val seriesId: Int = 0,
    val cover: String = "",
    val plot: String = "",
    val cast: String = "",
    val genre: String = "",
    @SerialName("releaseDate") val releaseDate: String = "",
    @SerialName("category_id")
    @Serializable(with = FlexStringSerializer::class)
    val categoryId: String = "",
    @Serializable(with = FlexStringSerializer::class)
    val rating: String = ""
)

/** get_series_info payload. */
@Serializable
data class SeriesInfoResponse(
    val seasons: List<Season> = emptyList(),
    val info: SeriesItem? = null,
    /** Keyed by season number as string. */
    val episodes: Map<String, List<Episode>> = emptyMap()
)

@Serializable
data class Season(
    @SerialName("season_number")
    @Serializable(with = FlexIntSerializer::class)
    val seasonNumber: Int = 0,
    val name: String = "",
    @SerialName("episode_count")
    @Serializable(with = FlexIntSerializer::class)
    val episodeCount: Int = 0
)

@Serializable
data class Episode(
    @SerialName("episode_id")
    @Serializable(with = FlexStringSerializer::class)
    val episodeId: String = "",
    @SerialName("stream_id")
    @Serializable(with = FlexStringSerializer::class)
    val streamId: String = "",
    @Serializable(with = FlexStringSerializer::class)
    val id: String = "",
    @SerialName("episode_num")
    @Serializable(with = FlexIntSerializer::class)
    val episodeNum: Int = 0,
    val title: String = "",
    @SerialName("container_extension") val containerExtension: String = "mp4",
    @Serializable(with = FlexIntSerializer::class)
    val season: Int = 0
) {
    val playbackId: String?
        get() = listOf(episodeId, id, streamId).map { it.trim() }
            .firstOrNull { it.isNotEmpty() && it != "0" && !it.equals("null", true) && it != "." && it != ".." }
}
