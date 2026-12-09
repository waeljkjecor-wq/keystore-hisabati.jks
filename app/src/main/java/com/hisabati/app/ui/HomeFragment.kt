package com.hisabati.app.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.R
import com.hisabati.app.data.AppDao
import com.hisabati.app.data.Debt
import com.hisabati.app.data.IncomeSource
import com.hisabati.app.data.Txn
import com.hisabati.app.databinding.FragmentHomeBinding
import com.hisabati.app.databinding.ItemBudgetBinding
import com.hisabati.app.databinding.ItemRowBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Period
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.bindTx
import com.hisabati.app.util.col
import com.hisabati.app.util.dao
import com.hisabati.app.util.toast
import com.hisabati.app.util.today
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.min

class HomeFragment : LiveFragment() {

    private var _b: FragmentHomeBinding? = null
    private val b get() = _b!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentHomeBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.fabAdd.setOnClickListener { startActivity(Intent(requireContext(), AddTransactionActivity::class.java)) }
        b.btnPeriod.setOnClickListener { (activity as? MainActivity)?.choosePeriodMode() }
        b.btnBudgets.setOnClickListener { startActivity(Intent(requireContext(), CategoriesActivity::class.java)) }
        b.btnReminders.setOnClickListener { startActivity(Intent(requireContext(), RemindersActivity::class.java)) }
        b.btnAllTx.setOnClickListener { (activity as? MainActivity)?.select(R.id.nav_tx) }
    }

    private class Upcoming(
        val day: Long, val title: String, val sub: String, val amount: Long,
        val color: Int, val onClick: () -> Unit
    )

    override suspend fun load() {
        val ctx = context ?: return
        val dao = ctx.dao()
        val calc = PeriodCalc.load(ctx)
        val p = calc.current()
        val t = today()

        val income = dao.sum(Txn.INCOME, p.from, p.to)
        val expense = dao.sum(Txn.EXPENSE, p.from, p.to)
        val saved = dao.savedIn(p.from, p.to)
        val remaining = income - expense - saved
        val pending = dao.sources().filter { it.recurring && it.amount > 0 && isPending(dao, it, p) }
        val budgets = dao.catSpend(p.from, p.to).filter { it.budget > 0 }
        val reminders = dao.activeReminders().filter { it.dueDay <= t + 7 }
        val debts = dao.debtRows().filter { !it.closed() && (it.debt.dueDay ?: Long.MAX_VALUE) <= t + 7 }
        val recent = dao.recent(5)
        if (_b == null) return

        // ---- البطاقة الرئيسية ----
        b.btnPeriod.text = PeriodCalc.modeName(calc.mode)
        b.txtRange.text = Fmt.range(p)
        val dayIdx = (t - p.from + 1).coerceIn(1L, p.days.toLong())
        b.txtDayOf.text = "اليوم $dayIdx من ${p.days}"
        b.txtRemaining.text = if (remaining >= 0) Fmt.money(remaining) else "عجز ${Fmt.money(-remaining)}"
        val daysLeft = (p.to - t + 1).coerceAtLeast(1L)
        b.txtDaily.text = when {
            income == 0L && expense == 0L -> "سجّل دخلك لهذه الفترة لتبدأ الحسابات"
            remaining > 0 -> "يمكنك صرف ${Fmt.money(remaining / daysLeft)} يومياً حتى نهاية الفترة"
            remaining == 0L -> "صرفت كامل دخل هذه الفترة"
            else -> "الصرف تجاوز دخل هذه الفترة"
        }
        val used = if (income > 0) ((expense + saved) * 100 / income).coerceIn(0L, 100L).toInt() else 0
        b.progressPeriod.setProgressCompat(used, false)
        b.txtIncome.text = Fmt.num(income)
        b.txtExpense.text = Fmt.num(expense)
        b.txtSaved.text = Fmt.num(saved)

        // ---- الدخل الدوري المنتظر ----
        b.cardPending.isVisible = pending.isNotEmpty()
        b.containerPending.removeAllViews()
        pending.forEach { src ->
            val rb = ItemRowBinding.inflate(layoutInflater, b.containerPending, false)
            rb.dot.backgroundTintList = ColorStateList.valueOf(ctx.col(R.color.income))
            rb.txtTitle.text = src.name
            rb.txtSubtitle.text = "يُستلم عادةً يوم ${src.dayOfMonth} من الشهر"
            rb.txtAmount.text = Fmt.num(src.amount)
            rb.txtAmount.setTextColor(ctx.col(R.color.income))
            rb.btnAction.isVisible = true
            rb.btnAction.text = "استلمته"
            rb.btnAction.setOnClickListener {
                viewLifecycleOwner.lifecycleScope.launch {
                    dao.insertTxn(Txn(type = Txn.INCOME, amount = src.amount, day = today(), sourceId = src.id))
                    ctx.toast("سُجّل «${src.name}» بتاريخ اليوم")
                }
            }
            rb.root.setOnClickListener {
                startActivity(
                    Intent(ctx, AddTransactionActivity::class.java)
                        .putExtra("type", Txn.INCOME)
                        .putExtra("source", src.id)
                        .putExtra("amount", src.amount)
                )
            }
            b.containerPending.addView(rb.root)
        }

        // ---- الميزانيات ----
        b.containerBudgets.removeAllViews()
        b.txtNoBudgets.isVisible = budgets.isEmpty()
        budgets.forEach { cs ->
            val ib = ItemBudgetBinding.inflate(layoutInflater, b.containerBudgets, false)
            val pct = (cs.spent * 100 / cs.budget).toInt()
            ib.txtName.text = cs.name
            ib.txtValue.text = "${Fmt.num(cs.spent)} / ${Fmt.num(cs.budget)}" + if (pct >= 100) " · تجاوز" else ""
            val color = when {
                pct >= 100 -> ctx.col(R.color.expense)
                pct >= 80 -> ctx.col(R.color.warn)
                else -> cs.color
            }
            if (pct >= 100) ib.txtValue.setTextColor(ctx.col(R.color.expense))
            ib.progress.setIndicatorColor(color)
            ib.progress.setProgressCompat(pct.coerceAtMost(100), false)
            ib.root.setOnClickListener { startActivity(Intent(ctx, CategoriesActivity::class.java)) }
            b.containerBudgets.addView(ib.root)
        }

        // ---- المواعيد القادمة ----
        val up = ArrayList<Upcoming>()
        reminders.forEach { r ->
            up.add(Upcoming(r.dueDay, r.title, Fmt.relDays(r.dueDay), r.amount, ctx.col(R.color.warn)) {
                startActivity(Intent(ctx, RemindersActivity::class.java))
            })
        }
        debts.forEach { d ->
            val due = d.debt.dueDay ?: return@forEach
            val mine = d.debt.direction == Debt.I_OWE
            up.add(
                Upcoming(
                    due,
                    if (mine) "دين عليّ لـ ${d.debt.person}" else "دين لي عند ${d.debt.person}",
                    Fmt.relDays(due), d.remaining(),
                    ctx.col(if (mine) R.color.expense else R.color.income)
                ) { (activity as? MainActivity)?.select(R.id.nav_debts) }
            )
        }
        up.sortBy { it.day }
        b.containerUpcoming.removeAllViews()
        b.txtNoUpcoming.isVisible = up.isEmpty()
        up.take(6).forEach { u ->
            val rb = ItemRowBinding.inflate(layoutInflater, b.containerUpcoming, false)
            rb.dot.backgroundTintList = ColorStateList.valueOf(u.color)
            rb.txtTitle.text = u.title
            rb.txtSubtitle.text = "${Fmt.dateShort(u.day)} · ${u.sub}"
            if (u.day < t) rb.txtSubtitle.setTextColor(ctx.col(R.color.expense))
            rb.txtAmount.text = Fmt.num(u.amount)
            rb.root.setOnClickListener { u.onClick() }
            b.containerUpcoming.addView(rb.root)
        }

        // ---- آخر المعاملات ----
        b.containerRecent.removeAllViews()
        b.txtNoRecent.isVisible = recent.isEmpty()
        recent.forEach { r ->
            val rb = ItemRowBinding.inflate(layoutInflater, b.containerRecent, false)
            bindTx(rb, r)
            rb.root.setOnClickListener {
                startActivity(Intent(ctx, AddTransactionActivity::class.java).putExtra("id", r.tx.id))
            }
            b.containerRecent.addView(rb.root)
        }
    }

    /** هل موعد هذا الدخل الدوري جاء في الفترة الحالية ولم يُسجَّل بعد */
    private suspend fun isPending(dao: AppDao, s: IncomeSource, p: Period): Boolean {
        if (dao.countFromSource(s.id, p.from, p.to) > 0) return false
        val now = LocalDate.now()
        var ym = YearMonth.from(p.start)
        while (!ym.atDay(1).isAfter(p.end)) {
            val d = ym.atDay(min(s.dayOfMonth.coerceIn(1, 31), ym.lengthOfMonth()))
            if (!d.isBefore(p.start) && !d.isAfter(p.end) && !d.isAfter(now)) return true
            ym = ym.plusMonths(1)
        }
        return false
    }
}
