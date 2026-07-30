package com.obey.app

import android.app.Application
import com.obey.app.data.AppContainer

class ObeyApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Registering the LauncherApps callback here (not in the Activity) is what
        // lets a newly installed app become searchable without relaunching.
        container.appRepository.start()
    }
}
