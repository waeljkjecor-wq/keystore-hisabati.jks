package com.hisabati.app.ui

import android.content.res.ColorStateList
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.R
import com.hisabati.app.data.Category
import com.hisabati.app.data.Reminder
import com.hisabati.app.data.Txn
import com.hisabati.app.databinding.DialogReminderBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.ThousandsWatcher
import com.hisabati.app.util.choose
import com.hisabati.app.util.col
import com.hisabati.app.util.confirm
import com.hisabati.app.util.dao
import com.hisabati.app.util.formDialog
import com.hisabati.app.util.pickDate
import com.hisabati.app.util.toast
import com.hisabati.app.util.today
import com.hisabati.app.work.ReminderWorker
import kotlinx.coroutines.launch
import java.time.LocalDate

class RemindersActivity : SimpleListActivity() {

    override fun screenTitle() = "التذكيرات والأقساط"

    override fun onAdd() {
        lifecycleScope.launch { edit(null, dao().categories()) }
    }

    private fun kindName(k: Int) = when (k) {
        Reminder.INSTALLMENT -> "قسط"
        Reminder.OTHER -> "موعد"
        else -> "فاتورة"
    }

    override suspend fun load() {
        val list = dao().reminders()
        val cats = dao().categories()
        val t = today()
        b.txtHeader.isVisible = true
        b.txtHeader.text = "يصلك إشعار قبل كل موعد بالأيام التي تحددها. اضغط «دفعت» ليُسجَّل المبلغ كمصروف وينتقل الموعد للشهر التالي."
        b.container.removeAllViews()
        list.forEach { r ->
            val row = newRow()
            val color = when {
                !r.active -> col(R.color.outline)
                r.dueDay < t -> col(R.color.expense)
                else -> col(R.color.warn)
            }
            row.dot.backgroundTintList = ColorStateList.valueOf(color)
            row.txtTitle.text = r.title
            val parts = ArrayList<String>()
            parts.add(kindName(r.kind))
            if (r.active) {
                parts.add(Fmt.date(r.dueDay))
                parts.add(Fmt.relDays(r.dueDay))
                if (r.kind == Reminder.INSTALLMENT && r.totalCount > 0) parts.add("القسط ${r.paidCount + 1} من ${r.totalCount}")
                else if (r.repeatMonthly) parts.add("شهري")
            } else {
                parts.add(if (r.kind == Reminder.INSTALLMENT) "اكتملت الأقساط" else "مدفوع")
            }
            row.txtSubtitle.text = parts.joinToString(" · ")
            if (r.active && r.dueDay < t) row.txtSubtitle.setTextColor(col(R.color.expense))
            row.txtAmount.text = Fmt.num(r.amount)
            row.btnAction.isVisible = r.active
            row.btnAction.text = "دفعت"
            row.btnAction.setOnClickListener { markPaid(r, cats) }
            row.root.alpha = if (r.active) 1f else 0.55f
            row.root.setOnClickListener { edit(r, cats) }
            b.container.addView(row.root)
        }
        b.cardList.isVisible = list.isNotEmpty()
        b.txtEmpty.isVisible = list.isEmpty()
        b.txtEmpty.text = "لا توجد تذكيرات. أضف أقساطك وفواتيرك الشهرية ليصلك إشعار قبل موعدها."
    }

    private fun markPaid(r: Reminder, cats: List<Category>) {
        val cat = cats.find { it.id == r.categoryId }
        val msg = "${r.title}: ${Fmt.money(r.amount)}" +
            if (cat != null) "\nسيُسجَّل كمصروف اليوم في «${cat.name}»." else ""
        confirm("تسجيل الدفع", msg, "تم الدفع") {
            lifecycleScope.launch {
                if (cat != null && r.amount > 0) {
                    dao().insertTxn(
                        Txn(type = Txn.EXPENSE, amount = r.amount, day = today(), categoryId = cat.id, note = r.title)
                    )
                }
                val paid = r.paidCount + 1
                val inst = r.kind == Reminder.INSTALLMENT
                val done = (inst && r.totalCount > 0 && paid >= r.totalCount) || (!inst && !r.repeatMonthly)
                val next = if (done) r.dueDay else LocalDate.ofEpochDay(r.dueDay).plusMonths(1).toEpochDay()
                dao().updateReminder(r.copy(paidCount = paid, dueDay = next, active = !done))
                toast(if (done) "تم. اكتمل هذا الموعد." else "تم. الموعد القادم ${Fmt.date(next)}")
            }
        }
    }

    private fun edit(r: Reminder?, cats: List<Category>) {
        val d = DialogReminderBinding.inflate(layoutInflater)
        var kind = r?.kind ?: Reminder.BILL
        var due = r?.dueDay ?: today()
        var catId: Long? = r?.categoryId

        d.toggleKind.check(
            when (kind) {
                Reminder.INSTALLMENT -> com.hisabati.app.R.id.btnInstallment
                Reminder.OTHER -> com.hisabati.app.R.id.btnOther
                else -> com.hisabati.app.R.id.btnBill
            }
        )
        d.etTitle.setText(r?.title ?: "")
        d.etAmount.addTextChangedListener(ThousandsWatcher(d.etAmount))
        if (r != null) d.etAmount.setText(Fmt.num(r.amount))
        d.switchRepeat.isChecked = r?.repeatMonthly ?: true
        d.etCount.setText(if (r != null && r.totalCount > 0) r.totalCount.toString() else "")
        d.etPaid.setText((r?.paidCount ?: 0).toString())
        d.etBefore.setText((r?.daysBefore ?: 2).toString())

        fun sync() {
            val inst = kind == Reminder.INSTALLMENT
            d.tilCount.isVisible = inst
            d.tilPaid.isVisible = inst
            d.switchRepeat.isVisible = !inst
        }

        fun showDue() {
            d.btnDue.text = "الموعد القادم: ${Fmt.date(due)}"
        }

        fun showCat() {
            val name = cats.find { it.id == catId }?.name
            d.btnCategory.text = if (name != null) "عند الدفع يُسجَّل كمصروف في: $name" else "عند الدفع لا يُسجَّل كمصروف (اضغط للاختيار)"
        }
        sync()
        showDue()
        showCat()
        d.toggleKind.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                kind = when (id) {
                    com.hisabati.app.R.id.btnInstallment -> Reminder.INSTALLMENT
                    com.hisabati.app.R.id.btnOther -> Reminder.OTHER
                    else -> Reminder.BILL
                }
                sync()
            }
        }
        d.btnDue.setOnClickListener { pickDate(due, "تاريخ الموعد القادم") { due = it; showDue() } }
        d.btnCategory.setOnClickListener {
            val names = arrayOf("لا شيء") + cats.map { it.name }
            choose("سجّل الدفع كمصروف في", names) { w ->
                catId = if (w == 0) null else cats[w - 1].id
                showCat()
            }
        }

        val onDelete: (() -> Unit)? = r?.let { rem ->
            {
                confirm("حذف التذكير", "حذف «${rem.title}»؟", "حذف") {
                    lifecycleScope.launch { dao().deleteReminder(rem) }
                }
            }
        }
        formDialog(
            if (r == null) "تذكير جديد" else "تعديل التذكير", d.root,
            neutral = if (r != null) "حذف" else null, onNeutral = onDelete
        ) { dlg ->
            val title = d.etTitle.text?.toString()?.trim() ?: ""
            if (title.isEmpty()) {
                d.tilTitle.error = "أدخل العنوان"
                return@formDialog
            }
            val amount = Fmt.parse(d.etAmount.text?.toString()) ?: 0L
            val inst = kind == Reminder.INSTALLMENT
            val total = if (inst) (d.etCount.text?.toString()?.toIntOrNull() ?: 0) else 0
            val paid = if (inst) (d.etPaid.text?.toString()?.toIntOrNull() ?: 0) else (r?.paidCount ?: 0)
            if (inst && total > 0 && paid >= total) {
                d.tilPaid.error = "المدفوع يجب أن يكون أقل من العدد الكلي"
                return@formDialog
            }
            val before = (d.etBefore.text?.toString()?.toIntOrNull() ?: 2).coerceIn(0, 30)
            val item = Reminder(
                id = r?.id ?: 0,
                title = title,
                kind = kind,
                amount = amount,
                dueDay = due,
                repeatMonthly = inst || d.switchRepeat.isChecked,
                totalCount = total,
                paidCount = paid,
                daysBefore = before,
                categoryId = catId,
                active = true
            )
            lifecycleScope.launch {
                if (r == null) dao().insertReminder(item) else dao().updateReminder(item)
                ReminderWorker.runNow(this@RemindersActivity)
            }
            dlg.dismiss()
        }
    }
}
