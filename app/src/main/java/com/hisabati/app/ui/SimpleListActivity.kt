package com.hisabati.app.ui

import android.os.Bundle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hisabati.app.databinding.ActivityListBinding
import com.hisabati.app.databinding.ItemRowBinding
import com.hisabati.app.util.dao
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** شاشة قائمة بسيطة: شريط علوي + قائمة + زر إضافة، تتحدّث تلقائياً */
abstract class SimpleListActivity : BaseActivity() {

    protected lateinit var b: ActivityListBinding

    abstract fun screenTitle(): String
    abstract fun onAdd()
    abstract suspend fun load()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityListBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.toolbar.title = screenTitle()
        b.toolbar.setNavigationOnClickListener { finish() }
        b.fab.setOnClickListener { onAdd() }
        val dao = dao()
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                dao.changes().collectLatest { load() }
            }
        }
    }

    protected fun newRow(): ItemRowBinding = ItemRowBinding.inflate(layoutInflater, b.container, false)
}
