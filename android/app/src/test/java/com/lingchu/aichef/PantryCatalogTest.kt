package com.lingchu.aichef

import com.lingchu.aichef.data.PantryCatalog
import com.lingchu.aichef.data.PersistedIngredient
import java.io.File
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class PantryCatalogTest {
    private val assets = File("src/main/assets")

    @Test fun everyEntryHasAUniquePackagedPhotoAndUnambiguousNames() {
        val foods = PantryCatalog.foods
        val names = mutableSetOf<String>()
        val ids = mutableSetOf<String>()
        for (food in foods) {
            assertTrue(food.name, food.photo.matches(Regex("[a-z0-9-]+")))
            assertTrue(food.photo, ids.add(food.photo))
            val file = File(assets, "pantry/${food.photo}.webp")
            val header = file.inputStream().use { it.readNBytes(12) }
            assertEquals(food.name, "RIFF", String(header, 0, 4, Charsets.US_ASCII))
            assertEquals(food.name, "WEBP", String(header, 8, 4, Charsets.US_ASCII))
            for (key in listOf(food.name) + food.aliases) {
                assertTrue(key, names.add(key))
                assertEquals(key, food, PantryCatalog.photoFor(key))
            }
        }
        assertEquals(ids, File(assets, "pantry").listFiles()!!.map { it.nameWithoutExtension }.toSet())
        assertEquals(
            listOf("鸡蛋", "西红柿", "土豆", "鸡胸肉", "嫩豆腐", "青椒", "洋葱", "大蒜", "五花肉", "生菜"),
            PantryCatalog.favorites.map { it.name }
        )
    }

    @Test fun matchesNamesFromRecognitionWithUnitsAndAliases() {
        fun photo(raw: String) = PantryCatalog.photoFor(raw)?.name
        assertEquals("西红柿", photo(" 番茄（红色） "))
        assertEquals("西红柿", photo("番茄（红色）2个"))
        assertEquals("西红柿", photo("西红柿 2个"))
        assertEquals("土豆", photo("２个马铃薯"))
        assertEquals("大蒜", photo("蒜瓣少许"))
        assertEquals("鸡胸肉", photo("鸡胸 250g"))
        assertEquals("鸡蛋", photo("新鲜鸡蛋"))
        assertEquals("鸡蛋", photo("鸡蛋 × 3"))
        assertEquals("青椒", photo("青椒一颗"))
        assertEquals("豆腐", photo("豆腐"))
        assertEquals("嫩豆腐", photo("嫩豆腐"))
        assertEquals("日本豆腐", photo("鸡蛋豆腐"))
        assertEquals("番茄酱", photo("番茄酱"))
        assertEquals("花生油", photo("花生油"))
        assertNull(photo("番茄炒鸡蛋"))
        assertNull(photo("苹果和牛奶"))
        assertNull(photo("可能是鸡蛋"))
        assertNull(photo("xhs"))
        assertNull(photo("肉"))
        assertNull(photo(""))
    }

    @Test fun onlyKnownSynonymsShareABasketIdentity() {
        assertEquals(PantryCatalog.identity("西红柿"), PantryCatalog.identity(" 番茄 "))
        assertEquals(PantryCatalog.identity("土豆"), PantryCatalog.identity("马铃薯"))
        assertEquals(PantryCatalog.identity("蒜"), PantryCatalog.identity("大蒜"))
        for ((a, b) in listOf("大葱" to "葱", "生抽" to "老抽", "豆腐" to "嫩豆腐",
            "番茄" to "番茄酱", "鸡蛋" to "鸡蛋液", "花生酱" to "花生", "小番茄" to "番茄")) {
            assertNotEquals(PantryCatalog.identity(a), PantryCatalog.identity(b))
        }
    }

    @Test fun searchIsRankedAndSupportsPinyinInitialsAndFiltering() {
        for (query in listOf("番茄", "西红柿", "xihongshi", "XHS", "fan qie", "fq", "洋柿子")) {
            assertEquals(query, "西红柿", PantryCatalog.search(query).first().name)
        }
        assertEquals("土豆", PantryCatalog.search("malingshu").first().name)
        assertEquals("鸡胸肉", PantryCatalog.search("jxr").first().name)
        assertEquals("鸡蛋", PantryCatalog.search("鸡蛋").first().name)
        assertTrue(PantryCatalog.search("番茄").any { it.name == "番茄酱" })
        assertTrue(PantryCatalog.search("番茄", "油酱").all { it.group == "油酱" })
        assertTrue(PantryCatalog.search("苹果", "肉蛋").isEmpty())
        assertTrue(PantryCatalog.search("家里自制的酱").isEmpty())
        assertEquals(PantryCatalog.foods.size, PantryCatalog.groups.sumOf { PantryCatalog.search("", it).size })
    }

    @Test fun shortPinyinDoesNotMatchPhotoIdsOrUnfinishedAliases() {
        fun names(query: String, group: String? = null) = PantryCatalog.choices(query, group).map { it.name }
        val tu = listOf("土豆", "兔肉", "吐司", "土豆淀粉")
        assertEquals(tu, names("tu"))
        assertEquals(tu, names(" ＴＵ "))
        assertEquals(listOf("兔肉"), names("tu", "肉蛋"))
        assertEquals(listOf("土豆", "土豆淀粉"), names("tu dou"))
        assertTrue(names("sou").isEmpty())
        assertFalse("海苔" in names("shou"))
        for (q in listOf("egg", "tomato", "tuna", "turmeric", "sour-bamboo", "nori")) {
            assertTrue(q, names(q).isEmpty())
        }
        assertEquals("海苔", names("hai tai").first())
        assertEquals("鸡蛋", names("jidan").first())
        assertEquals("鸡蛋", names("tujidan").first())
        assertEquals("海苔", names("shousihaitai").first())
        assertEquals("土鸡蛋", names("土鸡蛋").first())
        assertEquals("土豆", names("td").first())
    }

    @Test fun catalogStartsWithTheFullPinyinAndInitialsOfEachMainName() {
        for (food in PantryCatalog.foods) {
            val keys = food.phonetics
            assertTrue(food.name, keys.size >= 2 && keys.all { it.matches(Regex("[a-z]+")) })
            assertEquals(food.name, food.name.length, keys[1].length)
            assertTrue(food.name, keys[0].startsWith(keys[1].first()))
            for (key in keys.take(2)) assertTrue(key, food in PantryCatalog.search(key))
        }
    }

    @Test fun exactQueriesRetainTheUsersIngredientEvenIfItSharesAnImage() {
        for (raw in listOf("老抽", "老抽酱油", "黄豆酱", "花椒粉", "鸡蛋液", "菜籽油", "冷水", "热水", "番茄")) {
            val tile = PantryCatalog.choices(" $raw ").first()
            assertEquals(raw, tile.name)
            assertEquals(PantryCatalog.photoFor(raw)?.asset, tile.asset)
        }
        assertEquals("西红柿", PantryCatalog.choices("xhs").first().name)
        assertEquals("番茄酱", PantryCatalog.choices("番茄", "油酱").first().name)
        assertTrue(PantryCatalog.choices("老抽", "蔬菜").isEmpty())
        assertNotEquals(PantryCatalog.identity("花椒"), PantryCatalog.identity("花椒粉"))
        assertNotEquals(PantryCatalog.identity("食用油"), PantryCatalog.identity("菜籽油"))
        assertNull(PantryCatalog.photoFor("待核对的调味料"))
    }

    private fun recurringNames(vararg fields: String): Set<String> {
        // Count raw names, once per recipe. Exclude only kitchen tools and list headings.
        // Ambiguous names such as 肉 remain in the denominator.
        val nonFoods = setOf("工具", "原料", "手动压汁器", "注", "杯子", "必备", "筛网", "隔热手套", "辅料", "主料")
        val recipes = Json.parseToJsonElement(File(assets, "recipes_kb.json").readText())
            .jsonObject.getValue("recipes").jsonArray
        return recipes.flatMap { recipe ->
            fields.flatMap { field ->
                recipe.jsonObject.getValue(field).jsonArray.map { it.jsonPrimitive.content.trim() }
            }.distinct()
        }.groupingBy { it }.eachCount().filter { (name, count) -> count >= 2 && name !in nonFoods }.keys
    }

    private fun checkCoverage(names: Set<String>) {
        val missing = names.filter { PantryCatalog.photoFor(it) == null }
        val covered = names.size - missing.size
        assertTrue("Only $covered/${names.size} match. Missing $missing", names.isNotEmpty() && covered * 100 >= names.size * 95)
    }

    @Test fun atLeast95PercentOfRecurringRecipeIngredientNamesHavePhotos() {
        checkCoverage(recurringNames("ingredients"))
        checkCoverage(recurringNames("ingredients", "staples"))
        for (generic in listOf("新鲜绿叶", "肉", "调味料")) assertNull(generic, PantryCatalog.photoFor(generic))
    }

    @Test fun recurringStaplesAreCoveredIndependently() {
        val names = recurringNames("staples")
        assertTrue(names.isNotEmpty())
        assertEquals(emptyList<String>(), names.filter { PantryCatalog.photoFor(it) == null })
        for (name in listOf("十三香", "白芷", "蒸鱼豉油", "青花椒", "海盐", "甜面酱", "花椒粉")) {
            assertNotNull(name, PantryCatalog.photoFor(name))
        }
    }

    @Test fun savedBasketsRemainCompatibleWithOldRowsAndKeepMealSelections() {
        val old = Json.decodeFromString<PersistedIngredient>(
            """{"id":"saved","name":"番茄","amount":"2个","category":"蔬菜","needs_review":true}"""
        )
        assertFalse(old.omitted)
        assertTrue(old.needsReview)
        val pantry = PantryCatalog.foods.take(81).mapIndexed { index, item ->
            PersistedIngredient(index.toString(), item.name, omitted = index >= 40)
        }
        val restored = Json.decodeFromString<List<PersistedIngredient>>(Json.encodeToString(pantry))
        assertEquals(pantry, restored)
        assertEquals(81, restored.size)
        assertEquals(40, restored.count { !it.omitted })
    }
}
