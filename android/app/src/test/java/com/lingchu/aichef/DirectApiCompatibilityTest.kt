package com.lingchu.aichef

import com.lingchu.aichef.data.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

/** No external traffic. A local interceptor captures the actual request shape. */
class DirectApiCompatibilityTest {
    private data class Sent(val path: String, val payload: JsonObject, val authCount: Int)
    private val calls = mutableListOf<Sent>()

    private fun exercise(
        url: String, model: String = "gpt-5-fixture", key: String = "local-fixture",
        reply: (String, JsonObject) -> Pair<Int, String>,
        use: suspend (DirectResponsesGateway) -> Unit
    ) = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath
            val payload = Json.parseToJsonElement(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).jsonObject
            calls += Sent(path, payload, request.headers("Authorization").count { it == "Bearer local-fixture" })
            val (status, body) = reply(path, payload)
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status)
                .header("Content-Type", if (body.startsWith("event:") || body.startsWith("data:"))
                    "text/event-stream" else "application/json")
                .message("fixture").body(body.toResponseBody()).build()
        }.build()
        try {
            use(DirectResponsesGateway(ConnectionConfig(mode = ConnectionMode.DIRECT_API,
                directBaseUrl = "https://fixture.invalid$url", directModel = model, directApiKey = key), client))
        } finally {
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }

    @Test fun explicitRootChatPathAndPastedBearerAreHonored() =
        exercise("/chat/completions", key = "Bearer local-fixture", reply = { _, _ ->
            200 to """{"choices":[{"message":{"content":"好"}}]}"""
        }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertEquals("/chat/completions", calls.single().path)
            assertEquals(1, calls.single().authCount)
            assertTrue(calls.single().payload.getValue("max_tokens").jsonPrimitive.int in 64..256)
        }

    @Test fun responsesAcceptsTopLevelTextAndOnlyLimitedTestBudget() =
        exercise("/responses", reply = { _, _ -> 200 to """{"output_text":"好"}""" }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertEquals("/responses", calls.single().path)
            assertTrue(calls.single().payload.getValue("max_output_tokens").jsonPrimitive.int in 64..256)
            assertTrue(calls.single().payload["input"] is JsonArray)
            assertEquals("好", api.streamChefAsk(ChefAskRequest("你好")).toList().filterIsInstance<StreamEvent.Delta>().single().text)
        }

    @Test fun truncatedReasoningDoesNotMeanDisconnectedOrVerified() {
        val cases = mapOf(
            "chat/completions" to """{"choices":[{"message":{"content":null,"reasoning_content":"…"},"finish_reason":"length"}]}""",
            "responses" to """{"status":"incomplete","incomplete_details":{"reason":"max_output_tokens"},"output":[{"type":"reasoning"}]}"""
        )
        for ((path, body) in cases) exercise("/v1/$path", reply = { _, _ -> 200 to body }) { api ->
            val result = api.checkHealth().getOrThrow()
            assertEquals("limited", result.status)
            assertFalse(result.service.startsWith("direct-verified"))
        }
        assertEquals(2, calls.size)
    }

    @Test fun explicitMaxTokensRejectionUsesBoundedAlternateName() =
        exercise("/v1/chat/completions", reply = { _, body ->
            if ("max_tokens" in body) 400 to """{"error":{"message":"Unsupported parameter: max_tokens. Use max_completion_tokens."}}"""
            else 200 to """{"choices":[{"message":{"content":"ok"}}]}"""
        }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertEquals(2, calls.size)
            assertTrue(calls.last().payload.getValue("max_completion_tokens").jsonPrimitive.int in 64..256)
        }

    @Test fun nonStreamingCallsCanReadCompleteEventStreamsWithoutReplayingRequests() =
        exercise("/v1/responses", reply = { _, _ -> 200 to
            "data: {\"type\":\"response.output_text.delta\",\"delta\":\"好\"}\n\ndata: {\"type\":\"response.completed\"}\n\n"
        }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertEquals(1, calls.size)
        }

    @Test fun noRetryOnAuthQuotaOrServerErrorsAndNoEchoOfSecrets() {
        for (status in listOf(401, 403, 429, 500)) {
            val count = calls.size
            exercise("/v1", reply = { _, _ -> status to """{"error":{"message":"request with local-fixture failed"}}""" }) { api ->
                val error = api.checkHealth().exceptionOrNull()!!
                assertFalse(error.message.orEmpty().contains("local-fixture"))
                assertTrue(error.message.orEmpty().contains(status.toString()))
                assertEquals(count + 1, calls.size)
            }
        }
    }

    @Test fun failedOrEmptyRepliesCannotPassVerification() {
        for (raw in listOf("<html>login</html>", "{}", """{"status":"failed","output_text":"bad"}""",
            """{"output_text":" ","error":{"message":"denied"}}""",
            "data: [DONE]\n\n", "data: {\"type\":\"response.output_text.delta\",\"delta\":\"partial\"}\n\n")) {
            exercise("/v1/responses", reply = { _, _ -> 200 to raw }) { api ->
                assertTrue(api.checkHealth().isFailure)
            }
        }
        assertEquals(6, calls.size)
    }

    @Test fun explicitlyStreamOnlyServerReturnsNestedResponse() =
        exercise("/custom/responses/", reply = { _, body ->
            if (body["stream"] == JsonPrimitive(true)) 200 to
                "event: response.completed\ndata: {\"response\":{\"status\":\"completed\",\"output_text\":\"OK\"}}\n\n"
            else 400 to """{"error":{"message":"stream must be true"}}"""
        }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertEquals(listOf("/custom/responses", "/custom/responses"), calls.map { it.path })
        }

    @Test fun chatStreamMustCarryARealAnswer() =
        exercise("/v1/chat/completions", reply = { _, _ ->
            200 to "data: {\"choices\":[{\"delta\":{\"content\":\"收到\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"
        }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertEquals(1, calls.size)
        }

    @Test fun autoProtocolCachesOnlySuccessfulRoute() =
        exercise("/proxy/v1", model = "gpt-5-alternative", reply = { path, _ ->
            if (path.endsWith("/responses")) 404 to "{}"
            else 200 to """{"choices":[{"message":{"content":[{"type":"text","text":"OK"}]}}]}"""
        }) { api ->
            assertTrue(api.checkHealth().getOrThrow().service.startsWith("direct-verified"))
            assertTrue(api.checkHealth().isSuccess)
            assertTrue(calls.size in 2..3)
            assertTrue(calls.takeLast(2).all { it.path == "/proxy/v1/chat/completions" })
        }

    @Test fun chefAcceptsFinalOnlyTextAndDoesNotDuplicateEarlierDeltas() {
        val delta = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"收到\"}\n\n"
        val final = "event: response.completed\ndata: {\"response\":{\"output_text\":\"收到\"}}\n\n"
        for (body in listOf(final, delta + final)) {
            exercise("/responses", reply = { _, _ -> 200 to body }) { api ->
                val events = api.streamChefAsk(ChefAskRequest("你好")).toList()
                assertEquals("收到", events.filterIsInstance<StreamEvent.Delta>().single().text)
                assertTrue(events.last() is StreamEvent.Done)
            }
        }
        exercise("/responses", reply = { _, _ -> 200 to "data: [DONE]\n\n" }) { api ->
            assertTrue(api.streamChefAsk(ChefAskRequest("你好")).toList().single() is StreamEvent.Error)
        }
        assertEquals(3, calls.size)
    }

    @Test fun finalResponseMustNotTurnAnInterruptedAnswerIntoSuccess() {
        val delta = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"先备菜\"}\n\n"
        for (status in listOf("failed", "cancelled", "incomplete")) {
            val last = "event: response.completed\ndata: {\"response\":{\"status\":\"$status\"}}\n\n"
            exercise("/custom/responses", reply = { _, _ -> 200 to delta + last }) { api ->
                val events = api.streamChefAsk(ChefAskRequest("怎么做")).toList()
                assertEquals("先备菜", events.filterIsInstance<StreamEvent.Delta>().single().text)
                assertTrue(status, events.last() is StreamEvent.Error)
                assertFalse(events.any { it is StreamEvent.Done })
            }
        }
        assertEquals(3, calls.size)
    }

    @Test fun completedResponseCanSupplyMissingSuffixWithoutDuplicatingDeltas() =
        exercise("/custom/responses", reply = { _, _ ->
            200 to "data: {\"type\":\"response.output_text.delta\",\"delta\":\"先备菜\"}\n\n" +
                "event: response.completed\ndata: {\"response\":{\"status\":\"completed\",\"output_text\":\"先备菜，再开火。\"}}\n\n"
        }) { api ->
            val events = api.streamChefAsk(ChefAskRequest("怎么做")).toList()
            assertEquals("先备菜，再开火。", events.filterIsInstance<StreamEvent.Delta>().joinToString("") { it.text })
            assertTrue(events.last() is StreamEvent.Done)
            assertEquals(1, calls.size)
        }

    @Test fun fencedMarkdownChatReplyMatchesCompletedFrameWithoutFalseMismatch() =
        exercise("/custom/responses", reply = { _, _ ->
            val fenced = "```\\n碗汁：生抽2勺 + 香醋1勺\\n```"
            200 to "data: {\"type\":\"response.output_text.delta\",\"delta\":\"$fenced\"}\n\n" +
                "event: response.completed\ndata: {\"response\":{\"status\":\"completed\",\"output_text\":\"$fenced\"}}\n\n"
        }) { api ->
            val events = api.streamChefAsk(ChefAskRequest("鱼香碗汁比例")).toList()
            val text = events.filterIsInstance<StreamEvent.Delta>().joinToString("") { it.text }
            assertEquals("```\n碗汁：生抽2勺 + 香醋1勺\n```", text)
            assertTrue(events.last() is StreamEvent.Done)
        }

    @Test fun combinedCompatibilityErrorsOnlyAdjustEachParameterOnce() {
        exercise("/chat/completions", reply = { _, payload ->
            when {
                "stream" !in payload -> 422 to "stream must be true"
                "max_tokens" in payload -> 400 to "unsupported max_tokens use max_completion_tokens"
                else -> 200 to "data: {\"choices\":[{\"delta\":{\"content\":\"OK\"},\"finish_reason\":\"stop\"}]}\n\n"
            }
        }) { api -> assertTrue(api.checkHealth().isSuccess) }
        assertEquals(3, calls.size)
        assertEquals(JsonPrimitive(true), calls.last().payload["stream"])
        assertEquals(JsonPrimitive(128), calls.last().payload["max_completion_tokens"])
        exercise("/responses", reply = { _, _ -> 400 to "stream must be true" }) { api ->
            assertTrue(api.checkHealth().isFailure)
        }
        assertEquals(5, calls.size)
    }
}
