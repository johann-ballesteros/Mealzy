package com.mealzy.app.ui.weight

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.ui.common.formatShortDate

class WeightAdapter(
    private val onEdit: (WeightEntry) -> Unit,
    private val onDelete: (WeightEntry) -> Unit
) : RecyclerView.Adapter<WeightAdapter.Holder>() {

    private var items: List<WeightEntry> = emptyList()

    fun submit(list: List<WeightEntry>) {
        if (list == items) return
        items = list
        notifyDataSetChanged()
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val date: TextView = view.findViewById(R.id.tvEntryDate)
        val kg: TextView = view.findViewById(R.id.tvEntryKg)
        val delete: View = view.findViewById(R.id.btnEntryDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_weight, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = items[position]
        holder.date.text = formatShortDate(entry.date)
        holder.kg.text = "${formatNumber(entry.kg)} kg"
        holder.itemView.setOnClickListener { onEdit(entry) }
        holder.delete.contentDescription =
            holder.delete.context.getString(R.string.delete_named, "${holder.kg.text}, ${holder.date.text}")
        holder.delete.setOnClickListener { onDelete(entry) }
    }

    override fun getItemCount() = items.size
}
