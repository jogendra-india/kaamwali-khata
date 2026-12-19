package com.kaamwalikhata.app

import android.app.Application
import android.content.Context
import com.kaamwalikhata.app.crash.CrashLog
import com.kaamwalikhata.app.data.KhataDb
import com.kaamwalikhata.app.data.Repository
import com.kaamwalikhata.app.data.Settings
import com.kaamwalikhata.app.data.SettingsStore
import com.kaamwalikhata.app.data.Snapshot
import com.kaamwalikhata.app.notify.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.kaamwalikhata.app.widget.TodayWidget

/** Manual dependency container: one database, one repository, one settings store. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db: KhataDb = KhataDb.build(context)
    val repo = Repository(db)
    val settingsStore = SettingsStore(context)

    /** Shared live view of all data, so every screen reads the same snapshot. */
    val snapshot: StateFlow<Snapshot?> = repo.snapshot.stateIn(scope, SharingStarted.Eagerly, null)
    val settings: StateFlow<Settings?> = settingsStore.flow.stateIn(scope, SharingStarted.Eagerly, null)
}

class KhataApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        container = AppContainer(this)
        Reminders.createChannels(this)
        Reminders.scheduleAll(this)
        // Keep the home-screen widget in step with every change, from the app, a notification or the widget.
        container.scope.launch {
            container.snapshot.filterNotNull().collectLatest {
                delay(500)
                TodayWidget.refresh(this@KhataApp)
            }
        }
    }
}

val Context.container: AppContainer get() = (applicationContext as KhataApp).container
