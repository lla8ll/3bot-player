package dev.bot3.player

import android.content.Context
import dev.bot3.player.data.SessionRepository
import dev.bot3.player.data.library.AppDatabase
import dev.bot3.player.data.library.LibraryRepository
import dev.bot3.player.data.library.PlaybackTarget
import dev.bot3.player.data.store.CredentialsStore
import kotlinx.coroutines.flow.MutableStateFlow

/** Tiny manual dependency container (no DI framework needed at this size). */
class AppContainer(context: Context) {

    val credentialsStore = CredentialsStore(context.applicationContext)

    val sessionRepository = SessionRepository(credentialsStore)

    private val database = AppDatabase.create(context.applicationContext)

    val libraryRepository = LibraryRepository(
        favoriteDao = database.favoriteDao(),
        historyDao = database.watchHistoryDao()
    )

    /**
     * The item the user picked to watch. Kept in memory (never persisted with
     * a URL); PlayerScreen resolves the actual stream URL from credentials.
     */
    val pendingPlayback = MutableStateFlow<PlaybackTarget?>(null)
}
