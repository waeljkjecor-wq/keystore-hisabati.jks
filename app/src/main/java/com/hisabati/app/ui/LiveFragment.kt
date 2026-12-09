package com.hisabati.app.ui

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hisabati.app.util.dao
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** شاشة تعيد تحميل بياناتها تلقائياً عند أي تغيير في قاعدة البيانات */
abstract class LiveFragment : Fragment() {

    abstract suspend fun load()

    fun reload() {
        if (view == null) return
        viewLifecycleOwner.lifecycleScope.launch { load() }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val dao = requireContext().dao()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                dao.changes().collectLatest { load() }
            }
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden) reload()
    }
}
