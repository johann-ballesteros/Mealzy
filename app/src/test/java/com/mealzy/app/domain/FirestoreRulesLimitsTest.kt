package com.mealzy.app.domain

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app must never accept a value the server refuses: offline it would look saved, then vanish. */
class FirestoreRulesLimitsTest {

    // Unit tests run in the app/ folder.
    private val rules = File("../firebase/firestore.rules").readText()

    private fun assertRule(text: String) =
        assertTrue("firestore.rules should contain: $text", rules.contains(text))

    @Test
    fun profileLimits_matchTheRules() {
        with(ProfileLimits) {
            assertRule("optionalNumber(data, 'age', $AGE_MIN, $AGE_MAX)")
            assertRule("optionalNumber(data, 'height', $HEIGHT_MIN, $HEIGHT_MAX)")
            assertRule("optionalNumber(data, 'weight', ${WEIGHT_MIN.toInt()}, ${WEIGHT_MAX.toInt()})")
            assertRule("data.kg >= ${WEIGHT_MIN.toInt()} && data.kg <= ${WEIGHT_MAX.toInt()}")
            assertRule("optionalString(data, 'fullName', $NAME_LENGTH)")
            assertRule("optionalString(data, 'username', $NAME_LENGTH)")
        }
    }

    @Test
    fun mealLimits_matchTheRules() {
        assertRule("data.name.size() <= ${MealLimits.NAME_LENGTH}")
        assertRule("data.kcal <= ${MealLimits.KCAL_MAX}")
        for (macro in listOf("protein", "carbs", "fat")) {
            assertRule("optionalNumber(data, '$macro', 0, ${MealLimits.MACRO_MAX})")
        }
    }

    @Test
    fun goalSafety_matchesTheRules() {
        assertRule("data.get('age', 0) >= ${GoalSafety.MIN_WEIGHT_LOSS_AGE}")
        assertRule("data.get('dailyCalorieGoal', 0) >= ${GoalSafety.MIN_WEIGHT_LOSS_KCAL}")
    }
}
