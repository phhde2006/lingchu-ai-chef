package com.lingchu.aichef.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.transformWhile

/** 先限制未分句的内容，再限制替换提示后的正文。超限和错误都是终态，不能被随后到达的完成帧覆盖。 */
private fun Flow<StreamEvent>.limitAnswer(): Flow<StreamEvent> = flow {
    var remaining = ChatPolicy.MAX_ANSWER_CHARS
    emitAll(this@limitAnswer.transformWhile { event ->
        if (event is StreamEvent.Delta) {
            if (event.text.length > remaining) {
                emit(StreamEvent.Error("回答过长，未完整接收，请精简问题后重试"))
                return@transformWhile false
            }
            remaining -= event.text.length
        }
        emit(event)
        event is StreamEvent.Delta
    })
}

/** 双模式共用，在内容进入消息列表和历史之前核对完整句子。 */
fun Flow<StreamEvent>.guardAnswers(profile: UserProfile?): Flow<StreamEvent> {
    val terms = profile?.let { it.allergens + it.excludedFoods }.orEmpty()
    val bounded = limitAnswer()
    if (terms.isEmpty()) return bounded
    return flow {
        val blocked = SafetyFilter.matcher(terms)
        val pending = StringBuilder()
        fun checkedSentence(): StreamEvent.Delta {
            val sentence = pending.toString()
            pending.clear()
            val safe = when {
                !blocked(sentence) -> sentence
                listOf("避免", "请勿", "不要", "请避免", "不能").any { sentence.trimStart().startsWith(it) } ->
                    "请避开档案中受限的食材，并核对配料表。"
                else -> "已隐藏涉及过敏原或忌口的内容，请换用符合档案的食材。"
            }
            return StreamEvent.Delta(safe)
        }
        bounded.collect { event ->
            when (event) {
                is StreamEvent.Delta -> for (char in event.text) {
                    pending.append(char)
                    if (char in "。！？!?") emit(checkedSentence())
                }
                else -> {
                    if (pending.isNotEmpty()) emit(checkedSentence())
                    emit(event)
                }
            }
        }
    }.limitAnswer()
}

object ChatPolicy {
    const val MAX_ANSWER_CHARS = 16_000

    /** 只摘录正在做的这一步，不能把菜谱原文当作 AI 回答或带入追问历史。 */
    internal fun stepTip(recipe: Recipe?, stepId: Int?, profile: UserProfile?): String? {
        if (recipe == null || stepId == null || profile == null ||
            !SafetyFilter.isRecipeSafeForProfile(recipe, profile)) return null
        val step = recipe.steps.firstOrNull { it.id == stepId } ?: return null
        return listOf(step.heat, step.instruction, step.tip).filter { it.isNotBlank() }
            .joinToString("  ").ifBlank { null }
    }

    fun questions(recipe: Recipe?, stepId: Int?): List<String> {
        if (recipe == null) return listOf(
            "厨房常用调味料怎么替换？", "锅温太高该怎么处理？", "怎样判断食材已经熟透？", "家常菜怎么少用油？"
        )
        val step = recipe.steps.firstOrNull { it.id == stepId }
        val target = step?.title?.takeIf { it.isNotBlank() } ?: recipe.title
        val text = recipe.title + step?.instruction.orEmpty()
        val missing = recipe.missingIngredients.firstOrNull()?.take(12)
        val doneness = when {
            "炒蛋" in text || "炒鸡蛋" in text || "蛋液" in text -> "怎样把蛋炒嫩又炒熟？"
            "蒸" in text -> "怎么判断蒸透了？"
            "鸡翅" in text || "鸡胸" in text -> "怎么用温度计检查鸡肉？"
            "汤" in text -> "怎样让汤更鲜？"
            else -> "这一步做到什么程度合适？"
        }
        val time = step?.timerSeconds
        return listOf(
            missing?.let { "没有" + it + "可以换什么？" } ?: "做" + recipe.title.take(10) + "要先准备什么？",
            if (step?.heat == "无需开火") target.take(10) + "时有什么技巧？" else target.take(10) + "时怎么把握火候？",
            doneness, if (time == null) "怎么调整这道菜的口味？" else "计时结束还没熟怎么办？"
        )
    }

    fun restore(messages: List<ChatMessage>): List<ChatMessage> {
        val last = messages.lastOrNull() ?: return messages
        if (last.role != "assistant" || last.content.isNotBlank() || last.wasStopped || last.errorMessage != null) {
            return messages
        }
        return messages.dropLast(1) + last.copy(errorMessage = "上次回答未完成，请重试")
    }

    fun history(messages: List<ChatMessage>) = messages.zipWithNext()
        .filter { (q, a) -> q.role == "user" && a.role == "assistant" && q.isCompleteSuccess && a.isCompleteSuccess }
        .takeLast(4)
        .flatMap { (q, a) -> listOf(q, a) }
        .map { HistoryMessageDto(it.role, it.content.take(2000)) }

    fun retry(messages: List<ChatMessage>, recipe: Recipe?, profile: UserProfile): ChefAskRequest? {
        val answer = messages.lastOrNull() ?: return null
        val question = messages.getOrNull(messages.lastIndex - 1) ?: return null
        if (answer.role != "assistant" || answer.isCompleteSuccess ||
            question.role != "user" || !question.isCompleteSuccess) return null
        return ChefAskRequest(
            question.content, recipe, question.contextStepId, history(messages.dropLast(2)), profile
        )
    }
}
