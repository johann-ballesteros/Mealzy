package com.mealzy.app.ui.history

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.UserProfile
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.formatShortDate
import com.mealzy.app.ui.common.parseDateOrNull

class HistoryAdapter(
    private val onDayClick: (DayTotal) -> Unit
) : RecyclerView.Adapter<HistoryAdapter.VH>() {

    private var items: List<DayTotal> = emptyList()
    private var goal: Int = UserProfile.DEFAULT_CALORIE_GOAL

    fun submit(list: List<DayTotal>, dailyGoal: Int) {
        if (list == items && dailyGoal == goal) return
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

        holder.date.text = parseDateOrNull(day.date)?.let(::formatShortDate) ?: day.date

        holder.meals.text = if (day.mealCount == 1) "1 meal logged" else "${day.mealCount} meals logged"
        holder.kcal.text = "${formatInt(day.kcal)} / ${formatInt(goal)} kcal"

        val over = day.kcal > goal
        holder.progress.max = goal.coerceAtLeast(1)
        holder.progress.progress = minOf(day.kcal, goal).coerceAtLeast(0)
        val context = holder.itemView.context
        holder.progress.progressTintList = ColorStateList.valueOf(
            ContextCompat.getColor(context, if (over) R.color.mealzy_danger else R.color.mealzy_green)
        )
        holder.kcal.setTextColor(
            ContextCompat.getColor(context, if (over) R.color.mealzy_danger else R.color.mealzy_text)
        )

        holder.itemView.setOnClickListener { onDayClick(day) }
    }

    override fun getItemCount(): Int = items.size
}
