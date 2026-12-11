package com.example.simpleauthentication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class MealAdapter(
    private val onDelete: (Meal) -> Unit
) : RecyclerView.Adapter<MealAdapter.VH>() {

    private var items: List<Meal> = emptyList()

    fun submit(list: List<Meal>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.tvMealIcon)
        val name: TextView = view.findViewById(R.id.tvMealName)
        val kcal: TextView = view.findViewById(R.id.tvMealKcal)
        val type: TextView = view.findViewById(R.id.tvMealType)
        val delete: ImageButton = view.findViewById(R.id.btnDeleteMeal)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_meal, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val meal = items[position]
        holder.icon.text = FoodIcons.emojiFor(meal.name)
        holder.name.text = meal.name
        holder.kcal.text = "${meal.kcal} kcal"
        holder.type.text = "• ${meal.mealType}"
        holder.delete.setOnClickListener { onDelete(meal) }
    }

    override fun getItemCount(): Int = items.size
}