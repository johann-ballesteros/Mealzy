package com.mealzy.app.data

import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.Portion
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Food search on the internet. */
interface OnlineFoodSource {
    /** Results per 100 g. Throws [IOException] when the search fails. */
    suspend fun search(query: String, limit: Int): List<FoodItem>
}

/** Online food search backed by USDA FoodData Central. */
class UsdaFoodSource(
    private val apiKey: String,
    private val io: CoroutineDispatcher = Dispatchers.IO
) : OnlineFoodSource {

    // Small in-memory cache so typing and backspacing doesn't burn API quota.
    private val cache = object : LinkedHashMap<String, List<FoodItem>>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<FoodItem>>?) =
            size > 40
    }

    override suspend fun search(query: String, limit: Int): List<FoodItem> {
        val key = "${query.trim().lowercase()}|$limit"
        synchronized(cache) { cache[key] }?.let { return it }
        // Cached in here, so a search that is cancelled while loading isn't paid for twice.
        return withContext(io) {
            UsdaFoodParser.parse(fetch(query.trim(), limit))
                .also { items -> synchronized(cache) { cache[key] = items } }
        }
    }

    private fun fetch(query: String, limit: Int): String {
        val q = URLEncoder.encode(query, "UTF-8")
        val types = URLEncoder.encode("Foundation,SR Legacy,Survey (FNDDS)", "UTF-8")
        val conn = URL("$SEARCH_URL?api_key=$apiKey&query=$q&dataType=$types&pageSize=$limit")
            .openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("USDA search failed ($code)")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val SEARCH_URL = "https://api.nal.usda.gov/fdc/v1/foods/search"
        const val TIMEOUT_MS = 10_000
    }
}

object UsdaFoodParser {

    // Energy (kcal) nutrient numbers: 208 is standard; 957/958 are Atwater energy values.
    private val ENERGY_NUMBERS = listOf("208", "957", "958")
    private const val PROTEIN_NUMBER = "203"
    private const val FAT_NUMBER = "204"
    private const val CARBS_NUMBER = "205"

    /** Foods in [body] that have calories. Throws [IOException] when it is not a USDA answer. */
    fun parse(body: String): List<FoodItem> {
        val foods = try {
            JSONObject(body).optJSONArray("foods")
        } catch (e: org.json.JSONException) {
            throw IOException("Unreadable USDA answer", e)
        } ?: return emptyList()

        return (0 until foods.length()).mapNotNull { i ->
            val food = foods.optJSONObject(i) ?: return@mapNotNull null
            val description = food.optString("description").trim()
            val nutrients = food.optJSONArray("foodNutrients") ?: return@mapNotNull null
            val kcal = ENERGY_NUMBERS.firstNotNullOfOrNull { amount(nutrients, it, "KCAL") }
                ?.roundToInt() ?: 0
            if (description.isEmpty() || kcal <= 0) null
            else FoodItem(tidy(description), kcal, Portion.Unit.GRAMS, macros(nutrients))
        }
    }

    /** Null unless all three are known, so a missing value never looks like zero. */
    private fun macros(nutrients: JSONArray): Macros? {
        return Macros(
            protein = amount(nutrients, PROTEIN_NUMBER, "G") ?: return null,
            carbs = amount(nutrients, CARBS_NUMBER, "G") ?: return null,
            fat = amount(nutrients, FAT_NUMBER, "G") ?: return null
        )
    }

    private fun amount(nutrients: JSONArray, number: String, unit: String): Double? =
        (0 until nutrients.length()).firstNotNullOfOrNull { i ->
            nutrients.optJSONObject(i)
                ?.takeIf {
                    it.optString("nutrientNumber") == number &&
                        it.optString("unitName").equals(unit, ignoreCase = true)
                }
                ?.optDouble("value", Double.NaN)
                ?.takeIf { !it.isNaN() }
                ?.coerceAtLeast(0.0) // carbs are a calculated difference and can dip under zero
        }

    /** Some USDA descriptions are ALL CAPS; make them readable. */
    private fun tidy(text: String): String {
        val fixed = if (text == text.uppercase()) text.lowercase() else text
        return fixed.replaceFirstChar { it.uppercase() }
    }
}
