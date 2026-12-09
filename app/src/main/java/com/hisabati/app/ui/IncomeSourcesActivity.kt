package com.hisabati.app.ui

import android.content.res.ColorStateList
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.R
import com.hisabati.app.data.IncomeSource
import com.hisabati.app.databinding.DialogSourceBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.ThousandsWatcher
import com.hisabati.app.util.col
import com.hisabati.app.util.confirm
import com.hisabati.app.util.dao
import com.hisabati.app.util.formDialog
import kotlinx.coroutines.launch

class IncomeSourcesActivity : SimpleListActivity() {

    override fun screenTitle() = "مصادر الدخل"

    override fun onAdd() = edit(null)

    override suspend fun load() {
        val list = dao().sources()
        b.txtHeader.isVisible = true
        b.txtHeader.text = "الدخل الدوري (كالراتب والإيجار) يظهر في الرئيسية عند موعده لتسجّله بضغطة واحدة. " +
            "حدّد مصدراً واحداً على أنه «الراتب» ليُستعمل في حساب الفترة من راتب إلى راتب."
        b.container.removeAllViews()
        list.forEach { s ->
            val r = newRow()
            r.dot.backgroundTintList = ColorStateList.valueOf(col(R.color.income))
            r.txtTitle.text = if (s.isSalary) "${s.name} (الراتب)" else s.name
            r.txtSubtitle.text = if (s.recurring) "دوري · يوم ${s.dayOfMonth} من كل شهر" else "متغيّر · تسجّله عند استلامه"
            r.txtAmount.text = if (s.amount > 0) Fmt.num(s.amount) else ""
            r.txtAmount.setTextColor(col(R.color.income))
            r.root.setOnClickListener { edit(s) }
            b.container.addView(r.root)
        }
        b.cardList.isVisible = list.isNotEmpty()
        b.txtEmpty.isVisible = list.isEmpty()
        b.txtEmpty.text = "لا توجد مصادر دخل. اضغط «إضافة»."
    }

    private fun edit(s: IncomeSource?) {
        val d = DialogSourceBinding.inflate(layoutInflater)
        d.etName.setText(s?.name ?: "")
        d.switchRecurring.isChecked = s?.recurring ?: true
        d.etAmount.addTextChangedListener(ThousandsWatcher(d.etAmount))
        if (s != null && s.amount > 0) d.etAmount.setText(Fmt.num(s.amount))
        d.etDay.setText((s?.dayOfMonth ?: 1).toString())
        d.switchSalary.isChecked = s?.isSalary ?: false
        fun sync() {
            val rec = d.switchRecurring.isChecked
            d.tilDay.isVisible = rec
        }
        sync()
        d.switchRecurring.setOnCheckedChangeListener { _, _ -> sync() }

        val onDelete: (() -> Unit)? = s?.let { src ->
            {
                confirm("حذف المصدر", "سيختفي «${src.name}» من القوائم، ويبقى دخله السابق في التقارير.", "حذف") {
                    lifecycleScope.launch { dao().updateSource(src.copy(archived = true, isSalary = false)) }
                }
            }
        }
        formDialog(
            if (s == null) "مصدر دخل جديد" else "تعديل مصدر الدخل", d.root,
            neutral = if (s != null) "حذف" else null, onNeutral = onDelete
        ) { dlg ->
            val name = d.etName.text?.toString()?.trim() ?: ""
            if (name.isEmpty()) {
                d.tilName.error = "أدخل الاسم"
                return@formDialog
            }
            val dom = d.etDay.text?.toString()?.toIntOrNull() ?: 1
            if (d.switchRecurring.isChecked && dom !in 1..31) {
                d.tilDay.error = "من 1 إلى 31"
                return@formDialog
            }
            val amount = Fmt.parse(d.etAmount.text?.toString()) ?: 0L
            val salary = d.switchSalary.isChecked
            val item = IncomeSource(
                id = s?.id ?: 0,
                name = name,
                recurring = d.switchRecurring.isChecked,
                amount = amount,
                dayOfMonth = dom.coerceIn(1, 31),
                isSalary = salary
            )
            lifecycleScope.launch {
                val id = if (s == null) dao().insertSource(item) else {
                    dao().updateSource(item)
                    item.id
                }
                if (salary) dao().clearSalaryExcept(id)
            }
            dlg.dismiss()
        }
    }
}
