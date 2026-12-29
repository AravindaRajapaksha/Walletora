package com.example.myapplication.walletora

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.myapplication.walletora.di.WalletoraAppContainer
import com.example.myapplication.walletora.reminders.WalletoraReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WalletoraApplication : Application() {
    lateinit var container: WalletoraAppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                appScope.launch {
                    container.appLockManager.onDeviceScreenLocked()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        container = WalletoraAppContainer(this)

        appScope.launch {
            container.appLockManager.evaluateOnAppStart()
            container.personalWorkspace.seeder.ensureSeeded()
            container.personalWorkspace.ledgerEngine.syncAllRecurringBillOccurrences()
            val savedMode = container.preferencesStore.getSnapshot().activeWorkspaceMode
            if (savedMode == com.example.myapplication.walletora.domain.model.WorkspaceMode.PRACTICE) {
                container.practiceWorkspace.seeder.ensureSeeded()
            }
        }

        WalletoraReminderScheduler.schedulePeriodicReminders(this)

        // Lock immediately when the physical device screen turns off / locks
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) {
                    container.appLockManager.onAppBackgrounded()
                }

                override fun onStart(owner: LifecycleOwner) {
                    appScope.launch {
                        container.appLockManager.onAppForegrounded()
                    }
                }
            }
        )
    }
}
