package dev.bot3.player

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ThreeBotPlayerApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Start restoring the saved session at process start, before any
        // screen composes. In v0.1.0 the restore was tied to the login
        // screen's ViewModel while Home loaded immediately, and the race
        // latched a permanent "no active session" error on Home.
        appScope.launch { container.sessionRepository.restoreStoredSession() }
    }
}
