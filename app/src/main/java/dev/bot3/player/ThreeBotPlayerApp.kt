package dev.bot3.player

import android.app.Application

class ThreeBotPlayerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // LoginViewModel owns restoration. Home observes the activated session.
        container = AppContainer(this)
    }
}
