package com.lingchu.aichef

import com.lingchu.aichef.data.CustomNoteResolver
import com.lingchu.aichef.data.IngredientInput
import com.lingchu.aichef.data.MealComboMode
import com.lingchu.aichef.data.Recipe
import com.lingchu.aichef.data.RecipeStep
import com.lingchu.aichef.data.SafetyFilter
import com.lingchu.aichef.data.UserProfile
import com.lingchu.aichef.ui.screens.StepSpeechToggleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

class PantryFontCoverageTest {

    private data class ParsedOpenTypeFont(
        val weightClass: Int,
        val coveredCodePoints: Set<Int>
    )

    private fun parseOpenTypeFont(file: File): ParsedOpenTypeFont {
        val buf = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.BIG_ENDIAN)
        val numTables = buf.getShort(4).toInt() and 0xFFFF
        var cmapOffset = -1
        var os2Offset = -1
        for (i in 0 until numTables) {
            val rec = 12 + i * 16
            val tag = String(
                byteArrayOf(buf.get(rec), buf.get(rec + 1), buf.get(rec + 2), buf.get(rec + 3)),
                StandardCharsets.US_ASCII
            )
            val offset = buf.getInt(rec + 8)
            when (tag) {
                "cmap" -> cmapOffset = offset
                "OS/2" -> os2Offset = offset
            }
        }
        check(cmapOffset >= 0 && os2Offset >= 0) { "${file.name} 缺少 cmap 或 OS/2 表" }
        val weightClass = buf.getShort(os2Offset + 4).toInt() and 0xFFFF

        val subCount = buf.getShort(cmapOffset + 2).toInt() and 0xFFFF
        var format12Sub = -1
        var format4Sub = -1
        for (i in 0 until subCount) {
            val rec = cmapOffset + 4 + i * 8
            val platformId = buf.getShort(rec).toInt() and 0xFFFF
            val subOffset = cmapOffset + buf.getInt(rec + 4)
            if (platformId != 0 && platformId != 3) continue
            when (buf.getShort(subOffset).toInt() and 0xFFFF) {
                12 -> if (format12Sub < 0) format12Sub = subOffset
                4 -> if (format4Sub < 0) format4Sub = subOffset
            }
        }

        val covered = HashSet<Int>(4600)
        if (format12Sub >= 0) {
            val numGroups = buf.getInt(format12Sub + 12)
            for (g in 0 until numGroups) {
                val base = format12Sub + 16 + g * 12
                val startCp = buf.getInt(base)
                val endCp = buf.getInt(base + 4)
                val startGid = buf.getInt(base + 8)
                for (cp in startCp..endCp) {
                    if (startGid + (cp - startCp) != 0) covered.add(cp)
                }
            }
        } else if (format4Sub >= 0) {
            val segCount = (buf.getShort(format4Sub + 6).toInt() and 0xFFFF) / 2
            val endCodeBase = format4Sub + 14
            val startCodeBase = endCodeBase + 2 + segCount * 2
            val idDeltaBase = startCodeBase + segCount * 2
            val idRangeOffsetBase = idDeltaBase + segCount * 2
            for (s in 0 until segCount) {
                val endCp = buf.getShort(endCodeBase + s * 2).toInt() and 0xFFFF
                val startCp = buf.getShort(startCodeBase + s * 2).toInt() and 0xFFFF
                if (startCp == 0xFFFF && endCp == 0xFFFF) continue
                val idDelta = buf.getShort(idDeltaBase + s * 2).toInt()
                val rangeOffsetPos = idRangeOffsetBase + s * 2
                val idRangeOffset = buf.getShort(rangeOffsetPos).toInt() and 0xFFFF
                for (cp in startCp..endCp) {
                    val gid = if (idRangeOffset == 0) {
                        (cp + idDelta) and 0xFFFF
                    } else {
                        val glyphIdxPos = rangeOffsetPos + idRangeOffset + (cp - startCp) * 2
                        val rawGid = buf.getShort(glyphIdxPos).toInt() and 0xFFFF
                        if (rawGid == 0) 0 else (rawGid + idDelta) and 0xFFFF
                    }
                    if (gid != 0) covered.add(cp)
                }
            }
        } else {
            error("${file.name} 未找到支持的 Unicode cmap 子表")
        }
        return ParsedOpenTypeFont(weightClass = weightClass, coveredCodePoints = covered)
    }

    private fun locateRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir != null) {
            if (File(dir, "contracts/food/lingchu-rules.json").exists() &&
                File(dir, "android/app/src/main/res/font/pantry_display.ttf").exists()
            ) {
                return dir
            }
            dir = dir.parentFile
        }
        error("未定位到仓库根目录")
    }

    private fun gb2312Level1Characters(): Set<Int> {
        val gb = Charset.forName("GB2312")
        val out = LinkedHashSet<Int>(3800)
        for (row in 16..55) {
            for (col in 1..94) {
                if (row == 55 && col > 89) continue
                val bytes = byteArrayOf((0xA0 + row).toByte(), (0xA0 + col).toByte())
                val s = String(bytes, gb)
                if (s.isNotEmpty()) out.add(s.codePointAt(0))
            }
        }
        return out
    }

    @Test
    fun bundledPantryFontsCoverAllRepoUiPantryAndCommonChineseCharacters() {
        val root = locateRepoRoot()
        val displayFile = File(root, "android/app/src/main/res/font/pantry_display.ttf")
        val textFile = File(root, "android/app/src/main/res/font/pantry_text.ttf")
        assertTrue("缺少 pantry_display.ttf", displayFile.isFile)
        assertTrue("缺少 pantry_text.ttf", textFile.isFile)

        val displayFont = parseOpenTypeFont(displayFile)
        val textFont = parseOpenTypeFont(textFile)
        assertEquals(710, displayFont.weightClass)
        assertEquals(555, textFont.weightClass)

        val required = LinkedHashSet<Int>()
        for (cp in 0x20..0x7E) required.add(cp)
        " 0123456789（）？：，。、！…·「」『』【】—～%+×".codePoints().forEach { required.add(it) }
        required.addAll(gb2312Level1Characters())

        val kotlinRoot = File(root, "android/app/src/main/java/com/lingchu/aichef")
        kotlinRoot.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { ktFile ->
            val content = ktFile.readText(StandardCharsets.UTF_8)
            var i = 0
            while (i < content.length) {
                val cp = content.codePointAt(i)
                i += Character.charCount(cp)
                if (cp in 0x3400..0x9FFF) required.add(cp)
            }
        }

        val pantryTsv = File(root, "android/app/src/main/resources/pantry.tsv")
        pantryTsv.readLines(StandardCharsets.UTF_8).forEach { line ->
            if (line.isNotEmpty() && !line.startsWith("#")) {
                val parts = line.split('\t')
                val combined = parts[0] + parts.getOrElse(1) { "" } + parts.getOrElse(3) { "" }
                var i = 0
                while (i < combined.length) {
                    val cp = combined.codePointAt(i)
                    i += Character.charCount(cp)
                    if (!Character.isWhitespace(cp)) required.add(cp)
                }
            }
        }

        val missingDisplay = required.filterNot { it in displayFont.coveredCodePoints }
            .joinToString("") { String(Character.toChars(it)) }
        val missingText = required.filterNot { it in textFont.coveredCodePoints }
            .joinToString("") { String(Character.toChars(it)) }

        assertEquals(
            "pantry_display.ttf 存在缺字，请运行 python scripts/pantry_fonts.py --source NotoSerifSC-VF.ttf",
            "",
            missingDisplay
        )
        assertEquals(
            "pantry_text.ttf 存在缺字，请运行 python scripts/pantry_fonts.py --source NotoSerifSC-VF.ttf",
            "",
            missingText
        )
    }

    @Test
    fun cookStepSpeechToggleStartsOnFirstTapAndStopsOnSecondTapWithoutStaleCallbackRace() {
        var state = StepSpeechToggleState()
        assertFalse(state.isStepSpeaking(0))

        // 第一次点击第 1 步：开启朗读
        state = state.start(0, "step_0_1")
        assertTrue(state.isStepSpeaking(0))
        assertFalse(state.isStepSpeaking(1))

        // 第二次点击同一第 1 步：立即关闭朗读
        state = state.stop()
        assertFalse(state.isStepSpeaking(0))
        assertNull(state.speakingStepIndex)

        // 播放第 1 步中途切换到第 2 步：旧 utterance 的异步 onStop/onDone 不得误清第 2 步状态
        state = state.start(0, "step_0_2")
        state = state.start(1, "step_1_3")
        state = state.onUtteranceEnded("step_0_2")
        assertTrue(state.isStepSpeaking(1))

        // 当前第 2 步自然播完后自动复位
        state = state.onUtteranceEnded("step_1_3")
        assertFalse(state.isStepSpeaking(1))
    }

    @Test
    fun customNoteResolverEnforcesTemporaryExclusionsSpiceAndTimeWithoutBlockingCookingOil() {
        val baseProfile = UserProfile(
            allergens = listOf("花生"),
            excludedFoods = listOf("折耳根"),
            spiceLevel = "中辣",
            maxMinutes = 45
        )
        val (clean, resolved) = CustomNoteResolver.applyToProfile(
            baseProfile,
            "  少油，不要太油腻，不吃辣，不放香菜和葱姜蒜，15分钟内做好\n给老人小孩吃  "
        )
        assertEquals("少油，不要太油腻，不吃辣，不放香菜和葱姜蒜，15分钟内做好 给老人小孩吃", clean)
        assertEquals("免辣", resolved.spiceLevel)
        assertEquals(15, resolved.maxMinutes)
        assertTrue(resolved.excludedFoods.containsAll(listOf("折耳根", "香菜", "葱", "姜", "蒜", "辣椒")))
        assertFalse("不得将『不要太油腻』误判为禁用食用油", resolved.excludedFoods.contains("油"))

        val safeEgg = Recipe(
            id = "r_safe",
            title = "滑嫩蒸蛋羹",
            summary = "约2人份 · 温润软嫩",
            cookMinutes = 12,
            difficulty = "简单",
            matchedIngredients = listOf("鸡蛋 2个", "食用油 5毫升", "盐 1克"),
            steps = listOf(RecipeStep(1, "蒸制", "鸡蛋打散加温水，上锅中小火蒸10分钟，滴少许食用油即可。", "表面凝固即可", 600, "中小火"))
        )
        val corianderEgg = safeEgg.copy(
            id = "r_bad",
            title = "香菜炒鸡蛋",
            matchedIngredients = listOf("鸡蛋 2个", "香菜 1把", "食用油 8毫升")
        )
        val filtered = SafetyFilter.filterAndScore(
            listOf(corianderEgg, safeEgg),
            resolved,
            listOf(IngredientInput("鸡蛋")),
            MealComboMode.SINGLE
        )
        assertEquals(listOf("滑嫩蒸蛋羹"), filtered.map { it.title })
    }
}
