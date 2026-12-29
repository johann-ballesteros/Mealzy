package com.mealzy.app.ui

import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text must stay readable in light and dark mode (WCAG: 4.5 for text, 3 for large text and icons). */
class ColorContrastTest {

    private fun colors(folder: String): Map<String, Int> =
        Regex("""<color name="(\w+)">#(\w+)</color>""")
            .findAll(File("src/main/res/$folder/colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2].takeLast(6).toInt(16) }

    private val light = colors("values")
    private val dark = light + colors("values-night")

    private fun luminance(rgb: Int): Double {
        fun channel(shift: Int): Double {
            val c = (rgb shr shift and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun contrast(a: Int, b: Int): Double {
        val (low, high) = listOf(luminance(a), luminance(b)).sorted()
        return (high + 0.05) / (low + 0.05)
    }

    private fun check(minimum: Double, vararg pairs: Pair<String, String>) {
        val problems = pairs.flatMap { (text, background) ->
            listOf("light" to light, "dark" to dark).mapNotNull { (mode, colors) ->
                val value = contrast(colors.getValue(text), colors.getValue(background))
                "$mode: $text on $background is %.2f".format(value).takeIf { value < minimum }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun textIsReadable() = check(
        4.5,
        "mealzy_text" to "mealzy_bg", "mealzy_text" to "mealzy_surface", "mealzy_text" to "mealzy_mint_soft",
        "mealzy_text" to "mealzy_auth_card", "mealzy_text" to "mealzy_auth_field",
        "mealzy_muted" to "mealzy_bg", "mealzy_muted" to "mealzy_surface", "mealzy_muted" to "mealzy_auth_card",
        "mealzy_nav_active" to "mealzy_mint", "mealzy_green" to "mealzy_bg", "mealzy_green" to "mealzy_surface",
        "mealzy_danger" to "mealzy_surface", "mealzy_danger" to "mealzy_coral_tint",
        "mealzy_warning_text" to "mealzy_warning",
        "white" to "mealzy_action", "white" to "mealzy_danger_action", "white" to "mealzy_inverse",
        "white" to "mealzy_hero_start", "white" to "mealzy_hero_end",
        "mealzy_on_hero" to "mealzy_hero_end", "mealzy_lime" to "mealzy_hero_end",
        "white" to "mealzy_action_bright", "white" to "button_start", "white" to "button_end",
        "mealzy_muted_light" to "mealzy_bg", "mealzy_muted_light" to "mealzy_auth_field",
        "mealzy_green_bright" to "mealzy_bg", "mealzy_green_bright" to "mealzy_mint_soft",
        "mealzy_orange_dark" to "mealzy_surface", "mealzy_orange_dark" to "mealzy_amber_tint",
        "mealzy_on_inverse" to "mealzy_inverse"
    )

    @Test
    fun largeTextIconsAndChartsAreVisible() = check(
        3.0,
        "mealzy_green" to "mealzy_mint", "chart_calories" to "mealzy_surface",
        "chart_weight" to "mealzy_surface"
    )
}
