package com.hisabati.app.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hisabati.app.R
import com.hisabati.app.data.TxRow
import com.hisabati.app.data.Txn
import com.hisabati.app.databinding.FragmentTransactionsBinding
import com.hisabati.app.databinding.ItemRowBinding
import com.hisabati.app.util.Fmt
import com.hisabati.app.util.Period
import com.hisabati.app.util.PeriodCalc
import com.hisabati.app.util.bindTx
import com.hisabati.app.util.dao
import com.hisabati.app.util.today

class TransactionsFragment : LiveFragment() {

    private var _b: FragmentTransactionsBinding? = null
    private val b get() = _b!!

    private var calc: PeriodCalc? = null
    private var period: Period? = null
    private var mode = -1
    private var query = ""
    private val adapter = TxAdapter { r ->
        startActivity(Intent(requireContext(), AddTransactionActivity::class.java).putExtra("id", r.tx.id))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View {
        _b = FragmentTransactionsBinding.inflate(inflater, container, false)
        return b.root
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _b = null
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        b.list.layoutManager = LinearLayoutManager(requireContext())
        b.list.adapter = adapter
        b.fabAdd.setOnClickListener { startActivity(Intent(requireContext(), AddTransactionActivity::class.java)) }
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
        b.chipsFilter.setOnCheckedStateChangeListener { _, _ -> reload() }
        b.etSearch.doAfterTextChanged {
            query = it?.toString()?.trim() ?: ""
            reload()
        }
    }

    override suspend fun load() {
        val ctx = context ?: return
        val c = PeriodCalc.load(ctx)
        calc = c
        if (period == null || c.mode != mode) {
            period = c.current()
            mode = c.mode
        }
        val p = period ?: return
        val rows = ctx.dao().txRows(p.from, p.to)
        if (_b == null) return

        val typeFilter = when (b.chipsFilter.checkedChipId) {
            R.id.chipExpense -> Txn.EXPENSE
            R.id.chipIncome -> Txn.INCOME
            else -> -1
        }
        val q = query
        val qNum = Fmt.parse(q)
        val shown = rows.filter { r ->
            (typeFilter == -1 || r.tx.type == typeFilter) &&
                (q.isEmpty() ||
                    r.tx.note.contains(q, true) ||
                    (r.catName?.contains(q, true) == true) ||
                    (r.srcName?.contains(q, true) == true) ||
                    (qNum != null && r.tx.amount.toString().contains(qNum.toString())))
        }

        b.txtPeriod.text = Fmt.range(p)
        b.btnNext.isEnabled = p.to < today()
        val inc = shown.filter { it.tx.type == Txn.INCOME }.sumOf { it.tx.amount }
        val exp = shown.filter { it.tx.type == Txn.EXPENSE }.sumOf { it.tx.amount }
        b.txtSummary.text = "${shown.size} معاملة · الدخل ${Fmt.num(inc)} · الصرف ${Fmt.num(exp)}"
        adapter.submit(shown)
        b.txtEmpty.isVisible = shown.isEmpty()
    }
}

class TxAdapter(private val onClick: (TxRow) -> Unit) : RecyclerView.Adapter<TxAdapter.VH>() {
    private var items: List<TxRow> = emptyList()

    class VH(val b: ItemRowBinding) : RecyclerView.ViewHolder(b.root)

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<TxRow>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemRowBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = items[position]
        bindTx(holder.b, r)
        holder.b.root.setOnClickListener { onClick(r) }
    }
}
