package com.lingchu.aichef

import com.lingchu.aichef.data.ChatMessage
import com.lingchu.aichef.data.ChefChatSession
import com.lingchu.aichef.data.ChefSessionMutations
import com.lingchu.aichef.data.ConnectionConfig
import com.lingchu.aichef.data.ConnectionMode
import com.lingchu.aichef.data.CookedDishMutations
import com.lingchu.aichef.data.CookedDishRecord
import com.lingchu.aichef.data.EndpointValidator
import com.lingchu.aichef.data.IngredientInput
import com.lingchu.aichef.data.KbRecipe
import com.lingchu.aichef.data.LikedDishMutations
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.MealComboMutations
import com.lingchu.aichef.data.ProfileMutations
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeFavoritesMutations
import com.lingchu.aichef.data.RecipeNormalizer
import com.lingchu.aichef.data.RecipeRagEngine
import com.lingchu.aichef.data.primaryTotal
import com.lingchu.aichef.data.RecipeStep
import com.lingchu.aichef.data.RecommendResponse
import com.lingchu.aichef.data.ResponsesProtocolParser
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.ShoppingListMutations
import com.lingchu.aichef.data.StreamEvent
import com.lingchu.aichef.data.Substitution
import com.lingchu.aichef.data.TasteProfileAnalyzer
import com.lingchu.aichef.data.UserProfile
import com.lingchu.aichef.ui.ConnectionConfigDraft
import com.lingchu.aichef.ui.StepTimerLogic
import com.lingchu.aichef.ui.StepTimerState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LingChuCoreUnitTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun parseRecommendResponseDto() {
        val raw = """
            {
              "recipes": [
                {
                  "id": "r1",
                  "title": "番茄炒蛋",
                  "summary": "经典家常菜",
                  "cook_minutes": 10,
                  "difficulty": "简单",
                  "equipment_used": ["炒锅"],
                  "calories_kcal": 260,
                  "match_percent": 100,
                  "matched_ingredients": ["鸡蛋", "西红柿"],
                  "missing_ingredients": ["小葱"],
                  "substitutions": [
                    {"missing": "小葱", "substitute": "蒜苗", "note": "增香"}
                  ],
                  "steps": [
                    {"id": 1, "title": "滑炒", "instruction": "炒蛋", "tip": "快炒", "timer_seconds": 45}
                  ]
                }
              ],
              "request_id": "req123"
            }
        """.trimIndent()
        val parsed = json.decodeFromString<RecommendResponse>(raw)
        assertEquals(1, parsed.recipes.size)
        assertEquals(45, parsed.recipes[0].steps[0].timerSeconds)
    }

    @Test
    fun extractResponsesTextSkipsReasoningAndRejectsInvalidTypes() {
        val raw = """
            {
              "output": [
                {"type": "reasoning", "summary": []},
                {"type": "message", "content": [{"type": "output_text", "text": "{\"items\":[]}"}]}
              ]
            }
        """.trimIndent()
        assertEquals("{\"items\":[]}", ResponsesProtocolParser.extractOutputText(raw))

        // 非字符串 text 原语应严格报错而非误读为数字字符串
        val badType = """
            {"output": [{"type": "message", "content": [{"type": "output_text", "text": 12345}]}]}
        """.trimIndent()
        assertThrows(IllegalStateException::class.java) {
            ResponsesProtocolParser.extractOutputText(badType)
        }
    }

    @Test
    fun parseResponsesStreamEventsHandlesDeltaDoneAndIncomplete() {
        val delta = ResponsesProtocolParser.parseStreamEvent(
            "response.output_text.delta",
            """{"type":"response.output_text.delta","delta":"先炒蛋"}"""
        )
        assertTrue(delta is StreamEvent.Delta && delta.text == "先炒蛋")

        val done = ResponsesProtocolParser.parseStreamEvent(
            "response.completed",
            """{"type":"response.completed"}"""
        )
        assertTrue(done is StreamEvent.Done)

        val incomplete = ResponsesProtocolParser.parseStreamEvent(
            "response.incomplete",
            """{"type":"response.incomplete"}"""
        )
        assertTrue(incomplete is StreamEvent.Error)

        // Chat Completions SSE 兼容与 [DONE]
        val chatDelta = ResponsesProtocolParser.parseStreamEvent(
            null,
            """{"choices":[{"delta":{"content":"热锅凉油"}}]}"""
        )
        assertTrue(chatDelta is StreamEvent.Delta && chatDelta.text == "热锅凉油")
        assertTrue(ResponsesProtocolParser.parseStreamEvent(null, "[DONE]") is StreamEvent.Done)

        // 自动补全 /v1 与剥离后缀
        val bare = ResponsesProtocolParser.normalizeDirectEndpoint("https://api.deepseek.com", "deepseek-chat")
        assertEquals("https://api.deepseek.com/v1", bare.baseUrl.toString())
        val fullChat = ResponsesProtocolParser.normalizeDirectEndpoint("https://example.com/v1/chat/completions", "gpt-4o")
        assertEquals("https://example.com/v1", fullChat.baseUrl.toString())
        assertTrue(fullChat.explicitEndpoint)
        assertEquals("{\"items\":[]}", ResponsesProtocolParser.unwrapJsonText("```json\n{\"items\":[]}\n```"))
    }

    @Test
    fun safetyFilterWordBoundariesAndAliases() {
        val profile = UserProfile(
            allergens = listOf("egg", "shellfish"),
            excludedFoods = listOf("鱼", "香菜")
        )
        val eggplantDish = Recipe(
            id = "ok_eggplant",
            title = "鱼香茄子 (Braised Eggplant)",
            summary = "酸甜微辣下饭素菜",
            cookMinutes = 15,
            difficulty = "简单",
            matchedIngredients = listOf("茄子 2根"),
            missingIngredients = listOf("蒜末", "红椒"),
            substitutions = listOf(
                Substitution("红椒", "香菜", "应剔除"),
                Substitution("红椒", "青椒", "安全替代"),
                Substitution("蒜末", "葱花", "调味不补买")
            ),
            steps = listOf(RecipeStep(1, "烧茄子", "下茄子翻炒", "", 90))
        )
        val shrimpDish = Recipe(
            id = "bad_shrimp",
            title = "清炒虾仁",
            summary = "鲜嫩",
            cookMinutes = 8,
            difficulty = "简单",
            matchedIngredients = listOf("虾仁"),
            steps = listOf(RecipeStep(1, "快炒", "炒虾仁", "", 60))
        )
        val out = SafetyFilter.filterAndScore(
            listOf(eggplantDish, shrimpDish),
            profile,
            availableIngredients = listOf(IngredientInput("茄子", "2根"))
        )
        assertEquals(1, out.size)
        assertEquals("ok_eggplant", out[0].id)
        assertEquals(50, out[0].matchPercent)
        assertEquals(listOf("红椒"), out[0].missingIngredients)
        assertEquals(listOf("青椒"), out[0].substitutions.map { it.substitute })
    }

    @Test
    fun endpointValidatorEnforcesHttpsAndPrivateSubnets() {
        assertEquals("http://127.0.0.1:18790/", EndpointValidator.parseAndValidateLocalBackend("http://127.0.0.1:18790").toString())
        assertEquals("http://192.168.31.8:18790/", EndpointValidator.parseAndValidateLocalBackend("http://192.168.31.8:18790").toString())
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateLocalBackend("http://example.com:18790")
        }
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateLocalBackend("http://192.168.31.8:18790", debug = false)
        }
        assertEquals("http://127.0.0.1:18790/", EndpointValidator.parseAndValidateLocalBackend(
            "http://127.0.0.1:18790", debug = false).toString())
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateDirectApi("http://192.168.31.8:18790")
        }
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateDirectApi("http://api.openai.com/v1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            EndpointValidator.parseAndValidateDirectApi("https://user:pass@api.openai.com/v1")
        }
    }

    @Test
    fun recipeNormalizerDeduplicatesIdsAndSequentialProfileMutationsKeepAllergens() {
        val dup1 = Recipe(
            id = "same",
            title = "菜1",
            summary = "",
            cookMinutes = 10,
            difficulty = "简单",
            steps = listOf(
                RecipeStep(1, "A", "步骤A", "", -5),
                RecipeStep(1, "B", "步骤B", "", 30)
            )
        )
        val dup2 = dup1.copy(title = "菜2")
        val norm = RecipeNormalizer.normalizeRecipes(listOf(dup1, dup2))
        assertEquals(2, norm.size)
        assertTrue(norm[0].id != norm[1].id)
        assertTrue(norm[0].steps[0].id != norm[0].steps[1].id)
        assertEquals(null, norm[0].steps[0].timerSeconds)
        assertEquals(30, norm[0].steps[1].timerSeconds)

        // 连续勾选两个过敏原 + 忽略大小写去重
        var allergens = emptyList<String>()
        allergens = ProfileMutations.toggleCaseInsensitive(allergens, "花生")
        allergens = ProfileMutations.toggleCaseInsensitive(allergens, "牛奶")
        allergens = ProfileMutations.addCaseInsensitive(allergens, "milk")
        allergens = ProfileMutations.addCaseInsensitive(allergens, "MILK")
        assertEquals(listOf("花生", "牛奶", "milk"), allergens)

        val cfg = ConnectionConfig(lanToken = "tok_secret_1", directApiKey = "sk_secret_2")
        assertFalse(cfg.toString().contains("tok_secret_1"))
        assertFalse(cfg.toString().contains("sk_secret_2"))
    }

    @Test
    fun favoritesShoppingListShowcaseAndChefSessionsWorkDeterministically() {
        val tomatoEgg = Recipe(
            id = "recipe_1",
            title = "番茄炒蛋",
            summary = "经典家常快手菜",
            cookMinutes = 10,
            difficulty = "简单",
            matchedIngredients = listOf("鸡蛋", "西红柿"),
            missingIngredients = listOf("葱花", "白糖"),
            steps = listOf(RecipeStep(1, "炒蛋", "滑炒鸡蛋盛出", "", 45))
        )
        val beefStew = tomatoEgg.copy(id = "recipe_1", title = "番茄炖牛腩", missingIngredients = listOf("牛腩", "葱花"))

        // 1. 收藏按标题规范键去重，不会因不同会话同为 recipe_1 冲突
        var favs = RecipeFavoritesMutations.toggleFavorite(emptyList(), tomatoEgg)
        favs = RecipeFavoritesMutations.toggleFavorite(favs, beefStew)
        assertEquals(2, favs.size)
        assertTrue(RecipeFavoritesMutations.isFavorite(favs, tomatoEgg))
        assertTrue(RecipeFavoritesMutations.isFavorite(favs, beefStew))
        val conflicts = RecipeFavoritesMutations.findConflictingRestrictions(
            tomatoEgg,
            UserProfile(allergens = listOf("鸡蛋"))
        )
        assertEquals(listOf("鸡蛋"), conflicts)

        // 2. 买菜清单去重合并来源菜谱、已购下沉与分享文本排版
        val (cart1, added1) = ShoppingListMutations.mergeItems(emptyList(), tomatoEgg.missingIngredients, tomatoEgg.title)
        assertEquals(2, added1)
        val (cart2, added2) = ShoppingListMutations.mergeItems(cart1, beefStew.missingIngredients, beefStew.title)
        assertEquals(1, added2) // 葱花已存在，仅新增牛腩并合并来源菜谱
        val scallion = cart2.first { it.name == "葱花" }
        assertEquals(listOf("番茄炒蛋", "番茄炖牛腩"), scallion.sourceRecipes)
        val cart3 = ShoppingListMutations.toggleChecked(cart2, scallion.id)
        assertTrue(cart3.last().checked) // 已购下沉到底部
        val shareText = ShoppingListMutations.formatForShare(cart3)
        assertTrue(shareText.contains("【灵厨买菜清单】待买 2 项"))
        assertTrue(shareText.contains("已备齐 1 项：葱花"))

        // 3. 做菜多会话按菜谱隔离与最近时间排序
        val s1 = ChefChatSession(
            id = "s1",
            title = "番茄炒蛋",
            recipeTitle = "番茄炒蛋",
            updatedAtMs = 1000L,
            messages = listOf(ChatMessage("m1", "user", "鸡蛋怎么更嫩？"))
        )
        val s2 = ChefChatSession(
            id = "s2",
            title = "番茄炖牛腩",
            recipeTitle = "番茄炖牛腩",
            updatedAtMs = 2000L,
            messages = listOf(ChatMessage("m2", "user", "炖多久软烂？"))
        )
        val sessions = ChefSessionMutations.upsertSession(ChefSessionMutations.upsertSession(emptyList(), s1), s2)
        assertEquals("s2", sessions.first().id)
        assertEquals("s1", ChefSessionMutations.findSessionForRecipe(sessions, "番茄炒蛋")?.id)

        // 4. 作品展柜评分钳位与倒序排列
        val dish = CookedDishRecord(
            id = "d1",
            recipeTitle = "番茄炒蛋",
            recipeSnapshot = tomatoEgg,
            rating = 9,
            note = "  少放糖更好吃  ",
            cookedAtMs = 3000L,
            chatSessionId = "s1"
        )
        val gallery = CookedDishMutations.addRecord(emptyList(), dish)
        assertEquals(1, gallery.size)
        assertEquals(5, gallery[0].rating)
        assertEquals("少放糖更好吃", gallery[0].note)
    }

    @Test
    fun heatResolutionTimerSanitizationAndMealComboSummaryWork() {
        val raw = Recipe(
            id = "r_heat",
            title = "蒜蓉炒时蔬",
            summary = "脆嫩爽口",
            cookMinutes = 8,
            difficulty = "简单",
            caloriesKcal = 180,
            missingIngredients = listOf("蒜瓣", "盐"),
            steps = listOf(
                RecipeStep(id = 1, title = "洗切备菜", instruction = "青菜洗净沥干，大蒜切末", tip = "沥干防溅油", timerSeconds = 300),
                RecipeStep(id = 2, title = "热油爆香", instruction = "中火下蒜末爆香出味", tip = "微黄即止", timerSeconds = 180),
                RecipeStep(id = 3, title = "大火快炒", heat = "大火", instruction = "下青菜大火快炒至断生", tip = "锅边淋少许清水", timerSeconds = 600)
            )
        )
        val normalized = RecipeNormalizer.normalizeRecipes(listOf(raw)).first()
        // 备菜步骤自动识别为无需开火且去除无意义 300 秒计时
        assertEquals("无需开火", normalized.steps[0].heat)
        assertNull(normalized.steps[0].timerSeconds)
        // 爆香步骤提取中火并把离谱 180s 压缩至 30s
        assertEquals("中火", normalized.steps[1].heat)
        assertEquals(30, normalized.steps[1].timerSeconds)
        // 快炒步骤保留大火并把离谱 600s 压回真实范围
        assertEquals("大火", normalized.steps[2].heat)
        assertTrue((normalized.steps[2].timerSeconds ?: 999) <= 240)
        // 整菜火候节奏跳过无需开火
        assertEquals(listOf("中火", "大火"), RecipeNormalizer.summarizeHeatFlow(normalized))

        // 餐桌组合汇总耗时、热量与去重缺料
        val soup = Recipe(
            id = "r_soup",
            title = "紫菜蛋花汤",
            summary = "3分钟快手汤",
            cookMinutes = 5,
            difficulty = "简单",
            caloriesKcal = 120,
            missingIngredients = listOf("盐", "紫菜"),
            steps = listOf(RecipeStep(id = 1, title = "烧水下料", heat = "大火", instruction = "水开下紫菜淋蛋液", timerSeconds = 90))
        )
        val combo = MealComboMutations.toggleRecipe(MealComboMutations.toggleRecipe(emptyList(), normalized), soup)
        assertEquals(2, combo.size)
        assertEquals(13, MealComboMutations.totalCookMinutes(combo))
        assertEquals(300, MealComboMutations.totalCalories(combo))
        // 历史菜谱的蒜瓣和盐都不进入整桌缺料采购清单
        assertEquals(listOf("紫菜"), MealComboMutations.mergedMissingIngredients(combo))
    }

    @Test
    fun defaultPantryStaplesAreMovedToNeededNotMissing() {
        val spicyCabbage = Recipe(
            id = "r_staple",
            title = "炝炒包菜",
            summary = "脆爽下饭",
            cookMinutes = 8,
            difficulty = "简单",
            matchedIngredients = listOf("包菜 半颗"),
            missingIngredients = listOf("食用油 2勺", "干辣椒 3个", "盐 少许", "蒜瓣 3粒"),
            substitutions = listOf(
                Substitution(missing = "干辣椒", substitute = "花椒", note = "增香")
            ),
            steps = listOf(RecipeStep(1, "爆香快炒", "中大火爆香干辣椒后炒包菜", "脆嫩出锅", 60, heat = "中大火"))
        )
        val filtered = SafetyFilter.filterAndScore(
            recipes = listOf(spicyCabbage),
            profile = UserProfile(),
            availableIngredients = listOf(IngredientInput("包菜"))
        )
        assertEquals(1, filtered.size)
        val out = filtered.first()
        assertTrue(out.missingIngredients.isEmpty())
        assertEquals(100, out.matchPercent)
        assertEquals(1, out.primaryTotal)
        assertTrue("蒜瓣 3粒" in out.matchedIngredients)
        assertTrue(out.matchedIngredients.any { it.contains("食用油") })
        assertTrue(out.matchedIngredients.any { it.contains("干辣椒") })
        assertTrue(out.matchedIngredients.any { it.contains("盐") })
        assertTrue(out.substitutions.isEmpty())

        // 若用户显式忌口干辣椒，过敏/忌口红线仍优先拦截
        val blocked = SafetyFilter.filterAndScore(
            recipes = listOf(spicyCabbage),
            profile = UserProfile(excludedFoods = listOf("干辣椒")),
            availableIngredients = listOf(IngredientInput("包菜"))
        )
        assertTrue(blocked.isEmpty())
    }

    @Test
    fun ragCoverageAndTastePreferenceWork() {
        val kb = listOf(
            KbRecipe(
                id = "k1",
                title = "番茄炒蛋",
                category = "素菜",
                ingredients = listOf("番茄", "鸡蛋"),
                flavors = listOf("酸甜", "咸鲜"),
                methods = listOf("快炒"),
                stepsBrief = "炒蛋后炒番茄合炒"
            ),
            KbRecipe(
                id = "k2",
                title = "农家小炒肉",
                category = "荤菜",
                ingredients = listOf("青椒", "五花肉"),
                flavors = listOf("香辣"),
                methods = listOf("快炒"),
                stepsBrief = "煸炒五花肉下青椒"
            ),
            KbRecipe(
                id = "k3",
                title = "番茄炖牛腩",
                category = "荤菜",
                ingredients = listOf("番茄", "牛腩"),
                flavors = listOf("酸甜"),
                methods = listOf("焖炖"),
                stepsBrief = "牛腩焯水后与番茄慢炖"
            ),
            KbRecipe(
                id = "k4",
                title = "花生焖猪蹄",
                category = "荤菜",
                ingredients = listOf("花生", "猪蹄"),
                flavors = listOf("五香"),
                methods = listOf("焖炖"),
                stepsBrief = "花生与猪蹄同焖"
            )
        )
        val engine = RecipeRagEngine(kb)

        // 1. 爱吃口味画像汇总：手动记「糖醋排骨」「番茄鱼」形成酸甜偏好
        val manual = LikedDishMutations.addManualLike(emptyList(), "糖醋排骨", listOf("酸甜"), listOf("焖炖"))
        val tasteSummary = TasteProfileAnalyzer.summarize(emptyList(), manual)
        assertEquals("酸甜", tasteSummary.topFlavors.first().first)

        // 2. 同等主料匹配度下按口味排序，排除过敏项。
        val hits = engine.retrieveForRecommend(
            ingredients = listOf(IngredientInput("番茄"), IngredientInput("青椒")),
            profile = UserProfile(allergens = listOf("花生")),
            comboMode = MealComboMode.SINGLE,
            tasteSummary = tasteSummary
        )
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.none { it.recipe.title.contains("花生") })
        assertTrue(hits.all { it.matchedIngredients.size == 1 && it.missingCoreIngredients.size == 1 })
        // 因用户偏爱「酸甜 + 焖炖」，「番茄炖牛腩」在同为缺 1 样的候选中排在最前
        assertEquals("番茄炖牛腩", hits.first().recipe.title)
        assertEquals(listOf("牛腩"), hits.first().missingCoreIngredients)

        // 3. 主厨问答 RAG 检索
        val chefHits = engine.retrieveForChefAsk("番茄炒蛋鸡蛋怎么炒更嫩", "番茄炒蛋", UserProfile())
        assertEquals("番茄炒蛋", chefHits.first().title)
    }

    @Test
    fun securityAuditRegressionsAllergenAndRagAndStream() {
        // 1. 耗油异写不得绕过海鲜过敏原；全角英文与酪蛋白均应被拦截
        val seafoodProfile = UserProfile(allergens = listOf("海鲜"))
        val oysterTypoDish = Recipe(
            id = "oyster_typo",
            title = "白灼生菜",
            summary = "清爽脆嫩",
            cookMinutes = 6,
            difficulty = "简单",
            matchedIngredients = listOf("生菜"),
            missingIngredients = listOf("耗油 1勺"),
            steps = listOf(RecipeStep(1, "淋汁", "浇上耗油即可", heat = "无需开火"))
        )
        assertFalse(SafetyFilter.isRecipeSafeForProfile(oysterTypoDish, seafoodProfile))
        assertTrue(SafetyFilter.filterAndScore(listOf(oysterTypoDish), seafoodProfile).isEmpty())

        val dairyAndPeanutProfile = UserProfile(allergens = listOf("牛奶", "花生"))
        val caseinDish = Recipe(
            id = "casein",
            title = "蛋白奶昔",
            summary = "含酪蛋白与ｐｅａｎｕｔ碎",
            cookMinutes = 5,
            difficulty = "简单",
            matchedIngredients = listOf("温水"),
            steps = listOf(RecipeStep(1, "冲泡", "搅匀饮用", heat = "无需开火"))
        )
        assertFalse(SafetyFilter.isRecipeSafeForProfile(caseinDish, dairyAndPeanutProfile))

        // 2. 用户显式忌口「鱼香茄子」时，不得因“鱼香”惯用语豁免而漏拦
        val explicitExcludeYuxiang = UserProfile(excludedFoods = listOf("鱼香茄子"))
        val yuxiangEggplant = Recipe(
            id = "yx1",
            title = "鱼香茄子",
            summary = "素炒下饭",
            cookMinutes = 12,
            difficulty = "简单",
            matchedIngredients = listOf("茄子"),
            steps = listOf(RecipeStep(1, "翻炒", "大火炒匀", heat = "大火"))
        )
        assertFalse(SafetyFilter.isRecipeSafeForProfile(yuxiangEggplant, explicitExcludeYuxiang))
        // 但仅海鲜过敏时，不含真鱼的素鱼香茄子仍应放行
        assertTrue(SafetyFilter.isRecipeSafeForProfile(yuxiangEggplant, seafoodProfile))

        // 3. 缺三种仍可展示，配比里的花生油仍须排除。
        val engine = RecipeRagEngine(
            listOf(
                KbRecipe(
                    id = "hidden_peanut",
                    title = "清炒土豆丝",
                    category = "素菜",
                    ingredients = listOf("土豆"),
                    quantities = "土豆 200g、花生油 15ml",
                    stepsBrief = "快炒出锅"
                ),
                KbRecipe(
                    id = "miss3",
                    title = "杂蔬炖锅",
                    category = "荤菜",
                    ingredients = listOf("土豆", "牛肉", "胡萝卜", "洋葱"),
                    stepsBrief = "炖煮"
                )
            )
        )
        val peanutSafeHits = engine.retrieveForRecommend(
            ingredients = listOf(IngredientInput("土豆")),
            profile = UserProfile(allergens = listOf("花生")),
            comboMode = MealComboMode.SINGLE
        )
        assertEquals("miss3", peanutSafeHits.single().recipe.id)
        assertEquals(listOf("牛肉", "胡萝卜", "洋葱"), peanutSafeHits.single().missingCoreIngredients)

        // 4. 流式解析：支持 finish_reason=stop / length / content_filter
        val stopEv = ResponsesProtocolParser.parseStreamEvent(
            null,
            """{"choices":[{"delta":{},"finish_reason":"stop"}]}"""
        )
        assertTrue(stopEv is StreamEvent.Done)
        val filterEv = ResponsesProtocolParser.parseStreamEvent(
            null,
            """{"choices":[{"delta":{},"finish_reason":"content_filter"}]}"""
        )
        assertTrue(filterEv is StreamEvent.Error)
    }

    @Test
    fun stepTimerLogicPreservesSubSecondPrecisionAndDraftRedactsSecrets() {
        // 1. 60 秒计时跑过 800ms 后暂停：剩余毫秒 59200ms，向上取整仍显示 60s，续跑时不再回弹为 60000ms
        val initial = StepTimerState(totalSeconds = 60, remainingSeconds = 60, running = true)
        val deadline = 100_000L + 60_000L
        val paused = StepTimerLogic.pauseState(initial, deadlineMs = deadline, nowMs = 100_800L)
        assertFalse(paused.running)
        assertFalse(paused.finished)
        assertEquals(59_200L, paused.remainingMillis)
        assertEquals(60, paused.remainingSeconds)
        assertEquals(59_200L, StepTimerLogic.startMillis(paused, 60))

        // 2. 运行中微调 +15s，基于当前实时毫秒数增加而非丢失亚秒精度
        val runningAfterResume = paused.copy(running = true)
        val adjusted = StepTimerLogic.adjustState(
            current = runningAfterResume,
            deadlineMs = 200_000L + 59_200L,
            nowMs = 200_000L,
            deltaSeconds = 15
        )
        assertEquals(74_200L, adjusted.remainingMillis)
        assertEquals(75, adjusted.remainingSeconds)
        assertEquals(75, adjusted.totalSeconds)

        // 3. 到点暂停触发 finished
        val finished = StepTimerLogic.pauseState(runningAfterResume, deadlineMs = 200_000L, nowMs = 200_050L)
        assertTrue(finished.finished)
        assertEquals(0, finished.remainingSeconds)
        assertEquals(0L, finished.remainingMillis)

        // 4. ConnectionConfigDraft 不泄露密钥且字段完整映射
        val draft = ConnectionConfigDraft(
            initialized = true,
            dirty = true,
            mode = ConnectionMode.DIRECT_API,
            backendUrl = "http://127.0.0.1:18790",
            lanToken = "lan_secret_token_abc",
            directBaseUrl = "https://api.example.com/v1",
            directApiKey = "sk-live-secret-xyz",
            directModel = "gpt-6.2-sol"
        )
        val printed = draft.toString()
        assertFalse(printed.contains("lan_secret_token_abc"))
        assertFalse(printed.contains("sk-live-secret-xyz"))
        val converted = draft.toConnectionConfig()
        assertEquals(ConnectionMode.DIRECT_API, converted.mode)
        assertEquals("https://api.example.com/v1", converted.directBaseUrl)
        assertEquals("sk-live-secret-xyz", converted.directApiKey)
    }

    @Test
    fun cookedInventoryMutationsAndFourTabNavigationWorkAsExpected() {
        val recipe = Recipe(
            id = "r_tomato_egg",
            title = "番茄炒蛋",
            summary = "家常快手菜",
            cookMinutes = 10,
            difficulty = "简单",
            matchedIngredients = listOf("西红柿 2个", "鸡蛋 3个", "盐 少许", "食用油 1勺"),
            missingIngredients = listOf("小葱 1根"),
            steps = listOf(RecipeStep(1, "翻炒出锅", "大火翻炒至出汁", "", 90, heat = "大火"))
        )
        val basket = listOf(
            com.lingchu.aichef.ui.EditableIngredient(id = "i1", name = "番茄"),
            com.lingchu.aichef.ui.EditableIngredient(id = "i2", name = "鸡蛋"),
            com.lingchu.aichef.ui.EditableIngredient(id = "i3", name = "土豆"),
            com.lingchu.aichef.ui.EditableIngredient(id = "i4", name = "盐")
        )
        val used = com.lingchu.aichef.ui.CookedInventoryMutations.findUsedBasketIngredients(recipe, basket)
        // 同义词番茄/西红柿准确识别，未使用的土豆与常备调料盐均不会被勾选移出
        assertEquals(listOf("番茄", "鸡蛋"), used.map { it.name })
        // 统一四栏贴底导航：食材 / 做菜 / 买菜 / 我的
        assertEquals(
            listOf("食材", "做菜", "买菜", "我的"),
            com.lingchu.aichef.ui.AppTab.entries.map { it.label }
        )
    }
}
