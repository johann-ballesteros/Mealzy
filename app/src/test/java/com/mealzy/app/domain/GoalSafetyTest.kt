package com.mealzy.app.domain

import com.mealzy.app.domain.CalorieCalculator.GOAL_GAIN
import com.mealzy.app.domain.CalorieCalculator.GOAL_LOSE
import com.mealzy.app.domain.CalorieCalculator.GOAL_MAINTAIN
import com.mealzy.app.domain.GoalSafety.Block
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoalSafetyTest {

    @Test
    fun weightLoss_isBlockedUntil18() {
        assertEquals(Block.UNDER_AGE, GoalSafety.check(GOAL_LOSE, 17, 2000))
        assertNull(GoalSafety.check(GOAL_LOSE, 18, 2000))
    }

    @Test
    fun weightLoss_isBlockedBelow800Kcal() {
        assertEquals(Block.TARGET_TOO_LOW, GoalSafety.check(GOAL_LOSE, 30, 799))
        assertNull(GoalSafety.check(GOAL_LOSE, 30, 800))
    }

    @Test
    fun maintainAndGain_areNeverBlocked() {
        assertNull(GoalSafety.check(GOAL_MAINTAIN, 12, 700))
        assertNull(GoalSafety.check(GOAL_GAIN, 12, 700))
    }
}
