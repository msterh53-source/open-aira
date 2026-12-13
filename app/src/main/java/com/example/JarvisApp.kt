package com.example

import android.app.Application
import com.example.di.AppContainer
import com.example.reminders.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class JarvisApp : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifications.ensureChannel(this)
        appScope.launch {
            container.skillRepository.ensureBuiltInsSeeded()
            container.backgroundTaskScheduler.rescheduleAllEnabled(
                container.backgroundTaskRepository.getAll()
            )
        }
    }
}
