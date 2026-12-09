package com.hisabati.app.ui

import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.data.Goal
import com.hisabati.app.data.GoalDeposit
import com.hisabati.app.data.GoalRow
import com.hisabati.app.databinding.DialogAmountBinding
import com.hisabati.app.databinding.DialogGoalBinding
import com.hisabati.app.databinding.ItemGoalBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Palette
import com.hisabati.app.util.ThousandsWatcher
import com.hisabati.app.util.choose
import com.hisabati.app.util.confirm
import com.hisabati.app.util.dao
import com.hisabati.app.util.formDialog
import com.hisabati.app.util.pickDate
import com.hisabati.app.util.today
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class GoalsActivity : SimpleListActivity() {

    override fun screenTitle() = "أهداف الادخار"

    override fun onAdd() = edit(null)

    override suspend fun load() {
        val list = dao().goalRows()
        val total = list.sumOf { it.saved }
        b.txtHeader.isVisible = true
        b.txtHeader.text = (if (total > 0) "مجموع المدّخر: ${Fmt.money(total)}\n" else "") +
            "المبلغ الذي تودعه في هدف يُخصم من «المتبقي» في الفترة التي أودعته فيها، فتعرف ما بقي للصرف فعلاً."
        b.container.removeAllViews()
        list.forEach { g -> b.container.addView(goalView(g)) }
        b.cardList.isVisible = list.isNotEmpty()
        b.txtEmpty.isVisible = list.isEmpty()
        b.txtEmpty.text = "لا توجد أهداف بعد. أضف هدفاً مثل «صندوق الطوارئ» أو «عمرة» وابدأ الإيداع."
    }

    private fun goalView(row: GoalRow): android.view.View {
        val g = row.goal
        val ib = ItemGoalBinding.inflate(layoutInflater, b.container, false)
        val pct = if (g.target > 0) (row.saved * 100 / g.target).toInt().coerceIn(0, 100) else 0
        ib.txtName.text = g.name
        ib.txtPct.text = "$pct%"
        ib.txtAmounts.text = "${Fmt.num(row.saved)} من ${Fmt.num(g.target)} ${Fmt.CUR}"
        ib.progress.setIndicatorColor(g.color)
        ib.progress.setProgressCompat(pct, false)
        val left = g.target - row.saved
        ib.txtHint.text = when {
            left <= 0 -> "اكتمل الهدف، أحسنت!"
            g.deadline != null -> {
                val dl = g.deadline ?: today()
                val months = ChronoUnit.MONTHS.between(YearMonth.now(), YearMonth.from(LocalDate.ofEpochDay(dl)))
                    .coerceAtLeast(1L)
                "متبقٍّ ${Fmt.money(left)} · تحتاج ${Fmt.money(left / months)} شهرياً حتى ${Fmt.date(dl)}"
            }
            else -> "متبقٍّ ${Fmt.money(left)}"
        }
        ib.btnWithdraw.isVisible = row.saved > 0
        ib.btnDeposit.setOnClickListener { move(row, true) }
        ib.btnWithdraw.setOnClickListener { move(row, false) }
        ib.root.setOnClickListener {
            choose(g.name, arrayOf("تعديل", "حذف")) { w ->
                if (w == 0) edit(g)
                else confirm("حذف الهدف", "سيُحذف «${g.name}» مع سجل إيداعاته.", "حذف") {
                    lifecycleScope.launch {
                        dao().deleteDepositsOf(g.id)
                        dao().deleteGoal(g)
                    }
                }
            }
        }
        return ib.root
    }

    private fun move(row: GoalRow, deposit: Boolean) {
        val d = DialogAmountBinding.inflate(layoutInflater)
        var day = today()
        d.txtInfo.isVisible = true
        d.txtInfo.text = "المدّخر حالياً: ${Fmt.money(row.saved)}"
        d.etAmount.addTextChangedListener(ThousandsWatcher(d.etAmount))
        d.tilNote.isVisible = false
        d.btnDate.text = Fmt.date(day)
        d.btnDate.setOnClickListener { pickDate(day) { day = it; d.btnDate.text = Fmt.date(it) } }
        val title = if (deposit) "إيداع في «${row.goal.name}»" else "سحب من «${row.goal.name}»"
        formDialog(title, d.root, if (deposit) "إيداع" else "سحب") { dlg ->
            val a = Fmt.parse(d.etAmount.text?.toString())
            if (a == null || a <= 0) {
                d.tilAmount.error = "أدخل المبلغ"
                return@formDialog
            }
            if (!deposit && a > row.saved) {
                d.tilAmount.error = "أكبر من المدّخر"
                return@formDialog
            }
            lifecycleScope.launch {
                dao().insertDeposit(GoalDeposit(goalId = row.goal.id, amount = if (deposit) a else -a, day = day))
            }
            dlg.dismiss()
        }
    }

    private fun edit(g: Goal?) {
        val d = DialogGoalBinding.inflate(layoutInflater)
        var deadline: Long? = g?.deadline
        d.etName.setText(g?.name ?: "")
        d.etTarget.addTextChangedListener(ThousandsWatcher(d.etTarget))
        if (g != null) d.etTarget.setText(Fmt.num(g.target))
        fun showDl() {
            d.btnDeadline.text = deadline?.let { "الموعد المستهدف: ${Fmt.date(it)}" } ?: "موعد مستهدف (اختياري)"
        }
        showDl()
        d.btnDeadline.setOnClickListener {
            if (deadline == null) {
                pickDate(null, "الموعد المستهدف") { deadline = it; showDl() }
            } else {
                choose("الموعد المستهدف", arrayOf("تغيير التاريخ", "إزالة التاريخ")) { w ->
                    if (w == 0) pickDate(deadline, "الموعد المستهدف") { deadline = it; showDl() }
                    else { deadline = null; showDl() }
                }
            }
        }
        formDialog(if (g == null) "هدف جديد" else "تعديل الهدف", d.root) { dlg ->
            val name = d.etName.text?.toString()?.trim() ?: ""
            val target = Fmt.parse(d.etTarget.text?.toString())
            if (name.isEmpty()) {
                d.tilName.error = "أدخل اسم الهدف"
                return@formDialog
            }
            if (target == null || target <= 0) {
                d.tilTarget.error = "أدخل المبلغ المطلوب"
                return@formDialog
            }
            lifecycleScope.launch {
                if (g == null) {
                    val count = dao().goalRows().size
                    dao().insertGoal(
                        Goal(name = name, target = target, deadline = deadline, color = Palette.colors[count % Palette.colors.size])
                    )
                } else {
                    dao().updateGoal(g.copy(name = name, target = target, deadline = deadline))
                }
            }
            dlg.dismiss()
        }
    }
}
