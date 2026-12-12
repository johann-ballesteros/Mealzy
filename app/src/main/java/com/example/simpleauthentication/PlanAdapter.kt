package com.example.simpleauthentication

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

sealed class PlanRow {
    data class Header(val type: String) : PlanRow()
    data class Item(val meal: Meal) : PlanRow()
}

/**
 * Meals grouped by Breakfast / Lunch / Dinner / Snacks.
 * manage = true  -> Edit + Delete buttons (Log a Meal / planning page)
 * manage = false -> Consume button (Meal Plan home page)
 */
class PlanAdapter(
    private val manage: Boolean,
    private val onConsume: (Meal) -> Unit = {},
    private val onEdit: (Meal) -> Unit = {},
    private val onDelete: (Meal) -> Unit = {}
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ITEM = 1
    }

    private val types = listOf("Breakfast", "Lunch", "Dinner", "Snacks")
    private val icons = mapOf(
        "Breakfast" to "🍳", "Lunch" to "🥗", "Dinner" to "🍲", "Snacks" to "🍎"
    )

    private var rows: List<PlanRow> = emptyList()
    private var consumeEnabled = true

    /** consumeEnabled = false greys out Consume (e.g. future dates). */
    fun submit(meals: List<Meal>, consumeEnabled: Boolean = true) {
        this.consumeEnabled = consumeEnabled
        val out = ArrayList<PlanRow>()
        for (type in types) {
            val group = meals.filter { it.mealType == type }
            if (group.isEmpty()) continue
            out.add(PlanRow.Header(type))
            group.forEach { out.add(PlanRow.Item(it)) }
        }
        rows = out
        notifyDataSetChanged()
    }

    class HeaderVH(val title: TextView) : RecyclerView.ViewHolder(title)

    class ItemVH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.tvPlanIcon)
        val name: TextView = view.findViewById(R.id.tvPlanName)
        val kcal: TextView = view.findViewById(R.id.tvPlanKcal)
        val consume: Button = view.findViewById(R.id.btnPlanConsume)
        val edit: ImageButton = view.findViewById(R.id.btnPlanEdit)
        val delete: ImageButton = view.findViewById(R.id.btnPlanDelete)
    }

    override fun getItemViewType(position: Int): Int =
        if (rows[position] is PlanRow.Header) TYPE_HEADER else TYPE_ITEM

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(inflater.inflate(R.layout.item_plan_header, parent, false) as TextView)
        } else {
            ItemVH(inflater.inflate(R.layout.item_plan_meal, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is PlanRow.Header ->
                (holder as HeaderVH).title.text = "${icons[row.type].orEmpty()} ${row.type}"
            is PlanRow.Item -> bindItem(holder as ItemVH, row.meal)
        }
    }

    private fun bindItem(h: ItemVH, meal: Meal) {
        h.icon.text = FoodIcons.emojiFor(meal.name)
        h.name.text = meal.name
        h.kcal.text = "${"%,d".format(meal.kcal)} kcal"

        if (manage) {
            h.consume.visibility = View.GONE
            h.edit.visibility = View.VISIBLE
            h.delete.visibility = View.VISIBLE
            h.edit.setOnClickListener { onEdit(meal) }
            h.delete.setOnClickListener { onDelete(meal) }
        } else {
            h.edit.visibility = View.GONE
            h.delete.visibility = View.GONE
            h.consume.visibility = View.VISIBLE

            if (meal.status == MealStatus.CONSUMED) {
                h.consume.text = "Consumed ✓"
                h.consume.isEnabled = false
            } else {
                h.consume.text = "Consume"
                h.consume.isEnabled = consumeEnabled
                h.consume.setOnClickListener {
                    h.consume.isEnabled = false // blocks double taps right away
                    onConsume(meal)
                }
            }
        }
    }

    override fun getItemCount(): Int = rows.size
}