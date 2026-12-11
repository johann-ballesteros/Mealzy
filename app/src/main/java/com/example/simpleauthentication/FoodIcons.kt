package com.example.simpleauthentication

/** Picks an emoji for a food by keyword, so no photos are needed. First matching rule wins. */
object FoodIcons {

    private val rules: List<Pair<List<String>, String>> = listOf(
        listOf("salad", "vegetable", "veggie") to "🥗",
        listOf("halo-halo", "ice cream", "dessert") to "🍧",
        listOf("banana", "turon") to "🍌",
        listOf("sinigang", "tinola", "soup", "stew", "kare") to "🍲",
        listOf("silog") to "🍛",
        listOf("pancit", "noodle", "pasta", "spaghetti") to "🍜",
        listOf("lumpia", "spring roll") to "🥟",
        listOf("shrimp", "prawn") to "🍤",
        listOf("fish", "galunggong", "tilapia", "bangus", "tuna") to "🐟",
        listOf("rice") to "🍚",
        listOf("pandesal", "bread", "toast", "sandwich") to "🍞",
        listOf("egg") to "🥚",
        listOf("apple") to "🍎",
        listOf("mango") to "🥭",
        listOf("orange") to "🍊",
        listOf("grape") to "🍇",
        listOf("avocado") to "🥑",
        listOf("carrot") to "🥕",
        listOf("broccoli") to "🥦",
        listOf("tomato") to "🍅",
        listOf("potato", "fries") to "🥔",
        listOf("oatmeal", "cereal") to "🥣",
        listOf("yogurt", "yoghurt", "milk") to "🥛",
        listOf("coffee") to "☕",
        listOf("juice") to "🧃",
        listOf("burger") to "🍔",
        listOf("pizza") to "🍕",
        listOf("cheese") to "🧀",
        listOf("chocolate", "candy") to "🍫",
        listOf("cookie", "biscuit") to "🍪",
        listOf("peanut", "almond", "cashew") to "🥜",
        listOf("beef", "steak", "tapa") to "🥩",
        listOf("pork", "lechon", "bacon") to "🍖",
        listOf("chicken") to "🍗"
    )

    fun emojiFor(name: String): String {
        val n = name.lowercase()
        return rules.firstOrNull { (keys, _) -> keys.any { n.contains(it) } }?.second ?: "🍽️"
    }
}