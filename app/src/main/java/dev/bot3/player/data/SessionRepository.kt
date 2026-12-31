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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

    private var categoriesCache = SessionCache<ContentType, List<Category>>()
    private var itemsCache = SessionCache<ContentType, Catalogue>()
    private var episodesCache = SessionCache<Int, SeriesInfoResponse>()

    fun clearCatalogues() {
        categoriesCache = SessionCache()
        itemsCache = SessionCache()
        episodesCache = SessionCache()
    }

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
        return runCatching { withContext(Dispatchers.IO) { client.authenticate() } }.mapCatching { auth ->
            check(auth.userInfo?.isAuthenticated == true) { "Authentication rejected by the panel" }
            withContext(Dispatchers.IO) { credentialsStore.save(creds) }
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
        if (_credentials.value == creds && api != null) return
        clearCatalogues()
        api = client
        _credentials.value = creds
    }

    suspend fun logout() {
        credentialsStore.clear()
        _credentials.value = null
        api = null
        clearCatalogues()
    }

    suspend fun categories(type: ContentType): List<Category> {
        val client = requireApi()
        return categoriesCache.get(type) {
            withContext(Dispatchers.IO) {
                when (type) {
                    ContentType.LIVE -> client.getLiveCategories()
                    ContentType.VOD -> client.getVodCategories()
                    ContentType.SERIES -> client.getSeriesCategories()
                }
            }
        }
    }

    internal suspend fun catalogue(type: ContentType): Catalogue {
        val client = requireApi()
        return itemsCache.get(type) {
            withContext(Dispatchers.IO) {
                val items = when (type) {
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
                Catalogue(items)
            }
        }
    }

    suspend fun seriesInfo(seriesId: Int): SeriesInfoResponse {
        val client = requireApi()
        return episodesCache.get(seriesId) {
            withContext(Dispatchers.IO) { client.getSeriesInfo(seriesId) }
        }
    }

    suspend fun search(query: String): Map<ContentType, List<BrowseItem>> = coroutineScope {
        val q = query.trim()
        if (q.isEmpty()) return@coroutineScope emptyMap()
        ContentType.entries.map { type ->
            async {
                val section = catalogue(type)
                type to withContext(Dispatchers.Default) { section.matching(q) }
            }
        }.awaitAll().toMap().filterValues { it.isNotEmpty() }
    }
}
