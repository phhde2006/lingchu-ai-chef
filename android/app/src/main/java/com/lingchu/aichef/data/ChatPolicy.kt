package com.lingchu.aichef.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** 双模式共用，在内容进入消息列表和历史之前核对完整句子。 */
fun Flow<StreamEvent>.guardAnswers(profile: UserProfile?): Flow<StreamEvent> {
    val terms = profile?.let { it.allergens + it.excludedFoods }.orEmpty()
    if (terms.isEmpty()) return this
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
        collect { event ->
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
    }
}

object ChatPolicy {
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
