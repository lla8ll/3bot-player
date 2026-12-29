package dev.bot3.player.data.xtream

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Minimal Xtream Codes API client (player_api.php).
 *
 * Only the endpoints the app needs are implemented. There is deliberately
 * no EPG endpoint (get_simple_data_table / xmltv) and no catch-up support:
 * the product spec is live playback + VOD + series only.
 */
class XtreamApiClient(
    private val credentials: XtreamCredentials,
    private val httpClient: OkHttpClient = defaultClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun apiUrl(action: String, extra: Map<String, String> = emptyMap()): HttpUrl {
        val builder = "${credentials.baseUrl}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", credentials.username)
            .addQueryParameter("password", credentials.password)
        if (action.isNotEmpty()) builder.addQueryParameter("action", action)
        extra.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build()
    }

    private suspend fun getString(url: HttpUrl): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
        httpClient.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code} from Xtream panel" }
            response.body?.string() ?: error("Empty response from Xtream panel")
        }
    }

    /** Authentication + account/server info (no action parameter). */
    suspend fun authenticate(): AuthResponse =
        json.decodeFromString(AuthResponse.serializer(), getString(apiUrl("")))

    suspend fun getLiveCategories(): List<Category> =
        json.decodeFromString(getString(apiUrl("get_live_categories")))

    suspend fun getLiveStreams(categoryId: String? = null): List<LiveStream> =
        json.decodeFromString(
            getString(apiUrl("get_live_streams", categoryId?.let { mapOf("category_id" to it) } ?: emptyMap()))
        )

    suspend fun getVodCategories(): List<Category> =
        json.decodeFromString(getString(apiUrl("get_vod_categories")))

    suspend fun getVodStreams(categoryId: String? = null): List<VodStream> =
        json.decodeFromString(
            getString(apiUrl("get_vod_streams", categoryId?.let { mapOf("category_id" to it) } ?: emptyMap()))
        )

    suspend fun getSeriesCategories(): List<Category> =
        json.decodeFromString(getString(apiUrl("get_series_categories")))

    suspend fun getSeries(categoryId: String? = null): List<SeriesItem> =
        json.decodeFromString(
            getString(apiUrl("get_series", categoryId?.let { mapOf("category_id" to it) } ?: emptyMap()))
        )

    suspend fun getSeriesInfo(seriesId: Int): SeriesInfoResponse =
        json.decodeFromString(
            getString(apiUrl("get_series_info", mapOf("series_id" to seriesId.toString())))
        )

    companion object {
        private const val USER_AGENT = "3botPlayer/0.1 (Android TV)"

        val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
