package com.example

import android.app.Application
import com.example.core.accounts.LocalOfflineAccountProvider
import com.example.core.download.MojangDownloader
import com.example.core.launch.LaunchCoordinator
import com.example.core.logs.LogBus
import com.example.core.runtime.RuntimeManager
import com.example.data.local.AppDatabase
import com.example.data.local.LocalRepository
import com.example.data.local.SettingsStore

class AppContainer(application: Application) {
    private val database = AppDatabase.getInstance(application)
    val repository = LocalRepository(database.accountDao(), database.instanceDao())
    val settingsStore = SettingsStore(application)
    val runtimeManager = RuntimeManager(application)
    val accountProvider = LocalOfflineAccountProvider()
    val downloader = MojangDownloader(runtimeManager.sharedMinecraftRoot)
    val logBus = LogBus()
    val launchCoordinator = LaunchCoordinator(
        runtimeManager = runtimeManager,
        downloader = downloader,
        accountProvider = accountProvider,
        logBus = logBus
    )
}

class KubeLaunchApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
