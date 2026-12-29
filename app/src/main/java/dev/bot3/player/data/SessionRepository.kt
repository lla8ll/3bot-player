package dev.bot3.player.data

import dev.bot3.player.data.store.CredentialsStore
import dev.bot3.player.data.xtream.AuthResponse
import dev.bot3.player.data.xtream.Category
import dev.bot3.player.data.xtream.ContentType
import dev.bot3.player.data.xtream.LiveStream
import dev.bot3.player.data.xtream.SeriesInfoResponse
import dev.bot3.player.data.xtream.SeriesItem
import dev.bot3.player.data.xtream.VodStream
import dev.bot3.player.data.xtream.XtreamApiClient
import dev.bot3.player.data.xtream.XtreamCredentials
import dev.bot3.player.data.xtream.XtreamUrls
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/** One browsable content item, unified across live / VOD / series lists. */
data class BrowseItem(
    val number: Int,
    val name: String,
    val imageUrl: String,
    val categoryId: String,
    val type: ContentType,
    /** Live/VOD stream id, or series id for SERIES rows. */
    val id: Int,
    val containerExtension: String = ""
)

/**
 * Holds the active Xtream session (credentials + API client) and an
 * in-memory cache of catalogues for the three sections. The app has exactly
 * one account: the owner's own subscription, entered on the login screen.
 */
class SessionRepository(
    private val credentialsStore: CredentialsStore
) {
    private val _credentials = MutableStateFlow<XtreamCredentials?>(null)
    val credentials: StateFlow<XtreamCredentials?> = _credentials.asStateFlow()

    val storedCredentials: Flow<XtreamCredentials?> = credentialsStore.credentialsFlow

    private var api: XtreamApiClient? = null

    private val categoriesCache = mutableMapOf<ContentType, List<Category>>()
    private val itemsCache = mutableMapOf<ContentType, List<BrowseItem>>()

    fun currentCredentials(): XtreamCredentials? = _credentials.value

    fun requireApi(): XtreamApiClient =
        api ?: error("No active Xtream session — login required")

    fun requireCredentials(): XtreamCredentials =
        _credentials.value ?: error("No active Xtream session — login required")

    /** Validates credentials against the panel, then persists them encrypted. */
    suspend fun login(serverUrl: String, username: String, password: String): Result<AuthResponse> {
        val normalized = XtreamUrls.normalizeServerUrl(serverUrl)
            ?: return Result.failure(IllegalArgumentException("Invalid server address"))
        val creds = XtreamCredentials(normalized, username.trim(), password)
        val client = XtreamApiClient(creds)
        return runCatching { client.authenticate() }.mapCatching { auth ->
            check(auth.userInfo?.isAuthenticated == true) { "Authentication rejected by the panel" }
            credentialsStore.save(creds)
            activate(creds, client)
            auth
        }
    }

    /** Restores a session from the encrypted store without re-asking the user. */
    suspend fun restoreStoredSession(): Boolean {
        val stored = credentialsStore.credentialsFlow.first() ?: return false
        activate(stored, XtreamApiClient(stored))
        return true
    }

    private fun activate(creds: XtreamCredentials, client: XtreamApiClient) {
        _credentials.value = creds
        api = client
        categoriesCache.clear()
        itemsCache.clear()
    }

    suspend fun logout() {
        credentialsStore.clear()
        _credentials.value = null
        api = null
        categoriesCache.clear()
        itemsCache.clear()
    }

    suspend fun categories(type: ContentType): List<Category> {
        categoriesCache[type]?.let { return it }
        val client = requireApi()
        val result = when (type) {
            ContentType.LIVE -> client.getLiveCategories()
            ContentType.VOD -> client.getVodCategories()
            ContentType.SERIES -> client.getSeriesCategories()
        }
        categoriesCache[type] = result
        return result
    }

    /** Full catalogue of a section (Xtream has no server-side search; filtering is local). */
    suspend fun allItems(type: ContentType): List<BrowseItem> {
        itemsCache[type]?.let { return it }
        val client = requireApi()
        val result: List<BrowseItem> = when (type) {
            ContentType.LIVE -> client.getLiveStreams().map {
                BrowseItem(it.num, it.name, it.streamIcon, it.categoryId, ContentType.LIVE, it.streamId)
            }
            ContentType.VOD -> client.getVodStreams().map {
                BrowseItem(it.num, it.name, it.streamIcon, it.categoryId, ContentType.VOD, it.streamId, it.containerExtension)
            }
            ContentType.SERIES -> client.getSeries().map {
                BrowseItem(it.num, it.name, it.cover, it.categoryId, ContentType.SERIES, it.seriesId)
            }
        }
        itemsCache[type] = result
        return result
    }

    suspend fun seriesInfo(seriesId: Int): SeriesInfoResponse = requireApi().getSeriesInfo(seriesId)

    /** Case-insensitive local search across all three sections. */
    suspend fun search(query: String): Map<ContentType, List<BrowseItem>> {
        val q = query.trim()
        if (q.isEmpty()) return emptyMap()
        return ContentType.entries.associateWith { type ->
            allItems(type).filter { it.name.contains(q, ignoreCase = true) }
        }.filterValues { it.isNotEmpty() }
    }
}
