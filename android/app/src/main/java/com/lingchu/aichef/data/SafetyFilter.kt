package com.lingchu.aichef.data

import kotlin.math.max
import kotlin.math.roundToInt

object SafetyFilter {
    private val aliasGroups: List<Pair<List<String>, List<List<String>>>> = listOf(
        listOf("花生", "落花生", "peanut", "peanuts", "groundnut", "arachis") to listOf(
            listOf("花生油", "花生酱", "花生粉", "花生米", "peanut oil", "peanut butter")
        ),
        listOf("海鲜", "海产", "水产", "seafood") to listOf(
            listOf("鱼", "鱼露", "鱼丸", "fish", "fish sauce", "anchovy", "salmon", "tuna", "cod", "三文鱼", "金枪鱼", "鲈鱼", "带鱼", "鳕鱼"),
            listOf("甲壳类", "贝类", "贝", "shellfish", "crustacean", "mollusk", "蛤", "花甲", "clam", "mussel", "虾", "虾仁", "虾皮", "虾酱", "shrimp", "prawn", "lobster", "蟹", "蟹肉", "crab", "牡蛎", "生蚝", "蚝油", "oyster", "oyster sauce", "扇贝", "干贝", "瑶柱", "scallop", "鱿鱼", "墨鱼", "章鱼", "squid", "octopus", "鲍鱼", "abalone")
        ),
        listOf("牛奶", "牛乳", "奶制品", "乳制品", "乳品", "dairy", "milk") to listOf(
            listOf("奶酪", "芝士", "起司", "cheese", "parmesan", "mozzarella", "cheddar"),
            listOf("奶油", "淡奶油", "cream"),
            listOf("黄油", "牛油", "butter", "ghee"),
            listOf("酸奶", "优格", "yogurt", "yoghurt"),
            listOf("奶粉", "炼乳", "乳清", "乳糖", "whey", "lactose", "condensed milk")
        ),
        listOf("麸质", "面筋", "小麦", "gluten", "wheat") to listOf(
            listOf("面粉", "flour"),
            listOf("面条", "挂面", "乌冬", "意面", "noodle", "noodles", "pasta", "udon"),
            listOf("面包", "面包糠", "bread", "breadcrumbs"),
            listOf("大麦", "黑麦", "麦芽", "barley", "rye", "malt")
        ),
        listOf("鸡蛋", "egg", "eggs") to listOf(
            listOf("蛋黄", "蛋白", "蛋清", "蛋黄酱", "沙拉酱", "egg yolk", "egg white", "mayonnaise")
        ),
        listOf("大豆", "黄豆", "soy", "soya", "soybean") to listOf(
            listOf("豆腐", "豆浆", "豆皮", "腐竹", "酱油", "生抽", "老抽", "豆瓣酱", "tofu", "soy sauce", "miso")
        ),
        listOf("芝麻", "sesame") to listOf(
            listOf("芝麻油", "麻油", "香油", "芝麻酱", "tahini", "sesame oil")
        ),
        listOf("坚果", "tree nut", "tree nuts", "nuts") to listOf(
            listOf("核桃", "walnut", "walnuts"),
            listOf("杏仁", "巴旦木", "almond", "almonds"),
            listOf("腰果", "cashew", "cashews"),
            listOf("榛子", "hazelnut", "hazelnuts"),
            listOf("开心果", "pistachio", "pistachios"),
            listOf("碧根果", "山核桃", "pecan", "pecans")
        ),
        listOf("香菜", "芫荽", "cilantro", "coriander") to emptyList()
    )

    private val benignIdioms = listOf("鱼香", "魚香")

    private fun expandTerms(terms: List<String>): Set<String> {
        val out = linkedSetOf<String>()
        for (raw in terms) {
            val t = raw.trim().lowercase()
            if (t.isEmpty()) continue
            out += t
            for ((group, subGroups) in aliasGroups) {
                val normGroup = group.map { it.lowercase() }
                if (t in normGroup) {
                    out.addAll(normGroup)
                    subGroups.forEach { sg -> out.addAll(sg.map { it.lowercase() }) }
                } else {
                    for (sg in subGroups) {
                        val normSg = sg.map { it.lowercase() }
                        if (t in normSg) {
                            out.addAll(normSg)
                            if (group.first() == "花生") {
                                out.addAll(normGroup)
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun buildMatcher(terms: List<String>): Regex? {
        val expanded = expandTerms(terms).sortedByDescending { it.length }
        if (expanded.isEmpty()) return null
        val patterns = expanded.map { term ->
            val hasCjk = term.any { ch -> ch.code in 0x3400..0x9FFF }
            if (hasCjk) {
                Regex.escape(term.replace(" ", ""))
            } else {
                val words = term.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
                "(?<![a-z0-9])$words(?![a-z0-9])"
            }
        }
        return Regex(patterns.joinToString("|"), RegexOption.IGNORE_CASE)
    }

    private fun containsBlocked(text: String, regex: Regex?): Boolean {
        if (regex == null || text.isBlank()) return false
        var scrubbed = text
        for (idiom in benignIdioms) {
            scrubbed = scrubbed.replace(idiom, "")
        }
        return regex.containsMatchIn(scrubbed.lowercase())
    }

    private fun cleanIngredientKey(raw: String): String {
        val first = raw.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
        return first.replace(Regex("[0-9０-９]+.*$"), "").trim().lowercase().ifEmpty { raw.trim().lowercase() }
    }

    fun filterAndScore(
        recipes: List<Recipe>,
        profile: UserProfile,
        availableIngredients: List<IngredientInput>? = null
    ): List<Recipe> {
        val regex = buildMatcher(profile.allergens + profile.excludedFoods)
        val normalized = RecipeNormalizer.normalizeRecipes(recipes)

        return normalized.mapNotNull { recipe ->
            val fields = buildList {
                add(recipe.title)
                add(recipe.summary)
                addAll(recipe.matchedIngredients)
                addAll(recipe.missingIngredients)
                recipe.substitutions.forEach { add(it.missing) }
                recipe.steps.forEach { step ->
                    add(step.title)
                    add(step.instruction)
                    add(step.tip)
                }
            }
            if (fields.any { containsBlocked(it, regex) }) {
                return@mapNotNull null
            }
            val safeSubs = recipe.substitutions.filterNot { sub ->
                containsBlocked(sub.substitute, regex) || containsBlocked(sub.note, regex)
            }

            val matchedKeys = recipe.matchedIngredients.map(::cleanIngredientKey).filter { it.isNotEmpty() }.toMutableSet()
            val missingKeys = recipe.missingIngredients.map(::cleanIngredientKey).filter { it.isNotEmpty() }.toMutableSet()
            missingKeys.removeAll(matchedKeys)

            if (!availableIngredients.isNullOrEmpty()) {
                val availKeys = availableIngredients.map { cleanIngredientKey(it.name) }.filter { it.isNotEmpty() }
                if (availKeys.isNotEmpty()) {
                    val verified = matchedKeys.filter { mk -> availKeys.any { ak -> mk.contains(ak) || ak.contains(mk) } }.toSet()
                    val unverified = matchedKeys - verified
                    matchedKeys.clear()
                    matchedKeys.addAll(verified)
                    missingKeys.addAll(unverified)
                }
            }

            val total = matchedKeys.size + missingKeys.size
            val score = if (total == 0) 0 else ((matchedKeys.size.toDouble() / total) * 100.0).roundToInt()
            recipe.copy(substitutions = safeSubs, matchPercent = score)
        }.sortedByDescending { it.matchPercent }.take(3)
    }
}
