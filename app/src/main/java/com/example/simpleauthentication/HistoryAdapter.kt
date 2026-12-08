package com.example.simpleauthentication

import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DayTotal(
    val date: String,      // "yyyy-MM-dd"
    val kcal: Int,
    val mealCount: Int
)

class HistoryAdapter(
    private val onDayClick: (DayTotal) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.VH>() {

    private var items: List<DayTotal> = emptyList()
    private var goal: Int = 2000

    private val numberFormat = NumberFormat.getIntegerInstance(Locale.US)
    private val displayFormat = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.ENGLISH)

    fun submit(list: List<DayTotal>, dailyGoal: Int) {
        items = list
        goal = dailyGoal
        notifyDataSetChanged()
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val date: TextView = view.findViewById(R.id.tvHistoryDate)
        val meals: TextView = view.findViewById(R.id.tvHistoryMeals)
        val kcal: TextView = view.findViewById(R.id.tvHistoryKcal)
        val progress: ProgressBar = view.findViewById(R.id.pbHistoryDay)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_history_day, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val day = items[position]

        holder.date.text = try {
            LocalDate.parse(day.date).format(displayFormat)
        } catch (e: Exception) {
            day.date
        }

        holder.meals.text = if (day.mealCount == 1) "1 meal logged" else "${day.mealCount} meals logged"
        holder.kcal.text = "${numberFormat.format(day.kcal)} / ${numberFormat.format(goal)} kcal"

        val over = day.kcal > goal
        holder.progress.max = goal.coerceAtLeast(1)
        holder.progress.progress = minOf(day.kcal, goal).coerceAtLeast(0)
        holder.progress.progressTintList =
            ColorStateList.valueOf(Color.parseColor(if (over) "#B3261E" else "#4F7942"))
        holder.kcal.setTextColor(Color.parseColor(if (over) "#B3261E" else "#222222"))

        holder.itemView.setOnClickListener { onDayClick(day) }
    }

    override fun getItemCount(): Int = items.size
}