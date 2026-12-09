package com.hisabati.app.util

import android.content.Context
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.min

data class Period(val start: LocalDate, val end: LocalDate) {
    val from: Long get() = start.toEpochDay()
    val to: Long get() = end.toEpochDay()
    val days: Int get() = (to - from + 1).toInt()
}

/**
 * يحسب الفترات المالية:
 * - شهري: من 1 إلى آخر الشهر.
 * - من راتب إلى راتب: تبدأ الفترة يوم تسجيل الراتب فعلياً. إذا لم يُسجَّل راتب في شهرٍ ما
 *   يُستعمل يوم الراتب المعتاد من إعداد مصدر الدخل.
 * - مخصّص: فترة يختارها المستخدم، والفترات السابقة بنفس الطول.
 */
class PeriodCalc(
    val mode: Int,
    private val salaryDays: List<Long>,
    private val salaryDom: Int?,
    private val custom: Pair<Long, Long>?
) {
    companion object {
        const val MONTH = 0
        const val SALARY = 1
        const val CUSTOM = 2

        suspend fun load(c: Context): PeriodCalc {
            val mode = Prefs.periodMode(c)
            val dao = c.dao()
            val days = if (mode == SALARY) dao.salaryDays() else emptyList()
            val dom = if (mode == SALARY) dao.salarySource()?.dayOfMonth else null
            return PeriodCalc(mode, days, dom, Prefs.customRange(c))
        }

        fun modeName(mode: Int): String = when (mode) {
            MONTH -> "شهري"
            SALARY -> "من راتب إلى راتب"
            else -> "فترة مخصّصة"
        }
    }

    fun current(): Period = containing(LocalDate.now())

    fun containing(d: LocalDate): Period = when (mode) {
        SALARY -> salary(d) ?: month(d)
        CUSTOM -> customPeriod(d) ?: month(d)
        else -> month(d)
    }

    fun previous(p: Period): Period = containing(p.start.minusDays(1))

    fun next(p: Period): Period = containing(p.end.plusDays(1))

    private fun month(d: LocalDate) = Period(d.withDayOfMonth(1), d.withDayOfMonth(d.lengthOfMonth()))

    private fun domDate(ym: YearMonth, dom: Int): LocalDate =
        ym.atDay(min(dom.coerceIn(1, 31), ym.lengthOfMonth()))

    private fun salary(d: LocalDate): Period? {
        val dd = d.toEpochDay()
        val bounds = sortedSetOf<Long>()
        bounds.addAll(salaryDays)
        if (salaryDom != null) {
            val ym = YearMonth.from(d)
            for (k in -3..3) {
                val b = domDate(ym.plusMonths(k.toLong()), salaryDom).toEpochDay()
                if (salaryDays.none { abs(it - b) <= 15 }) bounds.add(b)
            }
        }
        if (bounds.isEmpty()) return null
        val startB = bounds.lastOrNull { it <= dd }
        val nextB = bounds.firstOrNull { it > dd }
        if (startB == null) {
            val m = month(d)
            val end = if (nextB != null) min(m.to, nextB - 1) else m.to
            return Period(m.start, LocalDate.ofEpochDay(end))
        }
        val start = LocalDate.ofEpochDay(startB)
        val endDay = if (nextB != null) {
            nextB - 1
        } else {
            // الراتب القادم لم يُسجَّل بعد: تبقى الفترة مفتوحة
            maxOf(start.plusMonths(1).minusDays(1).toEpochDay(), LocalDate.now().toEpochDay(), dd)
        }
        return Period(start, LocalDate.ofEpochDay(endDay))
    }

    private fun customPeriod(d: LocalDate): Period? {
        val (s, e) = custom ?: return null
        val len = e - s + 1
        if (len <= 0) return null
        val k = Math.floorDiv(d.toEpochDay() - s, len)
        val st = s + k * len
        return Period(LocalDate.ofEpochDay(st), LocalDate.ofEpochDay(st + len - 1))
    }
}
