package com.mealzy.app.ui.planner

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.FoodItem

data class Suggestion(val food: FoodItem, val online: Boolean)

class SuggestionAdapter(
    private val onClick: (Suggestion) -> Unit
) : RecyclerView.Adapter<SuggestionAdapter.VH>() {

    private var items: List<Suggestion> = emptyList()

    fun submit(list: List<Suggestion>) {
        if (list == items) return
        items = list
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvSuggestName)
        val meta: TextView = view.findViewById(R.id.tvSuggestMeta)
        val badge: TextView = view.findViewById(R.id.tvSuggestBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_suggestion, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = items[position]
        val ctx = holder.itemView.context

        holder.name.text = s.food.name
        holder.meta.text = if (s.online) "${s.food.kcal} kcal per 100 g" else "${s.food.kcal} kcal"
        holder.badge.text = if (s.online) "USDA" else "Local"

        val textColor = ContextCompat.getColor(ctx, if (s.online) R.color.mealzy_teal else R.color.mealzy_green)
        val tint = ContextCompat.getColor(ctx, if (s.online) R.color.mealzy_teal_tint else R.color.mealzy_mint)
        holder.badge.setTextColor(textColor)
        holder.badge.backgroundTintList = ColorStateList.valueOf(tint)

        holder.itemView.setOnClickListener { onClick(s) }
    }

    override fun getItemCount(): Int = items.size
}
