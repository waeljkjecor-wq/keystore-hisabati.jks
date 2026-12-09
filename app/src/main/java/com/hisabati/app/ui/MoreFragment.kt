package com.hisabati.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.App
import com.hisabati.app.BuildConfig
import com.hisabati.app.databinding.FragmentMoreBinding
import com.hisabati.app.util.Backup
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.Prefs
import com.hisabati.app.util.choose
import com.hisabati.app.util.confirm
import com.hisabati.app.util.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class MoreFragment : LiveFragment() {

    private var _b: FragmentMoreBinding? = null
    private val b get() = _b!!

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) doExport(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) doImport(uri)
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentMoreBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        b.rowSources.setOnClickListener { startActivity(Intent(ctx, IncomeSourcesActivity::class.java)) }
        b.rowCategories.setOnClickListener { startActivity(Intent(ctx, CategoriesActivity::class.java)) }
        b.rowGoals.setOnClickListener { startActivity(Intent(ctx, GoalsActivity::class.java)) }
        b.rowReminders.setOnClickListener { startActivity(Intent(ctx, RemindersActivity::class.java)) }
        b.rowPeriod.setOnClickListener { (activity as? MainActivity)?.choosePeriodMode() }
        b.rowBackup.setOnClickListener { exportLauncher.launch("hisabati-backup-${LocalDate.now()}.zip") }
        b.rowRestore.setOnClickListener {
            ctx.confirm(
                "استعادة نسخة احتياطية",
                "ستُستبدل كل البيانات الحالية بمحتوى النسخة التي تختارها، ثم يُعاد تشغيل التطبيق. هل تريد المتابعة؟",
                "اختيار الملف"
            ) { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
        }
        b.rowTheme.setOnClickListener {
            ctx.choose("المظهر", arrayOf("تلقائي حسب الهاتف", "فاتح", "داكن")) { w ->
                val m = when (w) {
                    1 -> AppCompatDelegate.MODE_NIGHT_NO
                    2 -> AppCompatDelegate.MODE_NIGHT_YES
                    else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                }
                Prefs.setNightMode(ctx, m)
                AppCompatDelegate.setDefaultNightMode(m)
            }
        }
        b.switchLock.isChecked = Prefs.lock(ctx)
        b.switchLock.setOnCheckedChangeListener { _, on ->
            if (on) {
                val can = BiometricManager.from(ctx).canAuthenticate(BaseActivity.AUTHENTICATORS)
                if (can != BiometricManager.BIOMETRIC_SUCCESS) {
                    ctx.toast("فعّل قفل الشاشة (بصمة أو رمز) في إعدادات الهاتف أولاً")
                    b.switchLock.isChecked = false
                    return@setOnCheckedChangeListener
                }
                App.unlocked = true
            }
            Prefs.setLock(ctx, on)
        }
        b.txtVersion.text = "حساباتي · الإصدار ${BuildConfig.VERSION_NAME}"
    }

    override suspend fun load() {
        val ctx = context ?: return
        if (_b == null) return
        b.txtPeriodValue.text = PeriodCalc.modeName(Prefs.periodMode(ctx))
        b.txtThemeValue.text = when (Prefs.nightMode(ctx)) {
            AppCompatDelegate.MODE_NIGHT_NO -> "فاتح"
            AppCompatDelegate.MODE_NIGHT_YES -> "داكن"
            else -> "تلقائي حسب الهاتف"
        }
    }

    private fun doExport(uri: Uri) {
        val ctx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    Backup.export(ctx, uri)
                    true
                } catch (e: Exception) {
                    false
                }
            }
            ctx.toast(if (ok) "تم حفظ النسخة الاحتياطية. احفظها في Google Drive أو أرسلها لنفسك." else "تعذّر حفظ النسخة")
        }
    }

    private fun doImport(uri: Uri) {
        val act = requireActivity()
        viewLifecycleOwner.lifecycleScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    Backup.restore(act.applicationContext, uri)
                } catch (e: Exception) {
                    false
                }
            }
            if (ok) {
                act.applicationContext.toast("تمت الاستعادة بنجاح")
                Backup.restart(act)
            } else {
                act.toast("الملف ليس نسخة احتياطية صالحة من حساباتي")
            }
        }
    }
}
