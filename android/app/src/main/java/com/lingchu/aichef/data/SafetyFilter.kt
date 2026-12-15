package com.lingchu.aichef.data

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.roundToInt

object SafetyFilter {
    private val aliasGroups: List<Pair<List<String>, List<List<String>>>> = listOf(
        listOf("花生", "落花生", "peanut", "peanuts", "groundnut", "arachis") to listOf(
            listOf("花生油", "花生酱", "花生粉", "花生米", "peanut oil", "peanut butter")
        ),
        listOf("海鲜", "海产", "水产", "seafood") to listOf(
            listOf("鱼", "魚", "鱼露", "魚露", "鱼丸", "fish", "fish sauce", "anchovy", "anchovies", "salmon", "tuna", "cod", "三文鱼", "金枪鱼", "鲈鱼", "带鱼", "鳕鱼"),
            listOf("甲壳类", "贝类", "贝", "貝", "shellfish", "crustacean", "mollusk", "mollusc", "蛤", "花甲", "clam", "clams", "mussel", "mussels", "虾", "蝦", "虾仁", "虾皮", "虾酱", "shrimp", "shrimps", "prawn", "prawns", "lobster", "lobsters", "蟹", "蟹肉", "crab", "crabs", "牡蛎", "生蚝", "蚝油", "蠔油", "耗油", "oyster", "oysters", "oyster sauce", "扇贝", "干贝", "瑶柱", "scallop", "scallops", "鱿鱼", "乌贼", "墨鱼", "章鱼", "squid", "calamari", "octopus", "鲍鱼", "abalone")
        ),
        listOf("牛奶", "牛乳", "奶制品", "乳制品", "乳製品", "乳品", "乳蛋白", "dairy", "milk", "cow's milk") to listOf(
            listOf("奶酪", "芝士", "起司", "cheese", "parmesan", "mozzarella", "cheddar"),
            listOf("奶油", "鮮奶油", "淡奶油", "cream"),
            listOf("黄油", "牛油", "黃油", "butter", "ghee"),
            listOf("酸奶", "优格", "yogurt", "yoghurt"),
            listOf("酪蛋白", "casein", "caseinate"),
            listOf("奶粉", "炼乳", "乳清", "乳糖", "奶精", "whey", "lactose", "milk powder", "condensed milk")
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

    /** 家常厨房默认已拥有的基础油盐酱醋与耐储存干香料（仅归入所需用料，不计入缺少清单） */
    private val defaultPantryStaples = setOf(
        "油", "食用油", "植物油", "菜籽油", "玉米油", "葵花籽油", "调和油", "色拉油", "大豆油", "橄榄油", "猪油",
        "盐", "食盐", "细盐", "海盐",
        "糖", "白糖", "白砂糖", "冰糖", "红糖",
        "生抽", "老抽", "酱油", "味极鲜",
        "醋", "米醋", "陈醋", "白醋", "香醋",
        "料酒", "黄酒", "花雕酒",
        "鸡精", "味精", "蚝油", "耗油",
        "淀粉", "玉米淀粉", "生粉", "红薯淀粉", "土豆淀粉", "水淀粉",
        "干辣椒", "辣椒干", "辣椒粉", "辣椒面", "干红辣椒", "红干椒", "辣椒段", "辣椒油",
        "花椒", "花椒粒", "花椒粉", "麻椒", "青花椒",
        "八角", "大料", "桂皮", "香叶", "小茴香", "草果",
        "孜然", "孜然粉", "孜然粒", "五香粉", "十三香",
        "胡椒粉", "白胡椒粉", "黑胡椒粉", "黑胡椒", "白胡椒",
        "豆瓣酱", "郫县豆瓣酱", "黄豆酱", "甜面酱", "辣酱",
        "水", "清水", "温水", "开水", "热水", "凉白开",
        "oil", "cooking oil", "vegetable oil", "salt", "sugar", "soy sauce", "vinegar",
        "dried chili", "chili flakes", "sichuan pepper", "pepper", "starch", "water"
    )

    fun isDefaultPantryStaple(raw: String): Boolean {
        val key = cleanIngredientKey(raw)
        if (key.isEmpty()) return false
        return key in defaultPantryStaples
    }

    private fun normalizeText(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC).trim().lowercase()

    private fun expandTerms(terms: List<String>): Set<String> {
        val out = linkedSetOf<String>()
        for (raw in terms) {
            val t = normalizeText(raw)
            if (t.isEmpty()) continue
            out += t
            for ((group, subGroups) in aliasGroups) {
                val normGroup = group.map(::normalizeText)
                if (t in normGroup) {
                    out.addAll(normGroup)
                    subGroups.forEach { sg -> out.addAll(sg.map(::normalizeText)) }
                } else {
                    for (sg in subGroups) {
                        val normSg = sg.map(::normalizeText)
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

    private data class CompiledMatcher(
        val regex: Regex,
        val allowBenignIdiomStrip: Boolean
    )

    private fun buildMatcher(terms: List<String>): CompiledMatcher? {
        val expanded = expandTerms(terms).sortedByDescending { it.length }
        if (expanded.isEmpty()) return null
        val userExplicitlyBlocksIdiom = terms.any { raw ->
            val norm = normalizeText(raw)
            benignIdioms.any { idiom -> norm.contains(normalizeText(idiom)) }
        }
        val patterns = expanded.map { term ->
            val hasCjk = term.any { ch -> ch.code in 0x3400..0x9FFF }
            if (hasCjk) {
                Regex.escape(term.replace(" ", ""))
            } else {
                val words = term.split(Regex("\\s+")).joinToString("\\s+") { Regex.escape(it) }
                "(?<![a-z0-9])$words(?![a-z0-9])"
            }
        }
        return CompiledMatcher(
            regex = Regex(patterns.joinToString("|"), RegexOption.IGNORE_CASE),
            allowBenignIdiomStrip = !userExplicitlyBlocksIdiom
        )
    }

    private fun containsBlocked(text: String, matcher: CompiledMatcher?): Boolean {
        if (matcher == null || text.isBlank()) return false
        var scrubbed = normalizeText(text)
        if (matcher.allowBenignIdiomStrip) {
            for (idiom in benignIdioms) {
                scrubbed = scrubbed.replace(normalizeText(idiom), "")
            }
        }
        return matcher.regex.containsMatchIn(scrubbed)
    }

    private fun cleanIngredientKey(raw: String): String {
        val normalized = normalizeText(raw)
        if (normalized.isEmpty()) return ""
        val withoutQty = normalized.replace(Regex("\\s*[0-9]+.*$"), "").trim()
        if (withoutQty in defaultPantryStaples) return withoutQty
        val first = withoutQty.split(Regex("\\s+")).firstOrNull().orEmpty()
        return first.ifEmpty { withoutQty }
    }

    /** 检查单道菜谱是否与当前用户过敏原/忌口安全兼容（用于跟做入口、餐桌组合与 RAG 复核）。 */
    fun isRecipeSafeForProfile(recipe: Recipe, profile: UserProfile): Boolean {
        val matcher = buildMatcher(profile.allergens + profile.excludedFoods) ?: return true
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
        return fields.none { containsBlocked(it, matcher) }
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
                containsBlocked(sub.substitute, regex) ||
                    containsBlocked(sub.note, regex) ||
                    isDefaultPantryStaple(sub.missing)
            }

            // 将默认常备调料（如食用油、盐、干辣椒等）自动归类到“已有/所需”，严禁留在“缺少”列表
            val promotedStaples = recipe.missingIngredients.filter { isDefaultPantryStaple(it) }
            val filteredMissing = recipe.missingIngredients.filterNot { isDefaultPantryStaple(it) }
            val existingMatchedKeys = recipe.matchedIngredients.map(::cleanIngredientKey).toHashSet()
            val mergedMatched = recipe.matchedIngredients + promotedStaples.filter {
                val k = cleanIngredientKey(it)
                k.isNotEmpty() && existingMatchedKeys.add(k)
            }

            val matchedKeys = mergedMatched.map(::cleanIngredientKey).filter { it.isNotEmpty() }.toMutableSet()
            val missingKeys = filteredMissing.map(::cleanIngredientKey).filter { it.isNotEmpty() }.toMutableSet()
            missingKeys.removeAll(matchedKeys)

            if (!availableIngredients.isNullOrEmpty()) {
                val availKeys = availableIngredients.map { cleanIngredientKey(it.name) }.filter { it.isNotEmpty() }
                if (availKeys.isNotEmpty()) {
                    val verified = matchedKeys.filter { mk ->
                        mk in defaultPantryStaples || availKeys.any { ak -> mk.contains(ak) || ak.contains(mk) }
                    }.toSet()
                    val unverified = matchedKeys - verified
                    matchedKeys.clear()
                    matchedKeys.addAll(verified)
                    missingKeys.addAll(unverified)
                }
            }

            val total = matchedKeys.size + missingKeys.size
            val score = if (total == 0) 0 else ((matchedKeys.size.toDouble() / total) * 100.0).roundToInt()
            recipe.copy(
                matchedIngredients = mergedMatched,
                missingIngredients = filteredMissing,
                substitutions = safeSubs,
                matchPercent = score
            )
        }.sortedByDescending { it.matchPercent }.take(3)
    }
}
