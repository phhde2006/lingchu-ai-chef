package com.lingchu.aichef.data

import java.text.Normalizer

/** Local display metadata only. Photos and search guesses never change recipe or allergy inputs. */
data class PantryFood(
    val name: String,
    val group: String,
    val photo: String,
    val aliases: List<String>,
    val phonetics: List<String>
) {
    val asset: String get() = "file:///android_asset/pantry/$photo.webp"
}

object PantryCatalog {
    private fun clean(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFKC).lowercase()

    val foods: List<PantryFood> by lazy {
        val stream = checkNotNull(javaClass.getResourceAsStream("/pantry.tsv"))
        stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.filterNot { it.isBlank() || it.startsWith('#') }.map { line ->
                val columns = line.split('\t')
                val (name, group, id, aliases, pinyin) = columns
                PantryFood(name, group, id, aliases.split(' ').filter(String::isNotEmpty), pinyin.split(' '))
            }.toList()
        }
    }
    private val byName by lazy {
        buildMap {
            for (food in foods) {
                put(clean(food.name), food)
                food.aliases.forEach { put(clean(it), food) }
            }
        }
    }
    val groups by lazy { foods.map { it.group }.distinct() }
    val favorites by lazy {
        listOf("鸡蛋", "西红柿", "土豆", "鸡胸肉", "嫩豆腐", "青椒", "洋葱", "大蒜", "五花肉", "生菜")
            .map(byName::getValue)
    }

    // A shared photo is not evidence of identity. In particular, keep 生抽 and 老抽 separate.
    private val synonyms = listOf(
        "西红柿 番茄 蕃茄 洋柿子", "土豆 马铃薯 洋芋 山药蛋", "鸡胸肉 鸡胸 鸡脯肉 鸡胸脯肉",
        "鸡蛋 鲜鸡蛋 新鲜鸡蛋", "大蒜 蒜 蒜头 大蒜头", "生姜 姜", "小葱 香葱 青葱",
        "洋葱 圆葱 洋葱头", "黄瓜 青瓜 胡瓜", "西兰花 西蓝花 青花菜", "花菜 菜花 花椰菜",
        "包菜 卷心菜 圆白菜 包心菜 洋白菜 莲花白", "莲藕 藕", "香菜 芫荽 芫茜",
        "蒜苔 蒜薹 蒜台", "小米辣 小米椒", "五花肉 猪五花 猪五花肉", "嫩豆腐 南豆腐",
        "小番茄 圣女果 樱桃番茄", "红薯 地瓜 番薯", "青椒 青甜椒 绿甜椒 青柿子椒",
        "玉米 苞米 玉米棒", "皮蛋 松花蛋", "木耳 黑木耳", "胡萝卜 胡罗卜",
        "猪肉末 猪肉馅 猪肉沫 猪肉糜", "杏鲍菇 杏鲍蘑", "小白菜 小青菜",
        "生抽 生抽酱油", "老抽 老抽酱油", "馄饨 云吞 抄手", "茭白 高笋 茭笋",
        "油豆腐 豆泡 油豆泡 豆腐泡", "十三香 十三香粉", "花椒粉 花椒面", "午餐肉 午餐肉罐头"
    ).flatMap { row ->
        val names = row.split(' ')
        names.map { it to names.first() }
    }.toMap()

    fun identity(name: String): String {
        val key = clean(name)
        return synonyms[key] ?: key
    }

    private val leading = Regex("""^(?:新鲜|洗净的?|切好的?|去皮的?|\d+(?:\.\d+)?\s*(?:公斤|千克|kg|克|g|斤|颗|个|只|根|块|片|把|盒|袋|棵|条))\s*""")
    private val trailing = Regex("""\s*(?:(?:约?\d+(?:\.\d+)?|[半一二三四五六七八九十两]+)\s*(?:公斤|千克|kg|克|g|斤|颗|个|只|根|块|片|把|盒|袋|棵|条|枚|勺|毫升|ml)|适量|少许|若干|[×x]\s*\d+)$""")
    private val description = Regex("""\s*\([^()]*\)$""")

    /** Exact lookups first. Never use a substring match, pinyin or a nearby search result here. */
    fun photoFor(raw: String): PantryFood? {
        val key = clean(raw)
        byName[key]?.let { return it }
        val simple = key.replace(description, "").replace(leading, "").replace(trailing, "")
            .replace(description, "").trim()
        return byName[simple]
    }

    /** An exact alias may refer to a specific preparation. Keep it on the tile and in the basket. */
    fun choices(text: String, group: String? = null): List<PantryFood> {
        val results = search(text, group)
        val raw = text.trim()
        val match = byName[clean(raw)] ?: return results
        if (results.firstOrNull() != match || raw == match.name) return results
        return listOf(match.copy(name = raw)) + results.drop(1)
    }

    /** A query may suggest a related name. Only an explicit tap adds that name to the basket. */
    fun search(text: String, group: String? = null): List<PantryFood> {
        val q = clean(text).replace(" ", "")
        val pool = if (group == null) foods else foods.filter { it.group == group }
        if (q.isBlank()) return pool
        return pool.mapNotNull { food ->
            val priority = when {
                food == byName[q] -> 0
                q in food.phonetics || q == food.photo -> 1
                food.name.startsWith(q) -> 2
                food.aliases.any { it.startsWith(q) } -> 3
                q in food.name || food.aliases.any { q in it } -> 4
                food.phonetics.any { it.startsWith(q) } || food.photo.startsWith(q) -> 5
                else -> return@mapNotNull null
            }
            priority to food
        }.sortedBy { it.first }.map { it.second }
    }
}
