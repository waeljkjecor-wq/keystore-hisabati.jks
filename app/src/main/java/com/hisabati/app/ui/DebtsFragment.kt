package com.hisabati.app.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.R
import com.hisabati.app.data.Debt
import com.hisabati.app.data.DebtPayment
import com.hisabati.app.data.DebtRow
import com.hisabati.app.databinding.DialogAmountBinding
import com.hisabati.app.databinding.DialogDebtBinding
import com.hisabati.app.databinding.FragmentDebtsBinding
import com.hisabati.app.databinding.ItemDebtBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.ThousandsWatcher
import com.hisabati.app.util.choose
import com.hisabati.app.util.col
import com.hisabati.app.util.confirm
import com.hisabati.app.util.dao
import com.hisabati.app.util.formDialog
import com.hisabati.app.util.info
import com.hisabati.app.util.pickDate
import com.hisabati.app.util.today
import kotlinx.coroutines.launch

class DebtsFragment : LiveFragment() {

    private var _b: FragmentDebtsBinding? = null
    private val b get() = _b!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentDebtsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.fabAdd.setOnClickListener { editDebt(null, 0) }
        b.toggleFilter.addOnButtonCheckedListener { _, _, checked -> if (checked) reload() }
    }

    override suspend fun load() {
        val ctx = context ?: return
        val rows = ctx.dao().debtRows()
        if (_b == null) return

        val open = rows.filter { !it.closed() }
        val toMe = open.filter { it.debt.direction == Debt.OWED_TO_ME }
        val iOwe = open.filter { it.debt.direction == Debt.I_OWE }
        b.txtToMe.text = Fmt.num(toMe.sumOf { it.remaining() })
        b.txtToMeCount.text = Fmt.people(toMe.map { it.debt.person.trim() }.distinct().size)
        b.txtIOwe.text = Fmt.num(iOwe.sumOf { it.remaining() })
        b.txtIOweCount.text = Fmt.people(iOwe.map { it.debt.person.trim() }.distinct().size)

        val filtered = when (b.toggleFilter.checkedButtonId) {
            R.id.btnToMe -> rows.filter { it.debt.direction == Debt.OWED_TO_ME }
            R.id.btnIOwe -> rows.filter { it.debt.direction == Debt.I_OWE }
            else -> rows
        }.sortedWith(compareBy<DebtRow>({ it.closed() }, { it.debt.dueDay ?: Long.MAX_VALUE }))

        b.containerDebts.removeAllViews()
        b.txtEmpty.isVisible = filtered.isEmpty()
        val t = today()
        filtered.forEach { r ->
            val d = r.debt
            val ib = ItemDebtBinding.inflate(layoutInflater, b.containerDebts, false)
            val toMeDebt = d.direction == Debt.OWED_TO_ME
            val closed = r.closed()
            val main = ctx.col(if (toMeDebt) R.color.income else R.color.expense)
            val overdue = !closed && d.dueDay != null && (d.dueDay ?: 0) < t

            ib.txtPerson.text = d.person
            val badgeColor = when {
                closed -> ctx.col(R.color.outline)
                overdue -> ctx.col(R.color.expense)
                else -> main
            }
            ib.txtBadge.text = when {
                closed -> "مسدَّد بالكامل"
                else -> (if (toMeDebt) "لي" else "عليّ") + (d.dueDay?.let { " · " + Fmt.relDays(it) } ?: "")
            }
            ib.txtBadge.setTextColor(badgeColor)
            ib.txtBadge.backgroundTintList = ColorStateList.valueOf(ColorUtils.setAlphaComponent(badgeColor, 0x26))
            val noteParts = ArrayList<String>()
            noteParts.add("منذ ${Fmt.date(d.startDay)}")
            d.dueDay?.let { noteParts.add("الاستحقاق ${Fmt.date(it)}") }
            if (d.note.isNotBlank()) noteParts.add(d.note)
            ib.txtNote.text = noteParts.joinToString(" · ")

            val pct = if (d.amount > 0) (r.paid * 100 / d.amount).toInt().coerceIn(0, 100) else 0
            ib.progress.setIndicatorColor(main)
            ib.progress.setProgressCompat(pct, false)
            ib.txtTotal.text = Fmt.num(d.amount)
            ib.txtPaid.text = Fmt.num(r.paid)
            ib.txtRemain.text = Fmt.num(r.remaining())
            ib.txtRemain.setTextColor(main)

            ib.btnPay.isVisible = !closed
            ib.btnPay.text = if (toMeDebt) "استلام دفعة" else "تسديد دفعة"
            ib.btnPay.setOnClickListener { payDialog(r) }
            ib.btnHistory.setOnClickListener { history(r) }
            ib.root.alpha = if (closed) 0.6f else 1f
            ib.root.setOnClickListener {
                ctx.choose(d.person, arrayOf("تعديل", "حذف")) { w ->
                    if (w == 0) editDebt(d, r.paid)
                    else ctx.confirm("حذف الدين", "سيُحذف دين «${d.person}» مع كل دفعاته. لا يمكن التراجع.", "حذف") {
                        viewLifecycleOwner.lifecycleScope.launch {
                            ctx.dao().deletePaymentsOf(d.id)
                            ctx.dao().deleteDebt(d)
                        }
                    }
                }
            }
            b.containerDebts.addView(ib.root)
        }
    }

    private fun payDialog(r: DebtRow) {
        val ctx = requireContext()
        val d = r.debt
        val db = DialogAmountBinding.inflate(layoutInflater)
        var day = today()
        db.txtInfo.isVisible = true
        db.txtInfo.text = "المتبقي: ${Fmt.money(r.remaining())}"
        db.etAmount.addTextChangedListener(ThousandsWatcher(db.etAmount))
        db.etAmount.setText(Fmt.num(r.remaining()))
        db.btnDate.text = Fmt.date(day)
        db.btnDate.setOnClickListener {
            requireActivity().pickDate(day) { day = it; db.btnDate.text = Fmt.date(it) }
        }
        val title = if (d.direction == Debt.OWED_TO_ME) "استلام دفعة من ${d.person}" else "تسديد دفعة إلى ${d.person}"
        ctx.formDialog(title, db.root) { dlg ->
            val a = Fmt.parse(db.etAmount.text?.toString())
            if (a == null || a <= 0) {
                db.tilAmount.error = "أدخل مبلغاً صحيحاً"
                return@formDialog
            }
            if (a > r.remaining()) {
                db.tilAmount.error = "المبلغ أكبر من المتبقي"
                return@formDialog
            }
            val note = db.etNote.text?.toString()?.trim() ?: ""
            viewLifecycleOwner.lifecycleScope.launch {
                ctx.dao().insertPayment(DebtPayment(debtId = d.id, amount = a, day = day, note = note))
            }
            dlg.dismiss()
        }
    }

    private fun history(r: DebtRow) {
        val ctx = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val list = ctx.dao().payments(r.debt.id)
            if (list.isEmpty()) {
                ctx.info("سجل الدفعات", "لا توجد دفعات مسجّلة بعد.")
                return@launch
            }
            val items = list.map { p ->
                "${Fmt.date(p.day)} — ${Fmt.money(p.amount)}" + if (p.note.isNotBlank()) " · ${p.note}" else ""
            }.toTypedArray()
            ctx.choose("سجل الدفعات (اضغط للحذف)", items) { w ->
                val p = list[w]
                ctx.confirm("حذف الدفعة", "حذف دفعة ${Fmt.money(p.amount)} بتاريخ ${Fmt.date(p.day)}؟", "حذف") {
                    viewLifecycleOwner.lifecycleScope.launch { ctx.dao().deletePayment(p) }
                }
            }
        }
    }

    private fun editDebt(existing: Debt?, paid: Long) {
        val ctx = requireContext()
        val db = DialogDebtBinding.inflate(layoutInflater)
        var due: Long? = existing?.dueDay
        db.toggleDir.check(if (existing?.direction == Debt.I_OWE) R.id.btnIOwe else R.id.btnToMe)
        db.etPerson.setText(existing?.person ?: "")
        db.etAmount.addTextChangedListener(ThousandsWatcher(db.etAmount))
        if (existing != null) db.etAmount.setText(Fmt.num(existing.amount))
        db.etNote.setText(existing?.note ?: "")

        fun showDue() {
            db.btnDue.text = due?.let { "الاستحقاق: " + Fmt.date(it) } ?: "تاريخ الاستحقاق (اختياري)"
        }
        showDue()
        db.btnDue.setOnClickListener {
            if (due == null) {
                requireActivity().pickDate(null, "تاريخ الاستحقاق") { due = it; showDue() }
            } else {
                ctx.choose("تاريخ الاستحقاق", arrayOf("تغيير التاريخ", "إزالة التاريخ")) { w ->
                    if (w == 0) requireActivity().pickDate(due, "تاريخ الاستحقاق") { due = it; showDue() }
                    else { due = null; showDue() }
                }
            }
        }

        ctx.formDialog(if (existing == null) "دين جديد" else "تعديل الدين", db.root) { dlg ->
            val person = db.etPerson.text?.toString()?.trim() ?: ""
            val amount = Fmt.parse(db.etAmount.text?.toString())
            if (person.isEmpty()) {
                db.tilPerson.error = "أدخل اسم الشخص"
                return@formDialog
            }
            if (amount == null || amount <= 0) {
                db.tilAmount.error = "أدخل المبلغ"
                return@formDialog
            }
            if (amount < paid) {
                db.tilAmount.error = "المبلغ أقل من المسدَّد (${Fmt.num(paid)})"
                return@formDialog
            }
            val dir = if (db.toggleDir.checkedButtonId == R.id.btnIOwe) Debt.I_OWE else Debt.OWED_TO_ME
            val note = db.etNote.text?.toString()?.trim() ?: ""
            viewLifecycleOwner.lifecycleScope.launch {
                if (existing == null) {
                    ctx.dao().insertDebt(
                        Debt(person = person, direction = dir, amount = amount, startDay = today(), dueDay = due, note = note)
                    )
                } else {
                    ctx.dao().updateDebt(
                        existing.copy(person = person, direction = dir, amount = amount, dueDay = due, note = note)
                    )
                }
            }
            dlg.dismiss()
        }
    }
}
