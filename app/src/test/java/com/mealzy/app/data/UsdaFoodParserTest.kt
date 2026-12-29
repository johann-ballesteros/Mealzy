package com.mealzy.app.data

import com.mealzy.app.domain.Macros
import com.mealzy.app.domain.Portion
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class UsdaFoodParserTest {

    private fun food(name: String, vararg nutrients: String) =
        """{"description":"$name","foodNutrients":[${nutrients.joinToString(",")}]}"""

    private fun nutrient(number: String, unit: String, value: String) =
        """{"nutrientNumber":"$number","unitName":"$unit","value":$value}"""

    private fun parse(vararg foods: String) =
        UsdaFoodParser.parse("""{"foods":[${foods.joinToString(",")}]}""")

    @Test
    fun readsNameAndRoundedCalories() {
        assertEquals(
            listOf(FoodItem("Rice, white, cooked", 130, Portion.Unit.GRAMS)),
            parse(food("Rice, white, cooked", nutrient("208", "KCAL", "129.6")))
        )
    }

    @Test
    fun ignoresKilojoulesAndPrefersTheStandardEnergyValue() {
        val energy = arrayOf(
            nutrient("958", "KCAL", "99"), nutrient("208", "kJ", "544"), nutrient("208", "KCAL", "130")
        )
        assertEquals(130, parse(food("Rice", *energy)).single().kcal)
        assertEquals(99, parse(food("Rice", energy[0], energy[1])).single().kcal)
    }

    @Test
    fun readsMacrosOnlyWhenAllThreeAreKnown() {
        val kcal = nutrient("208", "KCAL", "130")
        val protein = nutrient("203", "G", "2.69")
        val fat = nutrient("204", "G", "0.28")
        assertEquals(
            Macros(2.69, 28.2, 0.28),
            parse(food("Rice", kcal, protein, fat, nutrient("205", "G", "28.2"))).single().macros
        )
        assertEquals(0.0, parse(food("Egg", kcal, protein, fat, nutrient("205", "G", "-0.1"))).single().macros!!.carbs, 0.0)
        assertNull(parse(food("Rice", kcal, protein, fat)).single().macros)
    }

    @Test
    fun makesAllCapsNamesReadable() {
        assertEquals("Banana, raw", parse(food("BANANA, RAW", nutrient("208", "KCAL", "89"))).single().name)
    }

    @Test
    fun skipsFoodsWithoutANameOrCalories() {
        assertEquals(
            emptyList<FoodItem>(),
            parse(food("Water", nutrient("208", "KCAL", "0")), food("Unknown"), food("", nutrient("208", "KCAL", "50")))
        )
    }

    @Test
    fun handlesUnexpectedAnswers() {
        assertEquals(emptyList<FoodItem>(), UsdaFoodParser.parse("{}"))
        assertThrows(IOException::class.java) { UsdaFoodParser.parse("<html>Too busy</html>") }
    }
}
