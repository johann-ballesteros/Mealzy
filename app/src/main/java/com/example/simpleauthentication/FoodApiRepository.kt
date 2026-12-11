package com.example.simpleauthentication

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/** Online food search backed by USDA FoodData Central. Results reuse [FoodItem] (kcal per 100 g). */
object FoodApiRepository {

    private const val SEARCH_URL = "https://api.nal.usda.gov/fdc/v1/foods/search"
    private const val PAGE_SIZE = 15

    // Energy (kcal) nutrient numbers: 208 is standard; 957/958 are Atwater energy values.
    private val ENERGY_NUMBERS = listOf("208", "957", "958")

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Small in-memory cache so typing/backspacing doesn't burn API quota.
    private val cache: MutableMap<String, List<FoodItem>> = Collections.synchronizedMap(
        object : LinkedHashMap<String, List<FoodItem>>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<FoodItem>>?) =
                size > 40
        }
    )

    /** Calorie counter: [kcalPer100g] scaled to [grams], rounded to the nearest kcal. */
    fun kcalForGrams(kcalPer100g: Int, grams: Double): Int =
        (kcalPer100g * grams / 100.0).roundToInt()

    /** Runs the request off the main thread and delivers the result on the main thread. */
    fun search(
        query: String,
        onResult: (List<FoodItem>) -> Unit,
        onError: (Exception) -> Unit,
        pageSize: Int = PAGE_SIZE
    ) {
        executor.execute {
            try {
                val key = "${query.trim().lowercase()}|$pageSize"
                val items = cache[key] ?: fetch(query, pageSize).also { cache[key] = it }
                mainHandler.post { onResult(items) }
            } catch (e: Exception) {
                mainHandler.post { onError(e) }
            }
        }
    }

    private fun fetch(query: String, pageSize: Int): List<FoodItem> {
        val q = URLEncoder.encode(query, "UTF-8")
        val types = URLEncoder.encode("Foundation,SR Legacy,Survey (FNDDS)", "UTF-8")
        val url = URL(
            "$SEARCH_URL?api_key=${BuildConfig.USDA_API_KEY}" +
                    "&query=$q&dataType=$types&pageSize=$pageSize"
        )

        val conn = url.openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000

            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException(
                    when (code) {
                        403 -> "Invalid API key"
                        429 -> "Too many requests, please try again later"
                        else -> "Server error ($code)"
                    }
                )
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parse(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(body: String): List<FoodItem> {
        val foods = JSONObject(body).optJSONArray("foods") ?: return emptyList()
        val out = ArrayList<FoodItem>()

        for (i in 0 until foods.length()) {
            val food = foods.getJSONObject(i)
            val description = food.optString("description").trim()
            if (description.isEmpty()) continue

            val kcal = findEnergyKcal(food.optJSONArray("foodNutrients")) ?: continue
            val rounded = kcal.roundToInt()
            if (rounded <= 0) continue // the app requires kcal > 0

            out.add(FoodItem("${tidy(description)} (100 g)", rounded))
        }
        return out
    }

    private fun findEnergyKcal(nutrients: JSONArray?): Double? {
        if (nutrients == null) return null
        for (number in ENERGY_NUMBERS) {
            for (j in 0 until nutrients.length()) {
                val n = nutrients.getJSONObject(j)
                if (n.optString("nutrientNumber") == number &&
                    n.optString("unitName").equals("KCAL", ignoreCase = true)
                ) {
                    val value = n.optDouble("value", Double.NaN)
                    if (!value.isNaN()) return value
                }
            }
        }
        return null
    }

    /** Some USDA descriptions are ALL CAPS; make them readable. */
    private fun tidy(text: String): String {
        val fixed = if (text == text.uppercase()) text.lowercase() else text
        return fixed.replaceFirstChar { it.uppercase() }
    }
}
