package com.mealzy.app.ui.planner

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.FoodItem
import com.mealzy.app.ui.common.FoodIcons

class FoodAdapter(
    private val onAdd: (FoodItem) -> Unit
) : RecyclerView.Adapter<FoodAdapter.VH>() {

    private var items: List<FoodItem> = emptyList()

    fun submit(list: List<FoodItem>) {
        if (list == items) return
        items = list
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.tvFoodIcon)
        val name: TextView = view.findViewById(R.id.tvItemFoodName)
        val kcal: TextView = view.findViewById(R.id.tvItemFoodKcal)
        val add: Button = view.findViewById(R.id.btnItemAddFood)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_food, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.icon.text = FoodIcons.emojiFor(item.name)
        holder.name.text = item.name
        holder.kcal.text = "${item.kcal} kcal"
        holder.add.contentDescription = holder.add.context.getString(R.string.add_named, item.name)
        holder.add.setOnClickListener { onAdd(item) }
    }

    override fun getItemCount(): Int = items.size
}
