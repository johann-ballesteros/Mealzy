package com.example.simpleauthentication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.NumberFormat
import java.util.Locale

/** Meals of the selected day on the home page, with edit and delete buttons. */
class MealManageAdapter(
    private val onEdit: (Meal) -> Unit,
    private val onDelete: (Meal) -> Unit
) : RecyclerView.Adapter<MealManageAdapter.VH>() {

    private var items: List<Meal> = emptyList()
    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)

    fun submit(list: List<Meal>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val name: TextView = view.findViewById(R.id.tvManageName)
        val meta: TextView = view.findViewById(R.id.tvManageMeta)
        val edit: ImageButton = view.findViewById(R.id.btnManageEdit)
        val delete: ImageButton = view.findViewById(R.id.btnManageDelete)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_meal_manage, parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val meal = items[position]
        holder.name.text = meal.name
        holder.meta.text = "${meal.mealType} · ${numberFormat.format(meal.kcal)} kcal"
        holder.edit.setOnClickListener { onEdit(meal) }
        holder.delete.setOnClickListener { onDelete(meal) }
    }

    override fun getItemCount(): Int = items.size
}