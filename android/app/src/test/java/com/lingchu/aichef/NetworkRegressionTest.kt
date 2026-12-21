package com.lingchu.aichef

import com.lingchu.aichef.data.*
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.toList
import okhttp3.Call
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Test

class NetworkRegressionTest {
    private fun Socket.readRequest() {
        soTimeout = 4_000
        val reader = getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val headers = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
        val length = headers.firstOrNull { it.startsWith("Content-Length:", true) }
            ?.substringAfter(":")?.trim()?.toInt() ?: 0
        repeat(length) { reader.read() }
    }

    private fun Socket.reply(type: String, body: String) {
        val out = getOutputStream()
        val header = "HTTP/1.1 200 OK\r\nContent-Type: " + type + "\r\nConnection: close\r\n\r\n"
        out.write((header + body).toByteArray())
        out.flush()
    }

    @Test fun htmlIsNotAValidModelAndCancellationReleasesTheStalledSocket() = runBlocking {
        val server = ServerSocket().apply { bind(InetSocketAddress("127.0.0.1", 0)) }
        val holdFirst = CountDownLatch(1)
        val worker = thread(isDaemon = true) {
            try {
                server.accept().use { socket ->
                    socket.readRequest()
                    socket.reply("text/html", "<html>not a model</html>")
                }
                server.accept().use { socket ->
                    socket.readRequest()
                    socket.reply("application/json", """{"output":[{"type":"message","content":[{"type":"output_text","text":"pong"}]}]}""")
                }
                val stalled = server.accept()
                stalled.readRequest()
                stalled.reply("text/event-stream", "data: {\"type\":\"response.output_text.delta\",\"delta\":\"first\"}\n\n")
                stalled.use {
                    server.accept().use { next ->
                        next.readRequest()
                        next.reply("text/event-stream", "data: {\"type\":\"response.output_text.delta\",\"delta\":\"second\"}\n\n" +
                            "data: {\"type\":\"response.completed\"}\n\n")
                    }
                    holdFirst.await(6, TimeUnit.SECONDS)
                }
            } catch (e: java.net.SocketException) {
                if (!server.isClosed) throw e
            }
        }
        val config = ConnectionConfig(mode = ConnectionMode.DIRECT_API,
            directBaseUrl = "http://127.0.0.1:" + server.localPort + "/v1",
            directApiKey = "local-synthetic-value", directModel = "gpt-6-offline-fixture")
        val live = AtomicReference<Call>()
        val client = OkHttpClient.Builder().eventListener(object : okhttp3.EventListener() {
            override fun callStart(call: Call) { live.set(call) }
        }).proxy(Proxy.NO_PROXY).readTimeout(6, TimeUnit.SECONDS).build()
        val cached = mutableListOf<DirectWireProtocol>()
        try {
            val gateway = DirectResponsesGateway(config, client, onProtocolResolved = { _, value -> cached.add(value) })
            assertTrue(gateway.checkHealth().isFailure)
            assertTrue(cached.isEmpty())
            assertTrue(gateway.checkHealth().isSuccess)
            assertEquals(listOf(DirectWireProtocol.RESPONSES), cached)
            val first = CompletableDeferred<Unit>()
            val running = launch(Dispatchers.Default) {
                gateway.streamChefAsk(ChefAskRequest("test")).collect {
                    if (it is StreamEvent.Delta && it.text == "first") first.complete(Unit)
                }
            }
            withTimeout(6_000) { first.await() }
            val firstCall = live.get()
            withTimeout(2_000) { running.cancelAndJoin() }
            assertTrue(firstCall.isCanceled())
            val retry = withTimeout(6_000) { gateway.streamChefAsk(ChefAskRequest("retry")).toList() }
            assertEquals(listOf("second"), retry.filterIsInstance<StreamEvent.Delta>().map { it.text })
            assertEquals(0, client.dispatcher.runningCallsCount())
        } finally {
            holdFirst.countDown()
            server.close()
            worker.join(2_000)
            client.dispatcher.executorService.shutdown()
            client.connectionPool.evictAll()
        }
    }
}
