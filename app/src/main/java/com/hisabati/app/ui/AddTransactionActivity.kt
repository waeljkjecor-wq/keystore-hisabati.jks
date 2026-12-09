package com.hisabati.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.chip.Chip
import com.hisabati.app.R
import com.hisabati.app.data.Category
import com.hisabati.app.data.IncomeSource
import com.hisabati.app.data.Txn
import com.hisabati.app.databinding.ActivityAddTransactionBinding
import com.hisabati.app.databinding.DialogNameBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Palette
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.Receipts
import com.hisabati.app.util.ThousandsWatcher
import com.hisabati.app.util.col
import com.hisabati.app.util.confirm
import com.hisabati.app.util.dao
import com.hisabati.app.util.formDialog
import com.hisabati.app.util.pickDate
import com.hisabati.app.util.showReceipt
import com.hisabati.app.util.toast
import com.hisabati.app.util.today
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

class AddTransactionActivity : BaseActivity() {

    private lateinit var b: ActivityAddTransactionBinding
    private var editing: Txn? = null
    private var type = Txn.EXPENSE
    private var day = today()
    private var selectedId: Long? = null
    private var receipt: String? = null
    private var cameraFile: File? = null
    private var saved = false

    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        cameraFile = null
        if (f != null) {
            if (ok && f.exists() && f.length() > 0) {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) { Receipts.shrink(f) }
                    setReceipt(Receipts.rel(f))
                }
            } else {
                f.delete()
            }
        }
    }

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            lifecycleScope.launch {
                val f = withContext(Dispatchers.IO) {
                    Receipts.copyFrom(this@AddTransactionActivity, uri)?.also { Receipts.shrink(it) }
                }
                if (f != null) setReceipt(Receipts.rel(f)) else toast("تعذّر تحميل الصورة")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityAddTransactionBinding.inflate(layoutInflater)
        setContentView(b.root)
        savedInstanceState?.getString("cam")?.let { cameraFile = File(it) }

        b.toolbar.setNavigationOnClickListener { finish() }
        b.etAmount.addTextChangedListener(ThousandsWatcher(b.etAmount))
        b.toggleType.addOnButtonCheckedListener { _, id, checked ->
            if (checked) {
                val t = if (id == R.id.btnIncome) Txn.INCOME else Txn.EXPENSE
                if (t != type) {
                    type = t
                    selectedId = null
                    loadChips()
                }
                updateTypeUi()
            }
        }
        b.chips.setOnCheckedStateChangeListener { g, ids ->
            selectedId = ids.firstOrNull()?.let { g.findViewById<Chip>(it)?.tag as? Long }
        }
        b.btnDate.setOnClickListener { pickDate(day) { day = it; updateDate() } }
        b.btnCamera.setOnClickListener {
            val f = Receipts.newFile(this)
            cameraFile = f
            try {
                takePicture.launch(Receipts.uri(this, f))
            } catch (e: Exception) {
                cameraFile = null
                toast("لا يوجد تطبيق كاميرا")
            }
        }
        b.btnGallery.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        b.btnRemoveReceipt.setOnClickListener { setReceipt(null) }
        b.imgReceipt.setOnClickListener { receipt?.let { showReceipt(it) } }
        b.btnManage.setOnClickListener {
            startActivity(
                Intent(
                    this,
                    if (type == Txn.EXPENSE) CategoriesActivity::class.java else IncomeSourcesActivity::class.java
                )
            )
        }
        b.btnSave.setOnClickListener { save() }

        val id = intent.getLongExtra("id", 0)
        lifecycleScope.launch {
            if (id > 0) {
                val t = dao().txn(id)
                if (t != null) {
                    editing = t
                    type = t.type
                    day = t.day
                    selectedId = t.categoryId ?: t.sourceId
                    receipt = t.receipt
                    b.etAmount.setText(Fmt.num(t.amount))
                    b.etNote.setText(t.note)
                    b.toolbar.title = "تعديل معاملة"
                    b.toolbar.inflateMenu(R.menu.menu_edit)
                    b.toolbar.setOnMenuItemClickListener {
                        if (it.itemId == R.id.action_delete) delete()
                        true
                    }
                }
            } else {
                type = intent.getIntExtra("type", Txn.EXPENSE)
                val src = intent.getLongExtra("source", 0)
                if (src > 0) selectedId = src
                val amt = intent.getLongExtra("amount", 0)
                if (amt > 0) b.etAmount.setText(Fmt.num(amt))
            }
            b.toggleType.check(if (type == Txn.INCOME) R.id.btnIncome else R.id.btnExpense)
            updateTypeUi()
            updateDate()
            showReceiptPreview()
            loadChips()
            if (editing == null && b.etAmount.text.isNullOrEmpty()) b.etAmount.requestFocus()
        }
    }

    override fun onRestart() {
        super.onRestart()
        loadChips()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        cameraFile?.let { outState.putString("cam", it.path) }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing && !saved) {
            val r = receipt
            if (r != null && r != editing?.receipt) Receipts.delete(this, r)
        }
    }

    private fun updateTypeUi() {
        val inc = type == Txn.INCOME
        b.txtCatLabel.text = if (inc) "مصدر الدخل" else "التصنيف"
        b.etAmount.setTextColor(col(if (inc) R.color.income else R.color.expense))
        if (editing == null) b.toolbar.title = if (inc) "دخل جديد" else "صرف جديد"
    }

    private fun updateDate() {
        val d = LocalDate.ofEpochDay(day)
        val t = today()
        val prefix = when (day) {
            t -> "اليوم، "
            t - 1 -> "أمس، "
            else -> ""
        }
        b.btnDate.text = prefix + Fmt.date(d)
    }

    private fun setReceipt(rel: String?) {
        val old = receipt
        if (old != null && old != rel && old != editing?.receipt) Receipts.delete(this, old)
        receipt = rel
        showReceiptPreview()
    }

    private fun showReceiptPreview() {
        val rel = receipt
        if (rel == null) {
            b.receiptBox.isVisible = false
            b.imgReceipt.setImageDrawable(null)
            return
        }
        b.receiptBox.isVisible = true
        lifecycleScope.launch {
            val bmp = withContext(Dispatchers.IO) { Receipts.load(Receipts.file(this@AddTransactionActivity, rel), 900) }
            if (receipt == rel) b.imgReceipt.setImageBitmap(bmp)
        }
    }

    private fun loadChips() {
        lifecycleScope.launch {
            val items: List<Pair<Long, String>> = if (type == Txn.EXPENSE) {
                dao().categories().map { it.id to it.name }
            } else {
                dao().sources().map { it.id to it.name }
            }
            val keep = selectedId
            b.chips.removeAllViews()
            selectedId = keep
            items.forEach { (id, name) ->
                val chip = layoutInflater.inflate(R.layout.item_chip, b.chips, false) as Chip
                chip.id = View.generateViewId()
                chip.text = name
                chip.tag = id
                b.chips.addView(chip)
                if (id == keep) chip.isChecked = true
            }
            val add = layoutInflater.inflate(R.layout.item_chip, b.chips, false) as Chip
            add.id = View.generateViewId()
            add.text = "+ جديد"
            add.isCheckable = false
            add.setOnClickListener { quickAdd() }
            b.chips.addView(add)
        }
    }

    private fun quickAdd() {
        val d = DialogNameBinding.inflate(layoutInflater)
        val isExpense = type == Txn.EXPENSE
        formDialog(if (isExpense) "تصنيف جديد" else "مصدر دخل جديد", d.root, "إضافة") { dlg ->
            val name = d.etName.text?.toString()?.trim() ?: ""
            if (name.isEmpty()) {
                d.tilName.error = "أدخل الاسم"
                return@formDialog
            }
            lifecycleScope.launch {
                val newId = if (isExpense) {
                    val color = Palette.colors[(System.currentTimeMillis() % Palette.colors.size).toInt()]
                    dao().insertCategory(Category(name = name, color = color, sortOrder = 999))
                } else {
                    dao().insertSource(IncomeSource(name = name, recurring = false))
                }
                selectedId = newId
                loadChips()
            }
            dlg.dismiss()
        }
    }

    private fun save() {
        val amount = Fmt.parse(b.etAmount.text?.toString())
        if (amount == null || amount <= 0) {
            toast("أدخل المبلغ")
            return
        }
        if (type == Txn.EXPENSE && selectedId == null) {
            toast("اختر التصنيف")
            return
        }
        val note = b.etNote.text?.toString()?.trim() ?: ""
        val t = Txn(
            id = editing?.id ?: 0,
            type = type,
            amount = amount,
            day = day,
            categoryId = if (type == Txn.EXPENSE) selectedId else null,
            sourceId = if (type == Txn.INCOME) selectedId else null,
            note = note,
            receipt = receipt
        )
        b.btnSave.isEnabled = false
        lifecycleScope.launch {
            val dao = dao()
            val old = editing
            if (old == null) {
                dao.insertTxn(t)
            } else {
                dao.updateTxn(t)
                if (old.receipt != null && old.receipt != receipt) Receipts.delete(this@AddTransactionActivity, old.receipt)
            }
            saved = true
            if (t.type == Txn.EXPENSE) budgetWarning(t)
            finish()
        }
    }

    private suspend fun budgetWarning(t: Txn) {
        val catId = t.categoryId ?: return
        val cat = dao().category(catId) ?: return
        if (cat.budget <= 0) return
        val p = PeriodCalc.load(this).containing(LocalDate.ofEpochDay(t.day))
        val spent = dao().catSpent(cat.id, p.from, p.to)
        val pct = spent * 100 / cat.budget
        val app = applicationContext
        when {
            pct >= 100 -> app.toast("تنبيه: تجاوزت ميزانية «${cat.name}» (${Fmt.num(spent)} من ${Fmt.num(cat.budget)})")
            pct >= 80 -> app.toast("وصلت إلى $pct% من ميزانية «${cat.name}»")
        }
    }

    private fun delete() {
        val t = editing ?: return
        confirm("حذف المعاملة", "حذف هذه المعاملة نهائياً؟", "حذف") {
            lifecycleScope.launch {
                dao().deleteTxn(t)
                Receipts.delete(this@AddTransactionActivity, t.receipt)
                val r = receipt
                if (r != null && r != t.receipt) Receipts.delete(this@AddTransactionActivity, r)
                saved = true
                finish()
            }
        }
    }
}
