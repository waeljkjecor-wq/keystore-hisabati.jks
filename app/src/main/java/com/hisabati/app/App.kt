package com.hisabati.app

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import com.hisabati.app.util.Prefs
import com.hisabati.app.work.ReminderWorker

class App : Application() {

    companion object {
        const val CHANNEL = "reminders"

        /** هل فُتح القفل في هذه الجلسة */
        @Volatile
        var unlocked = false

        private var started = 0
        private var backgroundAt = 0L
        private const val RELOCK_MS = 30_000L
    }

    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(Prefs.nightMode(this))

        val nm = getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, "التذكيرات والمواعيد", NotificationManager.IMPORTANCE_DEFAULT)
        ch.description = "تذكير بالأقساط والفواتير والديون المستحقة"
        nm.createNotificationChannel(ch)

        ReminderWorker.schedule(this)

        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (started == 0 && System.currentTimeMillis() - backgroundAt > RELOCK_MS) unlocked = false
                started++
            }

            override fun onActivityStopped(activity: Activity) {
                started = (started - 1).coerceAtLeast(0)
                if (started == 0) backgroundAt = System.currentTimeMillis()
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
