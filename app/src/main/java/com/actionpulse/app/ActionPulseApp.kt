package com.actionpulse.app

import android.app.Application
import com.actionpulse.app.core.network.NetworkModule
import com.actionpulse.app.core.security.EncryptedTokenStore
import com.actionpulse.app.core.storage.PreferencesStore
import com.actionpulse.app.core.util.ApkDownloader
import com.actionpulse.app.data.local.ActionPulseDatabase
import com.actionpulse.app.data.repository.GitHubRepository

class AppContainer(application: Application) {
    val tokenStore = EncryptedTokenStore(application)
    val preferencesStore = PreferencesStore(application)
    val networkModule = NetworkModule(tokenStore)
    val database = ActionPulseDatabase.getInstance(application)
    val repository = GitHubRepository(networkModule, tokenStore, database.dao())
    val apkDownloader = ApkDownloader(application, networkModule)
}

class ActionPulseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
