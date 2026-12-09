package com.hisabati.app.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hisabati.app.App
import com.hisabati.app.R
import com.hisabati.app.data.Debt
import com.hisabati.app.ui.MainActivity
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Prefs
import com.hisabati.app.util.dao
import com.hisabati.app.util.today
import java.util.concurrent.TimeUnit

/** يفحص المواعيد عدة مرات يومياً ويرسل إشعاراً واحداً في اليوم لكل موعد */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        return try {
            checkAll(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Result.success()
        }
    }

    companion object {
        fun schedule(c: Context) {
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(6, TimeUnit.HOURS).build()
            WorkManager.getInstance(c)
                .enqueueUniquePeriodicWork("hisabati_reminders", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runNow(c: Context) {
            WorkManager.getInstance(c).enqueueUniqueWork(
                "hisabati_now", ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<ReminderWorker>().build()
            )
        }

        suspend fun checkAll(c: Context) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            val t = today()
            val dao = c.dao()

            dao.activeReminders().forEach { r ->
                if (t >= r.dueDay - r.daysBefore) {
                    val key = "r${r.id}"
                    if (Prefs.lastNotified(c, key) != t) {
                        val text = "${Fmt.money(r.amount)} · ${Fmt.relDays(r.dueDay)}"
                        notify(c, 1000 + r.id.toInt(), r.title, text)
                        Prefs.setNotified(c, key, t)
                    }
                }
            }

            dao.debtRows().forEach { d ->
                val due = d.debt.dueDay
                if (due != null && !d.closed() && t >= due - 2) {
                    val key = "d${d.debt.id}"
                    if (Prefs.lastNotified(c, key) != t) {
                        val title = if (d.debt.direction == Debt.I_OWE) "دين عليك لـ ${d.debt.person}"
                        else "دين لك عند ${d.debt.person}"
                        val text = "المتبقي ${Fmt.money(d.remaining())} · ${Fmt.relDays(due)}"
                        notify(c, 500000 + d.debt.id.toInt(), title, text)
                        Prefs.setNotified(c, key, t)
                    }
                }
            }
        }

        @SuppressLint("MissingPermission")
        private fun notify(c: Context, id: Int, title: String, text: String) {
            val intent = Intent(c, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val pi = PendingIntent.getActivity(
                c, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val n = NotificationCompat.Builder(c, App.CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            try {
                NotificationManagerCompat.from(c).notify(id, n)
            } catch (e: SecurityException) {
                // لا يوجد إذن إشعارات
            }
        }
    }
}
