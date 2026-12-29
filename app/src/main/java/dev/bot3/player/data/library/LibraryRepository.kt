package dev.bot3.player.data.library

import kotlinx.coroutines.flow.Flow

/** Favorites + watch history / resume positions, all stored locally in Room. */
class LibraryRepository(
    private val favoriteDao: FavoriteDao,
    private val historyDao: WatchHistoryDao
) {
    val favorites: Flow<List<FavoriteEntity>> = favoriteDao.observeAll()
    val favoriteKeys: Flow<List<String>> = favoriteDao.observeKeys()
    val recentHistory: Flow<List<WatchHistoryEntity>> = historyDao.observeRecent()

    suspend fun setFavorite(target: PlaybackTarget, favorite: Boolean) {
        if (favorite) {
            favoriteDao.insert(FavoriteEntity.fromTarget(target))
        } else {
            favoriteDao.delete(target.key)
        }
    }

    suspend fun historyEntry(target: PlaybackTarget): WatchHistoryEntity? =
        historyDao.find(target.key)

    suspend fun recordProgress(target: PlaybackTarget, positionMs: Long, durationMs: Long) {
        historyDao.upsert(
            WatchHistoryEntity.fromTarget(
                target = target,
                positionMs = positionMs.coerceAtLeast(0),
                durationMs = durationMs.coerceAtLeast(0)
            )
        )
    }

    suspend fun removeFromHistory(target: PlaybackTarget) = historyDao.delete(target.key)

    suspend fun clearHistory() = historyDao.clearAll()
}
