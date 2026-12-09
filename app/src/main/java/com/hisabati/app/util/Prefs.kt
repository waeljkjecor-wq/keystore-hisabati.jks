package com.hisabati.app.util

import android.content.Context
import android.content.SharedPreferences
import androidx.appcompat.app.AppCompatDelegate

object Prefs {
    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("hisabati_prefs", Context.MODE_PRIVATE)

    fun periodMode(c: Context): Int = sp(c).getInt("period_mode", PeriodCalc.SALARY)
    fun setPeriodMode(c: Context, m: Int) = sp(c).edit().putInt("period_mode", m).apply()

    fun customRange(c: Context): Pair<Long, Long>? {
        val s = sp(c).getLong("custom_start", -1)
        val e = sp(c).getLong("custom_end", -1)
        return if (s >= 0 && e >= s) s to e else null
    }

    fun setCustomRange(c: Context, start: Long, end: Long) =
        sp(c).edit().putLong("custom_start", start).putLong("custom_end", end).apply()

    fun lock(c: Context): Boolean = sp(c).getBoolean("lock", false)
    fun setLock(c: Context, on: Boolean) = sp(c).edit().putBoolean("lock", on).apply()

    fun nightMode(c: Context): Int = sp(c).getInt("night", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
    fun setNightMode(c: Context, m: Int) = sp(c).edit().putInt("night", m).apply()

    fun lastNotified(c: Context, key: String): Long = sp(c).getLong("n_$key", -1)
    fun setNotified(c: Context, key: String, day: Long) = sp(c).edit().putLong("n_$key", day).apply()
}
