package com.lingchu.aichef.data

import kotlin.math.roundToInt

fun Recipe.isSeasoning(raw: String) = SafetyFilter.isDefaultPantryStaple(raw, title)
val Recipe.primaryCount: Int get() = matchedIngredients.count { !isSeasoning(it) }
val Recipe.primaryTotal: Int get() = primaryCount + missingIngredients.size

// For a dish built around an aromatic, show the ingredient itself in place of a score.
val Recipe.seasoningMain: String? get() {
    val main = SafetyFilter.rules.seasoningMains[title.trim()] ?: return null
    return (matchedIngredients + missingIngredients).firstOrNull {
        SafetyFilter.cleanIngredientKey(it) == main
    }?.let(SafetyFilter::bareName)
}

/** Shared rule vocabulary lives in contracts/food. Keep the decision order in sync with backend/app/safety.py. */
object MealRules {
    private val rules get() = SafetyFilter.rules
    private val appliances by lazy {
        buildMap {
            rules.equipment.forEach { (key, aliases) ->
                put(key, key)
                for (name in aliases) put(name, key)
            }
        }
    }
    private val detectedInStep by lazy {
        val names = (rules.stepFoods + rules.aliases.filterValues { it in rules.stepFoods }.keys +
            rules.preparations.filterValues { it in rules.stepFoods }.keys + rules.staples + rules.seasonings)
            .filter { it.length >= 2 }.distinct().sortedByDescending { it.length }
        Regex(names.joinToString("|") { Regex.escape(it) })
    }
    private val action = Regex("""(?:加入|下入|倒入|放入|拌入|铺上|加上|撒入|把|将|和|与|、|再加|放|加|下)\s*(?:切好的?|洗净的?|适量|少许|准备好的?)?\s*$""")
    private val optionalCue = Regex("""可选|可以不|可不|可省|如果|喜欢|也可|可以加|酌情|不加|替代|代替|换成|不用|不要|无需|不放""")
    private val soup = Regex("""汤$|羹$|汤品$|浓汤|清汤|蛋花汤|煲汤""")

    // Only infer explicit additions. Recognize longer words first so 番茄酱 never silently becomes a fresh 番茄.
    private fun unlisted(recipe: Recipe): List<String> = buildList {
        for (step in recipe.steps) {
            for (clause in step.instruction.split('，', ',', '。', '；', ';', '\n')) {
                if (optionalCue.containsMatchIn(clause)) continue
                for (match in detectedInStep.findAll(clause)) {
                    val name = match.value
                    if (SafetyFilter.cleanIngredientKey(name) !in rules.stepFoods) continue
                    if (action.containsMatchIn(clause.substring(0, match.range.first))) add(name)
                }
            }
        }
    }

    /** Re-evaluate historical dishes without deleting them or trusting claims made for an earlier basket. */
    fun reconcile(recipe: Recipe, available: Set<String>?): Recipe {
        val title = recipe.title.trim()
        val have = linkedMapOf<String, String>()
        val need = linkedMapOf<String, String>()
        fun classify(items: List<String>, claimed: Boolean) {
            for (raw in items) {
                val key = SafetyFilter.cleanIngredientKey(raw)
                if (key.isEmpty() || key in have || key in need) continue
                val present = SafetyFilter.isStapleKey(key, title) || (available?.contains(key) ?: claimed)
                (if (present) have else need)[key] = raw.trim()
            }
        }
        classify(recipe.matchedIngredients, true)
        classify(recipe.missingIngredients, false)
        // A short reference in a step can point back to a specific listed ingredient.
        // Never use this table to turn a generic basket item into a specific cut.
        val listed = have.keys + need.keys
        classify(unlisted(recipe).filterNot { raw ->
            rules.stepReferences[SafetyFilter.cleanIngredientKey(raw)]?.any { it in listed } == true
        }, false)
        val core = have.keys.count { !SafetyFilter.isStapleKey(it, title) }
        val total = core + need.size
        return recipe.copy(
            matchedIngredients = have.values.toList(), missingIngredients = need.values.toList(),
            matchPercent = if (total == 0) 0 else (100.0 * core / total).roundToInt()
        )
    }

    fun allowed(recipe: Recipe, profile: UserProfile, mode: MealComboMode): Boolean =
        permits(recipe.cookMinutes, recipe.equipmentUsed + recipe.steps.map { it.instruction }, profile, mode)

    fun permits(minutes: Int, equipment: List<String>, profile: UserProfile, mode: MealComboMode): Boolean {
        val limit = if (mode == MealComboMode.QUICK_SOLO) minOf(15, profile.maxMinutes) else profile.maxMinutes
        if (minutes !in 1..limit) return false
        if (profile.equipment.isEmpty()) return true
        val owned = profile.equipment.mapTo(hashSetOf()) { appliances[it.trim().lowercase()] ?: it.trim() }
        val text = equipment.joinToString(" ").lowercase()
        return appliances.none { (keyword, gear) -> keyword in text && gear !in owned }
    }

    private fun isSoup(recipe: Recipe) = soup.containsMatchIn(recipe.title.trim())
    private fun protein(recipe: Recipe) = (recipe.matchedIngredients + recipe.missingIngredients)
        .filterNot(recipe::isSeasoning).any { raw ->
            val key = SafetyFilter.cleanIngredientKey(raw).replace("鱼腥草", "").replace("贝贝南瓜", "")
            rules.proteinFoods.any { it in key }
        }

    // 只打破离线推荐的平局，不改主料、偏好、耗时排序。夜间不做时段推断。
    private fun suitsMeal(recipe: Recipe, localHour: Int?): Boolean = when (localHour ?: -1) {
        in 5..9 -> breakfast.containsMatchIn(recipe.title)
        in 10..15 -> lunch.containsMatchIn(recipe.title)
        in 16..21 -> isSoup(recipe) || dinner.containsMatchIn(recipe.title)
        else -> false
    }

    private val breakfast = Regex("粥$|饼$|吐司|三明治|蒸蛋|蛋羹$|馒头|包子|豆浆")
    private val lunch = Regex("炒|盖饭$|拌饭$|盖浇|焖饭$|拌面$")
    private val dinner = Regex("炖|红烧|清蒸|焖|砂锅|煲$")

    fun arrange(
        choices: List<Recipe>, mode: MealComboMode, limit: Int = 3, localHour: Int? = null
    ): List<Recipe> {
        val ranked = choices.sortedWith(
            compareByDescending<Recipe> { it.matchPercent }
                .thenByDescending { it.primaryCount }
                .thenByDescending { it.preferenceMatch.isNotBlank() }
                .thenBy { it.cookMinutes }
                .thenByDescending { suitsMeal(it, localHour) }
        )
        return selectRoles(ranked, mode, limit)
    }

    // Retain the caller's order within each role, including when restoring an AI meal.
    fun selectRoles(ranked: List<Recipe>, mode: MealComboMode, limit: Int = 3): List<Recipe> {
        return when (mode) {
            MealComboMode.MEAT_AND_VEG -> {
                val mains = ranked.filterNot(::isSoup)
                listOfNotNull(mains.firstOrNull(::protein), mains.firstOrNull { !protein(it) })
            }
            MealComboMode.TWO_DISH_SOUP ->
                ranked.filterNot(::isSoup).take(2) + ranked.filter(::isSoup).take(1)
            else -> ranked.take(limit)
        }
    }

    fun shortage(choices: List<Recipe>, mode: MealComboMode): String {
        val mains = choices.filterNot(::isSoup)
        val missing = when (mode) {
            MealComboMode.MEAT_AND_VEG -> listOfNotNull(
                "一道主菜".takeIf { mains.none(::protein) },
                "一道素菜".takeIf { mains.all(::protein) }
            )
            MealComboMode.TWO_DISH_SOUP -> listOfNotNull(
                when (mains.size) { 0 -> "两道菜"; 1 -> "一道菜"; else -> null },
                "一道汤".takeIf { choices.none(::isSoup) }
            )
            else -> emptyList()
        }
        return if (missing.isEmpty()) "" else mode.label + "还差" + missing.joinToString("、") + "，可调整食材再试。"
    }
}
