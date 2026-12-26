package com.lingchu.aichef.data

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object HttpClients {
    private const val MAX_RESPONSE_BYTES = 1_048_576L // 1 MiB

    val shared: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun executeCancellable(client: OkHttpClient, request: Request): Pair<Int, String> =
        suspendCancellableCoroutine { cont ->
            val call = client.newCall(request)
            cont.invokeOnCancellation {
                runCatching { call.cancel() }
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { resp ->
                            val body = resp.body
                            val text = if (body == null) {
                                ""
                            } else {
                                val src = body.source()
                                src.request(MAX_RESPONSE_BYTES + 1)
                                if (src.buffer.size > MAX_RESPONSE_BYTES) {
                                    if (cont.isActive) {
                                        cont.resumeWithException(IOException("服务端响应超出安全大小限制"))
                                    }
                                    return
                                }
                                src.buffer.readUtf8()
                            }
                            if (cont.isActive) cont.resume(resp.code to text)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                }
            })
        }
}

object EndpointValidator {
    private val ipv4Regex = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    fun isLoopbackHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "127.0.0.1" || h == "localhost" || h == "::1"
    }

    fun isPrivateLanIpv4(host: String): Boolean {
        val m = ipv4Regex.matchEntire(host) ?: return false
        val octets = m.groupValues.drop(1).map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return a == 10 ||
            a == 127 ||
            (a == 192 && b == 168) ||
            (a == 172 && b in 16..31) ||
            (a == 100 && b in 64..127) // Tailscale / CGNAT
    }

    fun parseAndValidateLocalBackend(rawUrl: String, debug: Boolean = com.lingchu.aichef.BuildConfig.DEBUG): HttpUrl {
        val clean = rawUrl.trim()
        require(clean.isNotEmpty() && !clean.contains('?') && !clean.contains('#')) {
            "后端地址格式不正确（请勿包含参数或 #）"
        }
        val parsed = clean.toHttpUrlOrNull() ?: throw IllegalArgumentException("后端 URL 无法解析")
        require(parsed.username.isEmpty() && parsed.password.isEmpty()) { "URL 中不允许包含账号密码" }
        val host = parsed.host
        require(host.isNotEmpty()) { "后端主机名不能为空" }
        if (!parsed.isHttps && !isLoopbackHost(host) && !(debug && isPrivateLanIpv4(host))) {
            throw IllegalArgumentException(if (debug) "公网地址必须使用 HTTPS" else "正式版请使用 HTTPS 或 USB 本机回环地址")
        }
        return parsed.newBuilder().query(null).fragment(null).build()
    }

    fun parseAndValidateDirectApi(rawUrl: String): HttpUrl {
        val clean = rawUrl.trim()
        require(clean.isNotEmpty() && !clean.contains('?') && !clean.contains('#')) {
            "直连 Base URL 格式不正确（请勿包含 ? 或 #）"
        }
        val parsed = clean.toHttpUrlOrNull() ?: throw IllegalArgumentException("直连 Base URL 无法解析")
        require(parsed.username.isEmpty() && parsed.password.isEmpty()) { "URL 中不允许包含账号密码" }
        val host = parsed.host
        require(host.isNotEmpty()) { "直连主机名不能为空" }
        if (!parsed.isHttps && !isLoopbackHost(host)) {
            throw IllegalArgumentException("安全限制：非本机地址必须使用 https://")
        }
        return parsed.newBuilder().query(null).fragment(null).build()
    }

    fun appendPath(base: HttpUrl, relativePath: String): HttpUrl =
        base.newBuilder()
            .apply {
                relativePath.trim('/').split('/').filter { it.isNotEmpty() }.forEach { addPathSegment(it) }
            }
            .build()
}

class LocalBackendGateway(
    private val configSnapshot: ConnectionConfig,
    private val client: OkHttpClient = HttpClients.shared
) : ChefGateway {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun validatedBase(): HttpUrl = EndpointValidator.parseAndValidateLocalBackend(configSnapshot.backendUrl)

    private fun Request.Builder.attachLanToken(): Request.Builder {
        val tok = configSnapshot.lanToken.trim()
        if (tok.isNotEmpty()) {
            header("X-Chef-Token", tok)
        }
        return this
    }

    private fun parseError(bodyText: String?, fallback: String): ApiErrorDetail {
        if (bodyText.isNullOrBlank()) return ApiErrorDetail(message = fallback, retryable = true)
        return runCatching {
            json.decodeFromString<ApiErrorResponse>(bodyText).error
        }.getOrElse { ApiErrorDetail(message = fallback, retryable = true) }
    }

    override suspend fun checkHealth(): Result<HealthInfo> = runCatching {
        val base = validatedBase()
        val endpoint = EndpointValidator.appendPath(base, "api/v1/ready")
        val req = Request.Builder().url(endpoint).attachLanToken().get().build()
        val (code, text) = HttpClients.executeCancellable(client, req)
        when (code) {
            401, 403 -> error("服务可达，访问口令缺失或不正确")
            503 -> error("服务已授权，请在电脑后端检查模型配置")
            404 -> {
                val ping = Request.Builder().url(EndpointValidator.appendPath(base, "healthz")).get().build()
                val (status, body) = HttpClients.executeCancellable(client, ping)
                val info = runCatching { json.decodeFromString<HealthInfo>(body) }.getOrNull()
                check(status == 200 && info?.service == "lingchu-backend" && info.status == "ok") {
                    "请检查地址是否为灵厨后端"
                }
                return@runCatching checkNotNull(info)
            }
        }
        check(code in 200..299) { "连接检查未通过，请核对后端地址和口令 ($code)" }
        val info = runCatching { json.decodeFromString<HealthInfo>(text) }.getOrNull()
        check(info != null && info.service == "lingchu-backend" && info.status == "ready" && info.model.isNotBlank()) {
            "服务可达，但响应格式不正确，请核对后端地址"
        }
        info
    }

    override suspend fun recognizeIngredients(jpegBytes: ByteArray): Result<List<RecognizedItem>> = runCatching {
        val url = EndpointValidator.appendPath(validatedBase(), "api/v1/ingredients/recognize")
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "image",
                "ingredients.jpg",
                jpegBytes.toRequestBody("image/jpeg".toMediaType())
            )
            .build()
        val req = Request.Builder().url(url).attachLanToken().post(body).build()
        val (code, text) = HttpClients.executeCancellable(client, req)
        if (code !in 200..299) {
            throw IllegalStateException(parseError(text, "食材识别失败 ($code)").message)
        }
        PantryCatalog.cleanRecognized(json.decodeFromString<RecognizeResponse>(text).items)
    }

    override suspend fun suggestDishes(search: DishSearchRequest): List<DishIdea> =
        json.decodeFromString<IdeasPayload>(searchPost("ideas", json.encodeToString(search))).ideas

    @kotlinx.serialization.Serializable
    private data class IdeasPayload(val ideas: List<DishIdea>)

    override suspend fun generateDishes(request: DishGenerationRequest): List<Recipe> =
        json.decodeFromString<RecommendResponse>(searchPost("generate", json.encodeToString(request))).recipes

    private suspend fun searchPost(stage: String, payload: String): String {
        val url = EndpointValidator.appendPath(validatedBase(), "api/v1/recipes/search/$stage")
        val req = Request.Builder().url(url).attachLanToken().post(payload.toRequestBody(jsonMediaType)).build()
        val (code, text) = HttpClients.executeCancellable(client, req)
        if (code == 404) error("请更新灵厨后端以启用 AI 搜菜")
        if (code !in 200..299) error(parseError(text, "AI 搜菜暂时不可用").message)
        return text
    }

    override suspend fun recommendRecipes(
        ingredients: List<IngredientInput>,
        profile: UserProfile,
        comboMode: MealComboMode,
        excludeTitles: List<String>,
        tasteSummary: TastePreferenceSummary?,
        customNote: String
    ): Result<List<Recipe>> = runCatching {
        val url = EndpointValidator.appendPath(validatedBase(), "api/v1/recipes/recommend")
        val (cleanNote, effectiveProfile) = CustomNoteResolver.applyToProfile(profile, customNote)
        val payload = json.encodeToString(
            RecommendRequest(
                ingredients = ingredients,
                profile = effectiveProfile,
                comboMode = comboMode.label,
                excludeTitles = excludeTitles,
                tastePreferences = tasteSummary?.toPreferenceTokens().orEmpty(),
                customNote = cleanNote.ifBlank { null }
            )
        )
        val req = Request.Builder()
            .url(url)
            .attachLanToken()
            .post(payload.toRequestBody(jsonMediaType))
            .build()
        val (code, text) = HttpClients.executeCancellable(client, req)
        if (code !in 200..299) {
            throw IllegalStateException(parseError(text, "菜谱推荐失败 ($code)").message)
        }
        val decoded = json.decodeFromString<RecommendResponse>(text)
        SafetyFilter.filterAndScore(decoded.recipes, effectiveProfile, ingredients, comboMode, excludeTitles)
    }

    override fun streamChefAsk(request: ChefAskRequest): Flow<StreamEvent> = callbackFlow {
        val url = runCatching { EndpointValidator.appendPath(validatedBase(), "api/v1/chef/ask/stream") }
            .getOrElse { err ->
                trySend(StreamEvent.Error(err.message ?: "后端地址无效", retryable = false))
                close()
                return@callbackFlow
            }
        val payload = json.encodeToString(request)
        val httpReq = Request.Builder()
            .url(url)
            .attachLanToken()
            .header("Accept", "text/event-stream")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        var finished = false
        val factory = EventSources.createFactory(client)
        val listener = object : EventSourceListener() {
            override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                when (type) {
                    "delta" -> {
                        val parsed = runCatching { json.decodeFromString<Map<String, String>>(data) }.getOrNull()
                        val txt = parsed?.get("text")
                        if (txt == null) {
                            finished = true
                            trySend(StreamEvent.Error("流式增量数据包格式异常", retryable = true))
                            eventSource.cancel()
                            close()
                            return
                        }
                        if (txt.isNotEmpty() && trySend(StreamEvent.Delta(txt)).isFailure) {
                            finished = true
                            eventSource.cancel()
                            close()
                        }
                    }
                    "done" -> {
                        finished = true
                        val rid = runCatching {
                            json.decodeFromString<Map<String, String>>(data)["request_id"]
                        }.getOrNull()
                        if (rid == null) {
                            trySend(StreamEvent.Error("流式结束帧格式异常", retryable = true))
                        } else {
                            trySend(StreamEvent.Done(rid))
                        }
                        close()
                    }
                    "error" -> {
                        finished = true
                        val detail = runCatching {
                            json.decodeFromString<ApiErrorDetail>(data)
                        }.getOrElse { ApiErrorDetail(message = "回答生成中断，请重试", retryable = true) }
                        trySend(StreamEvent.Error(detail.message, retryable = detail.retryable))
                        close()
                    }
                }
            }

            override fun onClosed(eventSource: EventSource) {
                if (!finished) {
                    trySend(StreamEvent.Error("连接提前关闭，回答未完整接收", retryable = true))
                    close()
                }
            }

            override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                if (!finished) {
                    val bodyErr = runCatching { response?.body?.string() }.getOrNull()
                    val detail = parseError(bodyErr, t?.message ?: "网络请求失败")
                    trySend(StreamEvent.Error(detail.message, retryable = detail.retryable))
                    close()
                }
            }
        }

        val eventSource = factory.newEventSource(httpReq, listener)
        awaitClose {
            eventSource.cancel()
        }
    }.buffer(Channel.BUFFERED)
}
