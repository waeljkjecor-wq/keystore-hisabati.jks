package com.hisabati.app.ui

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.color.MaterialColors
import com.hisabati.app.data.Category
import com.hisabati.app.databinding.DialogCategoryBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Palette
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.ThousandsWatcher
import com.hisabati.app.util.confirm
import com.hisabati.app.util.dao
import com.hisabati.app.util.dp
import com.hisabati.app.util.formDialog
import kotlinx.coroutines.launch

class CategoriesActivity : SimpleListActivity() {

    override fun screenTitle() = "التصنيفات والميزانيات"

    override fun onAdd() = edit(null)

    override suspend fun load() {
        val p = PeriodCalc.load(this).current()
        val spend = dao().catSpend(p.from, p.to).associateBy { it.id }
        val cats = dao().categories()
        val total = cats.sumOf { it.budget }
        b.txtHeader.isVisible = true
        b.txtHeader.text = if (total > 0) {
            "مجموع الميزانيات لكل فترة: ${Fmt.money(total)}\nاضغط على أي تصنيف لتعديل اسمه أو ميزانيته أو لونه."
        } else {
            "اضغط على أي تصنيف لتحديد ميزانية له (سقف صرف لكل فترة). ستظهر الميزانيات في الشاشة الرئيسية مع تنبيه عند الاقتراب منها."
        }
        b.container.removeAllViews()
        cats.forEach { c ->
            val r = newRow()
            r.dot.backgroundTintList = ColorStateList.valueOf(c.color)
            r.txtTitle.text = c.name
            val sp = spend[c.id]?.spent ?: 0L
            r.txtSubtitle.text = if (c.budget > 0) {
                "الميزانية ${Fmt.num(c.budget)} · صُرف هذه الفترة ${Fmt.num(sp)}"
            } else {
                "بدون ميزانية · صُرف هذه الفترة ${Fmt.num(sp)}"
            }
            r.txtAmount.text = ""
            r.root.setOnClickListener { edit(c) }
            b.container.addView(r.root)
        }
        b.cardList.isVisible = cats.isNotEmpty()
        b.txtEmpty.isVisible = cats.isEmpty()
        b.txtEmpty.text = "لا توجد تصنيفات. اضغط «إضافة»."
    }

    private fun edit(c: Category?) {
        val d = DialogCategoryBinding.inflate(layoutInflater)
        var color = c?.color ?: Palette.colors[0]
        d.etName.setText(c?.name ?: "")
        d.etBudget.addTextChangedListener(ThousandsWatcher(d.etBudget))
        if (c != null && c.budget > 0) d.etBudget.setText(Fmt.num(c.budget))

        val ring = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        fun paint() {
            for (i in 0 until d.colorRow.childCount) {
                val v = d.colorRow.getChildAt(i)
                val col = v.tag as Int
                (v.background as GradientDrawable).setStroke(if (col == color) dp(3) else 0, ring)
            }
        }
        Palette.colors.forEach { col ->
            val v = View(this)
            v.tag = col
            v.contentDescription = "لون"
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(col)
            }
            v.layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(10) }
            v.setOnClickListener {
                color = col
                paint()
            }
            d.colorRow.addView(v)
        }
        paint()

        val onDelete: (() -> Unit)? = c?.let { cat ->
            {
                confirm(
                    "حذف التصنيف",
                    "سيختفي «${cat.name}» من القوائم، وتبقى معاملاته السابقة محفوظة في التقارير.",
                    "حذف"
                ) { lifecycleScope.launch { dao().updateCategory(cat.copy(archived = true)) } }
            }
        }
        formDialog(
            if (c == null) "تصنيف جديد" else "تعديل التصنيف", d.root,
            neutral = if (c != null) "حذف" else null, onNeutral = onDelete
        ) { dlg ->
            val name = d.etName.text?.toString()?.trim() ?: ""
            if (name.isEmpty()) {
                d.tilName.error = "أدخل الاسم"
                return@formDialog
            }
            val budget = Fmt.parse(d.etBudget.text?.toString()) ?: 0L
            lifecycleScope.launch {
                if (c == null) {
                    dao().insertCategory(Category(name = name, color = color, budget = budget, sortOrder = 999))
                } else {
                    dao().updateCategory(c.copy(name = name, color = color, budget = budget))
                }
            }
            dlg.dismiss()
        }
    }
}
