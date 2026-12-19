package com.androidwalesir.accuratemoneytracker.ai

import android.content.Context
import com.androidwalesir.accuratemoneytracker.core.security.SecretBox
import com.androidwalesir.accuratemoneytracker.data.prefs.UserPrefsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** Cloud vendors for the user's own API key. */
enum class CloudVendor(val defaultModel: String, val defaultUrl: String, val keyPage: String?) {
    /** One key for many companies' models. "openrouter/free" picks a working free model by itself. */
    OPENROUTER("openrouter/free", "https://openrouter.ai/api/v1", "https://openrouter.ai/keys"),
    GEMINI("gemini-flash-latest", "https://generativelanguage.googleapis.com/v1beta", "https://aistudio.google.com/apikey"),
    OPENAI("gpt-5-mini", "https://api.openai.com/v1", "https://platform.openai.com/api-keys"),
    ANTHROPIC("claude-opus-5-5", "https://api.anthropic.com/v1", "https://platform.claude.com/settings/keys"),
    /** Any other server with an OpenAI-style /chat/completions endpoint; the user types its address. */
    OPENAI_COMPATIBLE("openai/gpt-5-mini", "https://openrouter.ai/api/v1", null);

    companion object {
        fun of(name: String?) = entries.firstOrNull { it.name == name } ?: OPENROUTER

        /** The saved choice. OpenRouter used to be set up as a compatible server. */
        fun of(name: String?, baseUrl: String) =
            of(name).let { if (it == OPENAI_COMPATIBLE && (baseUrl.isBlank() || "openrouter.ai" in baseUrl)) OPENROUTER else it }
    }
}

/**
 * The API key, encrypted with an AES-GCM key that lives in the Android Keystore (it can't be read out of
 * the device). Stored in its own preferences file: not in DataStore, so app backups never include it.
 */
@Singleton
class AiKeyStore @Inject constructor(@ApplicationContext context: Context) {
    private val box = SecretBox(context, "ai_secret", "ai_api_key")
    fun save(apiKey: String) = box.save(apiKey.trim())
    fun load(): String? = box.load()
    fun has(): Boolean = box.has()
    fun clear() = box.clear()
}

/**
 * The user's own key for Gemini, OpenAI, Anthropic or an OpenAI-compatible server. Plain HTTPS, one request
 * per job; prompts carry only what the job needs (see [AiTasks]). Never used for bank messages.
 */
@Singleton
class ByoKeyProvider @Inject constructor(
    private val prefs: UserPrefsRepository,
    private val keys: AiKeyStore,
) : AiProvider {
    override val id = AiProviderId.CLOUD
    override val onDevice = false
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun isReady(): Boolean = prefs.prefs.first().ai.cloudEnabled && keys.has()

    override suspend fun complete(request: AiRequest): String {
        val ai = prefs.prefs.first().ai
        val vendor = CloudVendor.of(ai.cloudVendor, ai.cloudBaseUrl)
        val key = keys.load() ?: throw IOException("No API key")
        val model = ai.cloudModel.ifBlank { if (ai.cloudVendor == CloudVendor.OPENAI_COMPATIBLE.name) CloudVendor.OPENAI_COMPATIBLE.defaultModel else vendor.defaultModel }
        val base = ai.cloudBaseUrl.ifBlank { vendor.defaultUrl }.trimEnd('/')
        return withContext(Dispatchers.IO) {
            when (vendor) {
                CloudVendor.GEMINI -> gemini(base, model, key, request)
                CloudVendor.ANTHROPIC -> anthropic(base, model, key, request)
                CloudVendor.OPENAI, CloudVendor.OPENROUTER, CloudVendor.OPENAI_COMPATIBLE -> openAi(base, model, key, request)
            }
        }
    }

    private fun gemini(base: String, model: String, key: String, r: AiRequest): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") { putJsonArray("parts") { add(buildJsonObject { put("text", r.system) }) } }
            putJsonArray("contents") {
                add(buildJsonObject { put("role", "user"); putJsonArray("parts") { add(buildJsonObject { put("text", r.plainPrompt()) }) } })
            }
            putJsonObject("generationConfig") { put("responseMimeType", "application/json"); put("maxOutputTokens", r.maxTokens * 4 + 256) }
        }
        val res = post("$base/models/$model:generateContent", body, mapOf("x-goog-api-key" to key))
        val parts = res["candidates"].arr().firstOrNull()?.obj()?.get("content")?.obj()?.get("parts").arr()
        return parts.mapNotNull { it.obj()?.get("text")?.prim() }.joinToString("").ifEmpty { throw IOException("Empty reply") }
    }

    private fun openAi(base: String, model: String, key: String, r: AiRequest): String {
        val body = buildJsonObject {
            put("model", model)
            putJsonArray("messages") {
                add(buildJsonObject { put("role", "system"); put("content", r.system) })
                add(buildJsonObject { put("role", "user"); put("content", r.plainPrompt()) })
            }
            putJsonObject("response_format") { put("type", "json_object") }
        }
        val res = post("$base/chat/completions", body, mapOf("Authorization" to "Bearer $key"))
        return res["choices"].arr().firstOrNull()?.obj()?.get("message")?.obj()?.get("content")?.prim() ?: throw IOException("Empty reply")
    }

    /** Messages API with structured output; server-side fallback is on, so a refused request is retried on another model. */
    private fun anthropic(base: String, model: String, key: String, r: AiRequest): String {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 4096)
            put("system", r.system)
            putJsonArray("messages") { add(buildJsonObject { put("role", "user"); put("content", r.prompt) }) }
            putJsonObject("output_config") {
                put("effort", "low")
                putJsonObject("format") { put("type", "json_schema"); put("schema", r.schema) }
            }
            put("fallbacks", "default")
        }
        val res = post(
            "$base/messages", body,
            mapOf("x-api-key" to key, "anthropic-version" to "2026-10-21", "anthropic-beta" to "server-side-fallback-2026-07-01"),
        )
        if (res["stop_reason"]?.prim() == "refusal") throw IOException("Declined")
        return res["content"].arr().mapNotNull { b -> b.obj()?.takeIf { it["type"]?.prim() == "text" }?.get("text")?.prim() }
            .joinToString("").ifEmpty { throw IOException("Empty reply") }
    }

    private fun post(url: String, body: JsonObject, headers: Map<String, String>): JsonObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 90_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                // Only the vendor's short error message; never echo the key or the request.
                val msg = runCatching { json.parseToJsonElement(text).jsonObject["error"]?.let { e -> e.obj()?.get("message")?.prim() ?: e.prim() } }.getOrNull()
                throw IOException("HTTP $code${msg?.let { ": " + it.take(160) } ?: ""}")
            }
            return json.parseToJsonElement(text).jsonObject
        } finally {
            conn.disconnect()
        }
    }

    private fun kotlinx.serialization.json.JsonElement?.arr(): List<kotlinx.serialization.json.JsonElement> = (this as? JsonArray) ?: emptyList()
    private fun kotlinx.serialization.json.JsonElement?.obj(): JsonObject? = this as? JsonObject
    private fun kotlinx.serialization.json.JsonElement?.prim(): String? = (this as? JsonPrimitive)?.contentOrNull
}
