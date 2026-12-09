package com.hisabati.app.util

import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

object Fmt {
    const val CUR = "د.ع"

    private val months = arrayOf(
        "كانون الثاني", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "تشرين الأول", "تشرين الثاني", "كانون الأول"
    )
    private val monthsShort = arrayOf(
        "ك2", "شباط", "آذار", "نيسان", "أيار", "حزيران",
        "تموز", "آب", "أيلول", "ت1", "ت2", "ك1"
    )

    fun num(v: Long): String = String.format(Locale.US, "%,d", v)

    fun money(v: Long): String = "${num(v)} $CUR"

    fun compact(v: Long): String {
        val a = abs(v)
        return when {
            a >= 1_000_000 -> trim(v / 1_000_000.0) + " مليون"
            a >= 10_000 -> trim(v / 1_000.0) + " ألف"
            else -> num(v)
        }
    }

    private fun trim(d: Double): String =
        String.format(Locale.US, "%.2f", d).trimEnd('0').trimEnd('.')

    fun monthName(m: Int): String = months[m - 1]
    fun monthShort(m: Int): String = monthsShort[m - 1]

    fun date(d: LocalDate): String = "${d.dayOfMonth} ${monthName(d.monthValue)} ${d.year}"
    fun date(epochDay: Long): String = date(LocalDate.ofEpochDay(epochDay))

    fun dateShort(d: LocalDate): String = "${d.dayOfMonth} ${monthName(d.monthValue)}"
    fun dateShort(epochDay: Long): String = dateShort(LocalDate.ofEpochDay(epochDay))

    fun range(p: Period): String {
        val thisYear = LocalDate.now().year
        return if (p.start.year == thisYear && p.end.year == thisYear) {
            "${dateShort(p.start)} – ${dateShort(p.end)}"
        } else {
            "${date(p.start)} – ${date(p.end)}"
        }
    }

    fun relDays(dueDay: Long): String {
        val diff = dueDay - LocalDate.now().toEpochDay()
        return when {
            diff < -1 -> "متأخر ${-diff} ${daysWord(-diff)}"
            diff == -1L -> "متأخر يوماً واحداً"
            diff == 0L -> "اليوم"
            diff == 1L -> "غداً"
            diff == 2L -> "بعد يومين"
            else -> "بعد $diff ${daysWord(diff)}"
        }
    }

    private fun daysWord(n: Long): String = if (n in 3L..10L) "أيام" else "يوماً"

    fun people(n: Int): String = when (n) {
        0 -> "لا أحد"
        1 -> "شخص واحد"
        2 -> "شخصان"
        in 3..10 -> "$n أشخاص"
        else -> "$n شخصاً"
    }

    /** يقرأ المبلغ مع دعم الأرقام العربية والفواصل */
    fun parse(s: String?): Long? {
        if (s == null) return null
        val sb = StringBuilder()
        for (ch in s) {
            when (ch) {
                in '0'..'9' -> sb.append(ch)
                in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
                in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
            }
        }
        if (sb.length > 15) return null
        return sb.toString().toLongOrNull()
    }
}

/** يضيف فواصل الآلاف أثناء الكتابة */
class ThousandsWatcher(private val et: EditText) : TextWatcher {
    private var busy = false
    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
    override fun afterTextChanged(s: Editable?) {
        if (busy) return
        val raw = s?.toString() ?: ""
        val v = Fmt.parse(raw)
        val txt = if (v == null) "" else Fmt.num(v)
        if (txt != raw) {
            busy = true
            et.setText(txt)
            et.setSelection(txt.length)
            busy = false
        }
    }
}
