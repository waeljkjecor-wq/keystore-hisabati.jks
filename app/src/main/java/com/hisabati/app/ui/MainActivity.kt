package com.hisabati.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hisabati.app.R
import com.hisabati.app.databinding.ActivityMainBinding
import com.hisabati.app.util.DAY_MS
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.Prefs
import com.hisabati.app.util.dao
import com.hisabati.app.util.rtl
import com.hisabati.app.util.toast
import com.hisabati.app.work.ReminderWorker
import kotlinx.coroutines.launch

class MainActivity : BaseActivity() {

    private lateinit var b: ActivityMainBinding

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) ReminderWorker.runNow(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // واجهة عربية دائماً حتى لو كانت لغة الهاتف غير العربية
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ar"))
        }
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.bottomNav.setOnItemSelectedListener { show(it.itemId); true }
        if (savedInstanceState == null) b.bottomNav.selectedItemId = R.id.nav_home

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            ReminderWorker.runNow(this)
        }
    }

    fun select(id: Int) {
        b.bottomNav.selectedItemId = id
    }

    private fun show(id: Int) {
        val fm = supportFragmentManager
        val tag = "tab_$id"
        val tx = fm.beginTransaction()
        fm.fragments.forEach { if (it.tag?.startsWith("tab_") == true) tx.hide(it) }
        val existing = fm.findFragmentByTag(tag)
        if (existing != null) {
            tx.show(existing)
        } else {
            val f: Fragment = when (id) {
                R.id.nav_tx -> TransactionsFragment()
                R.id.nav_debts -> DebtsFragment()
                R.id.nav_reports -> ReportsFragment()
                R.id.nav_more -> MoreFragment()
                else -> HomeFragment()
            }
            tx.add(R.id.container, f, tag)
        }
        tx.commit()
    }

    fun reloadAll() {
        supportFragmentManager.fragments.forEach { (it as? LiveFragment)?.reload() }
    }

    fun choosePeriodMode() {
        val items = arrayOf(
            "شهري: من 1 إلى آخر الشهر",
            "من راتب إلى راتب",
            "فترة مخصّصة: تختار البداية والنهاية"
        )
        val current = Prefs.periodMode(this)
        val d = MaterialAlertDialogBuilder(this)
            .setTitle("طريقة حساب الفترة")
            .setSingleChoiceItems(items, current) { dlg, which ->
                dlg.dismiss()
                if (which == PeriodCalc.CUSTOM) {
                    val picker = MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText("اختر بداية الفترة ونهايتها")
                        .build()
                    picker.addOnPositiveButtonClickListener { sel ->
                        val s: Long? = sel.first
                        val e: Long? = sel.second
                        if (s != null && e != null) {
                            Prefs.setCustomRange(this, s / DAY_MS, e / DAY_MS)
                            Prefs.setPeriodMode(this, PeriodCalc.CUSTOM)
                            reloadAll()
                        }
                    }
                    picker.show(supportFragmentManager, "range")
                } else {
                    Prefs.setPeriodMode(this, which)
                    if (which == PeriodCalc.SALARY) {
                        lifecycleScope.launch {
                            val s = dao().salarySource()
                            if (s == null) toast("حدّد أي مصدر دخل هو «الراتب» من: المزيد ← مصادر الدخل")
                        }
                    }
                    reloadAll()
                }
            }
            .setNegativeButton("إلغاء", null)
            .create()
        d.show()
        d.rtl()
    }
}
