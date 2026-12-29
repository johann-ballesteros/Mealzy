package com.mealzy.app.ui.history

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mealzy.app.R
import com.mealzy.app.data.WeightEntry
import com.mealzy.app.domain.formatNumber
import com.mealzy.app.ui.Router
import com.mealzy.app.ui.chart.ChartView
import com.mealzy.app.ui.common.AppToast
import com.mealzy.app.ui.common.HeaderAdapter
import com.mealzy.app.ui.common.collectWhileStarted
import com.mealzy.app.ui.common.padForSystemBars
import com.mealzy.app.ui.common.screenViewModel
import com.mealzy.app.ui.home.HomeActivity
import com.mealzy.app.ui.weight.WeightActivity
import com.mealzy.app.ui.weight.showWeights
import com.mealzy.app.ui.weight.weightChange

class HistoryActivity : AppCompatActivity() {

    private lateinit var header: View
    private val viewModel by screenViewModel { HistoryViewModel(it.meals, it.users, it.weights) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_history)
        padForSystemBars()

        val adapter = HistoryAdapter { day ->
            startActivity(Intent(this, HomeActivity::class.java).putExtra("date", day.date))
        }
        val rv = findViewById<RecyclerView>(R.id.rvHistory)
        rv.layoutManager = LinearLayoutManager(this)
        header = layoutInflater.inflate(R.layout.view_history_header, rv, false)
        if (savedInstanceState != null) { // don't grow again after a rotation
            header.findViewById<ChartView>(R.id.chartCalories).animateNext = false
            header.findViewById<ChartView>(R.id.chartWeightTrend).animateNext = false
        }
        rv.adapter = ConcatAdapter(HeaderAdapter(header), adapter)

        val btnPrevious = header.findViewById<View>(R.id.btnPrevWeek)
        val btnNext = header.findViewById<View>(R.id.btnNextWeek)
        btnPrevious.setOnClickListener { viewModel.showPreviousWeek() }
        btnNext.setOnClickListener { viewModel.showNextWeek() }
        header.findViewById<View>(R.id.cardWeight).setOnClickListener {
            startActivity(Intent(this, WeightActivity::class.java))
        }

        val tvEmpty = header.findViewById<TextView>(R.id.tvHistoryEmpty)
        val btnOlder = findViewById<Button>(R.id.btnHistoryOlder)
        btnOlder.setOnClickListener { viewModel.showOlder() }
        findViewById<Button>(R.id.btnHistoryBack).setOnClickListener { finish() }

        collectWhileStarted(viewModel.state) { state ->
            state.days?.let { adapter.submit(it, state.goal) }
            tvEmpty.text = getString(R.string.history_empty, state.windowDays)
            tvEmpty.isVisible = state.days?.isEmpty() == true
            btnOlder.isVisible = state.hasOlder
            btnPrevious.isInvisible = !state.hasPreviousWeek
            btnNext.isInvisible = !state.hasNextWeek
            if (state.days != null) showWeek(state)
            btnOlder.isEnabled = !state.loading
        }
        collectWhileStarted(viewModel.weights) { it?.let(::showWeights) }
        collectWhileStarted(viewModel.loadErrors) { AppToast.error(this, it.what, it.cause.message) }
    }

    private fun showWeek(state: HistoryUiState) {
        header.findViewById<TextView>(R.id.tvWeekLabel).text = weekLabel(state)
        header.findViewById<TextView>(R.id.tvWeekSummary).text = weekSummary(state)
        header.findViewById<ChartView>(R.id.chartCalories).showWeek(state)
    }

    private fun showWeights(entries: List<WeightEntry>) {
        header.findViewById<TextView>(R.id.tvWeightSummary).text =
            if (entries.isEmpty()) "Log your weight to see your trend"
            else "${formatNumber(entries.first().kg)} kg · ${weightChange(entries)}"
        val chart = header.findViewById<ChartView>(R.id.chartWeightTrend)
        chart.isVisible = entries.size > 1
        if (entries.size > 1) chart.showWeights(entries)
    }

    override fun onStart() {
        super.onStart()
        if (Router.requireSignIn(this)) viewModel.refresh()
    }
}
