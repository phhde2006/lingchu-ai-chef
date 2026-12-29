package com.lingchu.aichef.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 卡片只说明这道菜实际用到哪些主料，不暗示整篮食材都会用完。 */
internal fun Recipe.mainIngredientLabel(): String {
    val used = matchedIngredients.filterNot(::isSeasoning).map(SafetyFilter::bareName)
    return when {
        used.isEmpty() && missingIngredients.isNotEmpty() -> ""
        used.isEmpty() -> "仅调味"
        used.size == 1 && missingIngredients.isEmpty() -> "主料只用" + used.first()
        else -> "用到" + used.joinToString("、")
    }
}

/** Presentation only. Keep quantities out of inventory, scoring, saved recipes and shopping keys. */
internal class RecipePortions private constructor(
    val heading: String,
    val description: String,
    private val guide: Guide?
) {
    @Serializable
    private data class Guide(
        val title: String,
        val yieldLabel: String,
        val suggestions: Map<String, String> = emptyMap(),
        val keepRatio: Boolean = false
    )

    @Serializable
    private data class Catalog(val approxGrams: Map<String, Int>, val recipes: Map<String, Guide>)

    fun ingredient(raw: String): String {
        val text = raw.trim()
        // A suggested quantity is keyed to an unquantified ingredient in a single edited recipe.
        // Never replace a reported weight, a range or an unfamiliar unit.
        guide?.suggestions?.get(text)?.let { return "$text $it" }
        val display = text.replace(half, " 半").replace(quarter, " 1/4")
        catalog.approxGrams[text]?.let { return "$display（约${it}克）" }
        if (guide?.keepRatio == true) return display
        return metric.matchEntire(display)?.let { match ->
            val (name, quantity) = match.destructured
            "$name 约$quantity"
        } ?: display
    }

    companion object {
        private val catalog by lazy {
            val stream = checkNotNull(RecipePortions::class.java.getResourceAsStream("/portion-guide.json"))
            stream.bufferedReader(Charsets.UTF_8).use { Json.decodeFromString<Catalog>(it.readText()) }
        }
        private val half = Regex(""" 0\.5(?=个|根|块|勺|小勺)""")
        private val quarter = Regex(""" 0\.25(?=个|根|块|勺|小勺)""")
        private val metric = Regex("""^(\S+) (\d+(?:\.\d+)?(?:千克|克|毫升|升|kg|g|ml))$""")
        private val serving = Regex(
            """^(?:大约|约)?\s*(\d+(?:\s*[-~～至]\s*\d+)?|[一二两三四五六七八九十]+)\s*人份(?=$|[ ·，,、|｜。])[\s·，,、|｜。]*"""
        )

        fun forRecipe(recipe: Recipe): RecipePortions {
            // Favorites get a new id, but keep the original local source. AI references can
            // point to the same dish with a different amount and must not inherit its estimates.
            val source = recipe.ragSource
            val localId = when {
                source.startsWith("离线") -> source.substringAfterLast(" #", recipe.id)
                source.isBlank() -> recipe.id
                else -> null
            }
            val guide = localId?.let { catalog.recipes[it] }?.takeIf { it.title == recipe.title }
            val summary = recipe.summary.trim()
            val portion = serving.find(summary)
            val label = portion?.let { "约" + it.groupValues[1] + "人份" } ?: guide?.yieldLabel
            val heading = when {
                label == null -> "用量参考"
                label == "一锅" -> "一锅用量 · 分次取用"
                guide?.keepRatio == true -> "$label · 保留配方比例"
                else -> "$label · 用量参考"
            }
            return RecipePortions(heading, summary.drop(portion?.value?.length ?: 0), guide)
        }
    }
}
