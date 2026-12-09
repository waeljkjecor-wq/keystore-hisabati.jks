package com.hisabati.app.util

import android.content.Context
import android.content.DialogInterface
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.View
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hisabati.app.R
import com.hisabati.app.data.AppDao
import com.hisabati.app.data.AppDatabase
import com.hisabati.app.data.TxRow
import com.hisabati.app.data.Txn
import com.hisabati.app.databinding.ItemRowBinding
import java.time.LocalDate

const val DAY_MS = 86_400_000L

fun Context.dao(): AppDao = AppDatabase.get(this).dao()

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun Context.col(id: Int): Int = ContextCompat.getColor(this, id)

fun today(): Long = LocalDate.now().toEpochDay()

object Palette {
    val colors = intArrayOf(
        0xFF0F6E5C.toInt(), 0xFF1E4E8C.toInt(), 0xFFD97706.toInt(), 0xFFB42318.toInt(),
        0xFF7C3AED.toInt(), 0xFF0E7490.toInt(), 0xFFBE185D.toInt(), 0xFF4D7C0F.toInt(),
        0xFF92400E.toInt(), 0xFF64748B.toInt()
    )
    val OTHER = 0xFF9FB2AC.toInt()
}

fun AlertDialog.rtl(): AlertDialog {
    window?.decorView?.layoutDirection = View.LAYOUT_DIRECTION_RTL
    return this
}

/** حوار نموذج: زر الحفظ لا يغلق الحوار إلا إذا استدعيت dismiss بنفسك بعد التحقق */
fun Context.formDialog(
    title: String,
    view: View,
    positive: String = "حفظ",
    neutral: String? = null,
    onNeutral: (() -> Unit)? = null,
    onPositive: (AlertDialog) -> Unit
): AlertDialog {
    val builder = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setView(view)
        .setPositiveButton(positive, null)
        .setNegativeButton("إلغاء", null)
    if (neutral != null) builder.setNeutralButton(neutral) { _, _ -> onNeutral?.invoke() }
    val d = builder.create()
    d.show()
    d.rtl()
    d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { onPositive(d) }
    return d
}

fun Context.confirm(title: String, msg: String, yes: String = "نعم", onYes: () -> Unit) {
    val d = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setMessage(msg)
        .setPositiveButton(yes) { _, _ -> onYes() }
        .setNegativeButton("إلغاء", null)
        .create()
    d.show()
    d.rtl()
}

fun Context.info(title: String, msg: String) {
    val d = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setMessage(msg)
        .setPositiveButton("حسناً", null)
        .create()
    d.show()
    d.rtl()
}

fun Context.choose(title: String, items: Array<String>, onPick: (Int) -> Unit) {
    val d = MaterialAlertDialogBuilder(this)
        .setTitle(title)
        .setItems(items) { _, w -> onPick(w) }
        .create()
    d.show()
    d.rtl()
}

fun FragmentActivity.pickDate(initial: Long?, title: String = "اختر التاريخ", onPick: (Long) -> Unit) {
    val picker = MaterialDatePicker.Builder.datePicker()
        .setTitleText(title)
        .setSelection((initial ?: today()) * DAY_MS)
        .build()
    picker.addOnPositiveButtonClickListener { sel -> onPick(sel / DAY_MS) }
    picker.show(supportFragmentManager, "date")
}

fun FragmentActivity.showReceipt(rel: String) {
    val bmp = Receipts.load(Receipts.file(this, rel), 1600)
    if (bmp == null) {
        toast("تعذّر فتح الصورة")
        return
    }
    val iv = ImageView(this)
    iv.adjustViewBounds = true
    iv.setImageBitmap(bmp)
    val pad = dp(8)
    iv.setPadding(pad, pad, pad, pad)
    val d = MaterialAlertDialogBuilder(this)
        .setView(iv)
        .setPositiveButton("إغلاق", null)
        .create()
    d.show()
    d.rtl()
}

fun bindTx(rb: ItemRowBinding, r: TxRow) {
    val c = rb.root.context
    val inc = r.tx.type == Txn.INCOME
    rb.txtTitle.text = if (inc) (r.srcName ?: "دخل") else (r.catName ?: "بدون تصنيف")
    val sub = StringBuilder(Fmt.date(r.tx.day))
    if (r.tx.note.isNotBlank()) sub.append(" · ").append(r.tx.note)
    rb.txtSubtitle.text = sub.toString()
    rb.txtAmount.text = (if (inc) "+" else "−") + Fmt.num(r.tx.amount)
    rb.txtAmount.setTextColor(c.col(if (inc) R.color.income else R.color.expense))
    val dotColor = if (inc) c.col(R.color.income) else (r.catColor ?: Color.GRAY)
    rb.dot.backgroundTintList = ColorStateList.valueOf(dotColor)
    rb.icReceipt.visibility = if (r.tx.receipt != null) View.VISIBLE else View.GONE
    rb.btnAction.visibility = View.GONE
}
