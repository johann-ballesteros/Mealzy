package com.mealzy.app.ui.weight

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.chart.ChartView
import com.mealzy.app.ui.common.AppDialog
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.DayPicker
import com.mealzy.app.ui.common.HeaderAdapter
import com.mealzy.app.ui.common.WeightLossWarning
import com.mealzy.app.ui.common.collectWhileStarted
import com.mealzy.app.ui.common.formatInt
import com.mealzy.app.ui.common.formatShortDate
import com.mealzy.app.ui.common.padForSystemBars
import com.mealzy.app.ui.common.screenViewModel
import java.time.LocalDate

/** The weight log: current weight, trend and every recent entry. */
class WeightActivity : AppCompatActivity() {

    private val viewModel by screenViewModel { WeightViewModel(it.weights, it.users) }
    private val adapter = WeightAdapter(onEdit = { openSheet(it.date) }, onDelete = ::confirmDelete)
    private lateinit var header: View
    private lateinit var dayPicker: DayPicker
    private var sheet: LogWeightSheet? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_weight)
        padForSystemBars()

        val list = findViewById<RecyclerView>(R.id.rvWeights)
        list.layoutManager = LinearLayoutManager(this)
        header = layoutInflater.inflate(R.layout.view_weight_header, list, false)
        if (savedInstanceState != null) { // don't grow again after a rotation
            header.findViewById<ChartView>(R.id.chartWeight).animateNext = false
        }
        list.adapter = ConcatAdapter(HeaderAdapter(header), adapter)

        dayPicker = DayPicker(this, { sheet?.setDate(it) }, allowFuture = false)
        findViewById<View>(R.id.btnWeightBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnLogWeight).setOnClickListener { openSheet(viewModel.today) }

        collectWhileStarted(viewModel.entries) { it?.let(::render) }
        collectWhileStarted(viewModel.events, ::onEvent)
    }

    override fun onStart() {
        super.onStart()
        Router.requireSignIn(this)
    }

    override fun onDestroy() {
        sheet?.dismiss()
        super.onDestroy()
    }

    private fun render(entries: List<WeightEntry>) {
        adapter.submit(entries)
        val latest = entries.firstOrNull()
        header.findViewById<View>(R.id.llWeightTrend).isVisible = latest != null
        header.findViewById<View>(R.id.tvWeightEmpty).isVisible = latest == null
        header.findViewById<View>(R.id.tvWeightEntries).isVisible = latest != null
        if (latest == null) return
        header.findViewById<TextView>(R.id.tvWeightCurrent).text = "${formatNumber(latest.kg)} kg"
        header.findViewById<TextView>(R.id.tvWeightChange).text = weightChange(entries)
        header.findViewById<ChartView>(R.id.chartWeight).showWeights(entries)
    }

    private fun openSheet(date: LocalDate) {
        sheet?.dismiss()
        sheet = LogWeightSheet(
            this, viewModel.entries.value.orEmpty(), viewModel.today, date, dayPicker::show, viewModel::save
        ).also { it.show() }
    }

    private fun confirmDelete(entry: WeightEntry) = AppDialog.confirmDelete(
        this, "Delete this entry?",
        "${formatNumber(entry.kg)} kg on ${formatShortDate(entry.date)} will be removed from your log."
    ) { viewModel.delete(entry) }

    private fun onEvent(event: WeightEvent) = when (event) {
        is WeightEvent.Saved ->
            AppToast.success(this, "Weight saved", "${formatNumber(event.entry.kg)} kg")
        WeightEvent.Deleted -> AppToast.show(this, AppToast.Type.DELETED, "Entry deleted")
        is WeightEvent.OfferGoal -> AppDialog.ask(
            context = this,
            icon = R.drawable.ic_weight,
            title = "Update your calorie goal?",
            message = "At ${formatNumber(event.plan.body.weightKg)} kg your daily goal would be " +
                "${formatInt(event.plan.targetKcal)} kcal instead of ${formatInt(event.currentKcal)} kcal.",
            confirmText = "Update goal",
            cancelText = "Keep ${formatInt(event.currentKcal)} kcal"
        ) { viewModel.applyGoal(event.plan) }
        is WeightEvent.ConfirmLowTarget ->
            WeightLossWarning.show(this, event.plan.targetKcal, event.plan.floorKcal) {
                viewModel.applyGoal(event.plan, confirmed = true)
            }
        is WeightEvent.GoalBlocked -> AppDialog.notice(
            this, R.drawable.ic_alert, "Your goal needs a look",
            "Your weight is saved, but your calorie goal can't be recalculated for it. " +
                getString(event.block.message, event.block.limit)
        )
        is WeightEvent.GoalUpdated ->
            AppToast.success(this, "Goal updated", "${formatInt(event.targetKcal)} kcal a day")
        is WeightEvent.Failed -> AppToast.error(this, event.what, event.cause.message)
    }
}
