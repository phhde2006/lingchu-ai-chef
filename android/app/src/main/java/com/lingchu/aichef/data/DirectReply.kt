package com.lingchu.aichef.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonObject.hasDirectError() = this["error"] != null && this["error"] != JsonNull

/** A valid length-limited reply proves reachability, not that a usable answer was received. */
internal data class DirectReply(val text: String, val limited: Boolean = false) {
    fun requireComplete(): String {
        check(!limited) { "模型回答达到长度上限，请精简后重试" }
        check(text.isNotBlank()) { "服务已响应，但模型没有返回正文，请核对模型名称" }
        return text
    }
}

/** Some compatible gateways return a complete SSE body even for a one-shot request. */
internal object DirectReplyReader {
    private fun JsonObject.field(name: String): String? =
        (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.finishReason(): String? =
        ((this["choices"] as? JsonArray)?.firstOrNull() as? JsonObject)?.field("finish_reason")

    private fun JsonObject.hitLimit(): Boolean =
        finishReason() == "length" || (field("status") == "incomplete" &&
            (this["incomplete_details"] as? JsonObject)?.field("reason") == "max_output_tokens")

    private fun validate(obj: JsonObject) {
        check(!obj.hasDirectError()) {
            "接口返回错误，请核对模型、密钥和调用权限"
        }
        check(obj.field("status") !in setOf("failed", "cancelled", "incomplete") &&
            obj.finishReason() != "content_filter") { "模型未完成回答，请检查服务状态或更换模型" }
    }

    fun read(body: String, protocol: DirectWireProtocol, unwrapFence: Boolean = true): DirectReply {
        val raw = body.trim().removePrefix("\uFEFF").trimStart()
        check(!raw.startsWith("<")) { "接口返回了网页，请填写模型的 API 地址，不能使用网站首页" }
        if (raw.startsWith("data:") || raw.startsWith("event:") || raw.startsWith(":")) return readSse(raw, unwrapFence)
        val obj = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
            ?: error("服务已响应，请检查接口地址和返回格式")
        return readObject(obj, protocol, unwrapFence)
    }

    fun readObject(obj: JsonObject, protocol: DirectWireProtocol, unwrapFence: Boolean = true): DirectReply {
        if (obj.hitLimit() && !obj.hasDirectError()) {
            return DirectReply("", limited = true)
        }
        validate(obj)
        val text = when (protocol) {
            DirectWireProtocol.RESPONSES -> if (unwrapFence) ResponsesProtocolParser.extractOutputText(obj)
            else ResponsesProtocolParser.extractRawOutputText(obj)
            DirectWireProtocol.CHAT_COMPLETIONS -> if (unwrapFence) ResponsesProtocolParser.extractChatCompletionsText(obj)
            else ResponsesProtocolParser.extractRawChatCompletionsText(obj)
        }
        return DirectReply(text)
    }

    private fun readSse(raw: String, unwrapFence: Boolean = true): DirectReply {
        val answer = StringBuilder()
        val lines = mutableListOf<String>()
        var type: String? = null
        var done = false
        fun flush(): DirectReply? {
            val data = lines.joinToString("\n")
            val kind = type
            lines.clear()
            type = null
            if (data.isBlank()) return null
            if (data == "[DONE]") {
                done = true
                return null
            }
            val obj = runCatching { Json.parseToJsonElement(data) as? JsonObject }.getOrNull()
                ?: error("模型返回的流式数据格式不正确")
            val nested = obj["response"] as? JsonObject
            if ((obj.hitLimit() || nested?.hitLimit() == true) && !obj.hasDirectError() && nested?.hasDirectError() != true) {
                return DirectReply("", limited = true)
            }
            validate(obj)
            if (nested != null) validate(nested)
            for (event in ResponsesProtocolParser.parseStreamEvents(kind, data, delivered = answer)) {
                when (event) {
                    is StreamEvent.Delta -> answer.append(event.text)
                    is StreamEvent.Done -> done = true
                    is StreamEvent.Error -> error("模型流式回答未完成，请检查模型服务")
                }
            }
            return null
        }
        for (line in raw.lineSequence()) {
            when {
                line.isBlank() -> flush()?.let { return it }
                line.startsWith("event:") -> type = line.substringAfter(':').trim()
                line.startsWith("data:") -> lines.add(line.substringAfter(':').removePrefix(" "))
            }
        }
        flush()?.let { return it }
        check(done) { "模型响应提前中断，请重试" }
        val final = answer.toString()
        return DirectReply(if (unwrapFence) ResponsesProtocolParser.unwrapJsonText(final) else final.trim())
    }
}
