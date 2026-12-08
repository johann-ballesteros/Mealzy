package com.example.simpleauthentication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MealAdapter(
    private val onDelete: (Meal) -> Unit
) : RecyclerView.Adapter<MealAdapter.VH>() {

    private var items: List<Meal> = emptyList()
    private val displayFormat = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)

    fun submit(list: List<Meal>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvMealName)
        val type: TextView = view.findViewById(R.id.tvMealType)
        val kcal: TextView = view.findViewById(R.id.tvMealKcal)
        val date: TextView = view.findViewById(R.id.tvMealDate)
        val delete: ImageButton = view.findViewById(R.id.btnDeleteMeal)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_meal, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val meal = items[position]
        holder.name.text = meal.name
        holder.type.text = meal.mealType
        holder.kcal.text = "${meal.kcal} kcal"
        holder.date.text = try {
            LocalDate.parse(meal.date).format(displayFormat)
        } catch (e: Exception) {
            meal.date
        }
        holder.delete.setOnClickListener { onDelete(meal) }
    }

    override fun getItemCount(): Int = items.size
}