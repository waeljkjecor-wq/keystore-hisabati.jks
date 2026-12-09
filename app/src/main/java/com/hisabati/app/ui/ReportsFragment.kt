package com.hisabati.app.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import com.hisabati.app.R
import com.hisabati.app.data.Txn
import com.hisabati.app.databinding.FragmentReportsBinding
import com.hisabati.app.databinding.ItemBudgetBinding
import com.hisabati.app.databinding.ItemLegendBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Palette
import com.hisabati.app.util.Period
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.col
import com.hisabati.app.util.dao
import com.hisabati.app.util.toast
import com.hisabati.app.util.today
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.abs

class ReportsFragment : LiveFragment() {

    private var _b: FragmentReportsBinding? = null
    private val b get() = _b!!

    private var calc: PeriodCalc? = null
    private var period: Period? = null
    private var mode = -1

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentReportsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.btnPrev.setOnClickListener {
            val c = calc ?: return@setOnClickListener
            period = period?.let { c.previous(it) }
            reload()
        }
        b.btnNext.setOnClickListener {
            val c = calc ?: return@setOnClickListener
            val p = period ?: return@setOnClickListener
            if (p.to < today()) {
                period = c.next(p)
                reload()
            }
        }
        b.btnExport.setOnClickListener { exportCsv() }
    }

    override suspend fun load() {
        val ctx = context ?: return
        val dao = ctx.dao()
        val c = PeriodCalc.load(ctx)
        calc = c
        if (period == null || c.mode != mode) {
            period = c.current()
            mode = c.mode
        }
        val p = period ?: return

        val income = dao.sum(Txn.INCOME, p.from, p.to)
        val expense = dao.sum(Txn.EXPENSE, p.from, p.to)
        val cats = dao.catSpend(p.from, p.to)
        val spentCats = cats.filter { it.spent > 0 }
        val periods = ArrayList<Period>()
        periods.add(p)
        repeat(5) { periods.add(0, c.previous(periods[0])) }
        val values = periods.map { dao.sum(Txn.EXPENSE, it.from, it.to) }
        val prev = periods[periods.size - 2]
        val prevCats = dao.catSpend(prev.from, prev.to).associateBy { it.id }
        val bySource = dao.incomeBySource(p.from, p.to)
        if (_b == null) return

        b.txtPeriod.text = Fmt.range(p)
        b.btnNext.isEnabled = p.to < today()
        b.txtIncome.text = Fmt.compact(income)
        b.txtExpense.text = Fmt.compact(expense)
        b.txtRate.text = if (income > 0) "${(income - expense) * 100 / income}%" else "—"

        // ---- الرسم الدائري ----
        val top = spentCats.take(5)
        val otherSum = spentCats.drop(5).sumOf { it.spent }
        val slices = ArrayList<Pair<Float, Int>>()
        top.forEach { slices.add(it.spent.toFloat() to it.color) }
        if (otherSum > 0) slices.add(otherSum.toFloat() to Palette.OTHER)
        b.donut.setData(slices, Fmt.compact(expense), "إجمالي الصرف")

        b.containerLegend.removeAllViews()
        fun legend(name: String, color: Int, amount: Long, total: Long) {
            val lb = ItemLegendBinding.inflate(layoutInflater, b.containerLegend, false)
            lb.swatch.backgroundTintList = ColorStateList.valueOf(color)
            lb.txtName.text = name
            lb.txtPct.text = if (total > 0) "${amount * 100 / total}%" else ""
            lb.txtAmount.text = Fmt.compact(amount)
            b.containerLegend.addView(lb.root)
        }
        top.forEach { legend(it.name, it.color, it.spent, expense) }
        if (otherSum > 0) legend("أخرى", Palette.OTHER, otherSum, expense)
        if (spentCats.isEmpty()) {
            val lb = ItemLegendBinding.inflate(layoutInflater, b.containerLegend, false)
            lb.swatch.visibility = View.INVISIBLE
            lb.txtName.text = "لا يوجد صرف في هذه الفترة"
            b.containerLegend.addView(lb.root)
        }

        // ---- المقارنة ----
        val labels = periods.map {
            if (c.mode == PeriodCalc.MONTH) Fmt.monthShort(it.start.monthValue)
            else "${it.start.dayOfMonth}/${it.start.monthValue}"
        }
        b.bars.setData(values, labels, values.map { Fmt.compact(it).replace(" مليون", "م").replace(" ألف", "أ") })

        val lines = ArrayList<String>()
        val prevVal = values[values.size - 2]
        if (prevVal > 0 && expense > 0) {
            val diff = (expense - prevVal) * 100 / prevVal
            lines.add(
                when {
                    diff > 0 -> "الصرف أعلى بـ $diff% من الفترة السابقة."
                    diff < 0 -> "الصرف أقل بـ ${abs(diff)}% من الفترة السابقة، أحسنت."
                    else -> "الصرف مماثل للفترة السابقة."
                }
            )
            val biggest = spentCats.map { it to (it.spent - (prevCats[it.id]?.spent ?: 0L)) }
                .maxByOrNull { it.second }
            if (biggest != null && biggest.second > 0) {
                lines.add("أكبر زيادة في «${biggest.first.name}»: +${Fmt.money(biggest.second)}.")
            }
        }
        val older = values.dropLast(1).filter { it > 0 }
        if (older.isNotEmpty()) {
            lines.add("متوسط الصرف في الفترات السابقة: ${Fmt.money(older.sum() / older.size)}.")
        }
        val over = cats.filter { it.budget > 0 && it.spent > it.budget }
        if (over.isNotEmpty()) {
            lines.add("تجاوزت الميزانية في: " + over.joinToString("، ") { "«${it.name}»" } + ".")
        }
        if (lines.isEmpty()) lines.add("لا توجد بيانات كافية للمقارنة بعد. سجّل معاملاتك لفترتين على الأقل.")
        b.txtInsight.text = lines.joinToString("\n")

        // ---- تفاصيل التصنيفات ----
        b.containerCats.removeAllViews()
        val detail = cats.filter { it.spent > 0 || it.budget > 0 }
        detail.forEach { cs ->
            val ib = ItemBudgetBinding.inflate(layoutInflater, b.containerCats, false)
            ib.txtName.text = cs.name
            if (cs.budget > 0) {
                val pct = (cs.spent * 100 / cs.budget).toInt()
                ib.txtValue.text = "${Fmt.num(cs.spent)} من ${Fmt.num(cs.budget)} ($pct%)"
                ib.progress.setIndicatorColor(
                    when {
                        pct >= 100 -> ctx.col(R.color.expense)
                        pct >= 80 -> ctx.col(R.color.warn)
                        else -> cs.color
                    }
                )
                ib.progress.setProgressCompat(pct.coerceAtMost(100), false)
            } else {
                val share = if (expense > 0) (cs.spent * 100 / expense).toInt() else 0
                ib.txtValue.text = "${Fmt.num(cs.spent)} ($share% من الصرف)"
                ib.progress.setIndicatorColor(cs.color)
                ib.progress.setProgressCompat(share, false)
            }
            b.containerCats.addView(ib.root)
        }
        if (detail.isEmpty()) {
            val lb = ItemLegendBinding.inflate(layoutInflater, b.containerCats, false)
            lb.swatch.visibility = View.INVISIBLE
            lb.txtName.text = "لا يوجد صرف في هذه الفترة"
            b.containerCats.addView(lb.root)
        }

        // ---- الدخل حسب المصدر ----
        b.containerIncome.removeAllViews()
        bySource.forEach { s ->
            val lb = ItemLegendBinding.inflate(layoutInflater, b.containerIncome, false)
            lb.swatch.backgroundTintList = ColorStateList.valueOf(ctx.col(R.color.income))
            lb.txtName.text = s.name ?: "دخل آخر"
            lb.txtPct.text = if (income > 0) "${s.total * 100 / income}%" else ""
            lb.txtAmount.text = Fmt.num(s.total)
            b.containerIncome.addView(lb.root)
        }
        if (bySource.isEmpty()) {
            val lb = ItemLegendBinding.inflate(layoutInflater, b.containerIncome, false)
            lb.swatch.visibility = View.INVISIBLE
            lb.txtName.text = "لا يوجد دخل مسجّل في هذه الفترة"
            b.containerIncome.addView(lb.root)
        }
    }

    /** ملف CSV يفتح في Excel و Google Sheets ويُشارك عبر واتساب أو البريد */
    private fun exportCsv() {
        val p = period ?: return
        val ctx = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = ctx.dao().txRows(p.from, p.to)
            if (rows.isEmpty()) {
                ctx.toast("لا توجد معاملات في هذه الفترة")
                return@launch
            }
            val file = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
                val f = File(dir, "hisabati_${p.start}_${p.end}.csv")
                f.bufferedWriter(Charsets.UTF_8).use { w ->
                    w.write("﻿")
                    w.write("التاريخ,النوع,التصنيف أو المصدر,المبلغ,ملاحظة,فيها صورة وصل\n")
                    rows.forEach { r ->
                        val inc = r.tx.type == Txn.INCOME
                        val cells = listOf(
                            LocalDate.ofEpochDay(r.tx.day).toString(),
                            if (inc) "دخل" else "صرف",
                            (if (inc) r.srcName else r.catName) ?: "",
                            r.tx.amount.toString(),
                            r.tx.note,
                            if (r.tx.receipt != null) "نعم" else ""
                        )
                        w.write(cells.joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" })
                        w.write("\n")
                    }
                }
                f
            }
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "حساباتي - ${Fmt.range(p)}")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivity(Intent.createChooser(send, "مشاركة التقرير"))
        }
    }
}
