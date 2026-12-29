package com.mealzy.app.domain

import com.mealzy.app.domain.CalorieCalculator.GOAL_GAIN
import com.mealzy.app.domain.CalorieCalculator.GOAL_LOSE
import com.mealzy.app.domain.CalorieCalculator.GOAL_MAINTAIN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalPlannerTest {

    // Maintenance 2710.5625, see CalorieCalculatorTest
    private val man = BodyProfile("Male", 30, 175.0, 80.0, "Moderately Active")

    @Test
    fun appliesThePaceToMaintenance() {
        val lose = GoalPlanner.plan(man, GOAL_LOSE, 0.5)
        assertEquals(2711, lose.maintenanceKcal)
        assertEquals(2161, lose.targetKcal)
        assertFalse(lose.belowFloor)
        assertNull(lose.block)
        assertEquals(3261, GoalPlanner.plan(man, GOAL_GAIN, 0.5).targetKcal)
    }

    @Test
    fun maintainingIgnoresThePace() {
        val plan = GoalPlanner.plan(man, GOAL_MAINTAIN, 0.75)
        assertEquals(0.0, plan.weeklySpeed, 0.0)
        assertEquals(plan.maintenanceKcal, plan.targetKcal)
    }

    @Test
    fun belowTheRecommendedMinimumIsFlaggedButAllowed() {
        val plan = GoalPlanner.plan(man.copy(activityLevel = "Sedentary"), GOAL_LOSE, 1.0)
        assertEquals(999, plan.targetKcal)
        assertTrue(plan.belowFloor)
        assertNull(plan.block)
        assertEquals(0.54, plan.safePace, 0.0001)
    }

    @Test
    fun unsafeGoalsAreBlocked() {
        assertEquals(GoalSafety.Block.UNDER_AGE, GoalPlanner.plan(man.copy(age = 17), GOAL_LOSE, 0.25).block)
        val small = BodyProfile("Female", 40, 150.0, 45.0, "Sedentary")
        assertEquals(GoalSafety.Block.TARGET_TOO_LOW, GoalPlanner.plan(small, GOAL_LOSE, 1.0).block)
    }

    @Test
    fun parsesTypedPaces() {
        assertEquals(0.35, GoalPlanner.parsePace(" 0,35 ")!!, 0.0)
        listOf("", "abc", "0.05", "1.1", "NaN").forEach { assertNull(it, GoalPlanner.parsePace(it)) }
    }
}
