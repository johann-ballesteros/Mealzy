package com.mealzy.app.ui.common

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

/** One fixed view that scrolls with a list. Combine it with the list's adapter in a ConcatAdapter. */
class HeaderAdapter(private val header: View) : RecyclerView.Adapter<HeaderAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(header).apply { setIsRecyclable(false) }

    override fun onBindViewHolder(holder: Holder, position: Int) = Unit
    override fun getItemCount() = 1
}
