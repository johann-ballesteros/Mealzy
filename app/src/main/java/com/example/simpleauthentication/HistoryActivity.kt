package com.example.simpleauthentication

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class HistoryActivity : AppCompatActivity() {

    private lateinit var adapter: HistoryAdapter
    private lateinit var tvEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_history)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        tvEmpty = findViewById(R.id.tvHistoryEmpty)

        adapter = HistoryAdapter { day ->
            val intent = Intent(this, MealPlanActivity::class.java)
            intent.putExtra("date", day.date) // yyyy-MM-dd
            startActivity(intent)
        }

        val rv = findViewById<RecyclerView>(R.id.rvHistory)
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        findViewById<Button>(R.id.btnHistoryBack).setOnClickListener { finish() }
    }

    override fun onResume() {
        super.onResume()
        loadHistory()
    }

    private fun loadHistory() {
        val user = FirebaseAuth.getInstance().currentUser
        if (user == null) {
            Router.route(this)
            return
        }

        val userRef = FirebaseFirestore.getInstance().collection("users").document(user.uid)

        userRef.get()
            .addOnSuccessListener { userDoc ->
                val goal = (userDoc.get("dailyCalorieGoal") as? Number)?.toInt() ?: 2000

                // No orderBy here, so no composite index is needed; grouping/sorting is client-side.
                userRef.collection("meals").get()
                    .addOnSuccessListener { snapshot ->
                        val days = snapshot.documents
                            .mapNotNull { d ->
                                val date = d.getString("date") ?: return@mapNotNull null
                                if (d.getString("status") == "planned") return@mapNotNull null
                                date to ((d.get("kcal") as? Number)?.toInt() ?: 0)
                            }
                            .groupBy({ it.first }, { it.second })
                            .map { (date, kcals) -> DayTotal(date, kcals.sum(), kcals.size) }
                            .sortedByDescending { it.date } // yyyy-MM-dd sorts correctly as text

                        adapter.submit(days, goal)
                        tvEmpty.visibility = if (days.isEmpty()) View.VISIBLE else View.GONE
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Unable to load history: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Unable to load profile: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}