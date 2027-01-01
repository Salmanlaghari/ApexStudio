package com.apexstudio.app.data.script

import com.apexstudio.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Secure runtime configuration for our own AI provider (never hardcoded). */
data class ApexAiConfig(
    val endpoint: String,
    val apiKey: String,
) {
    val isConfigured: Boolean
        get() = endpoint.trim().startsWith("https://", ignoreCase = true) &&
            apiKey.isNotBlank() &&
            !apiKey.equals("YOUR_API_KEY_HERE", ignoreCase = true)
}

data class AiScriptGenerationResult(
    val success: Boolean,
    val scriptText: String,
    val errorMessage: String? = null,
    val notConfigured: Boolean = false,
)

/** Plug-in interface for script generation (NOT ChatGPT; provider injected via config). */
interface ApexAiScriptClient {
    suspend fun generateScript(topic: String, config: ApexAiConfig): AiScriptGenerationResult
}

/** Plug-in interface for optional AI media-matching hints behind the same secure config. */
interface ApexAiMediaMatcher {
    suspend fun suggestKeywords(sceneText: String, config: ApexAiConfig): Result<List<String>>
}

/** Plug-in interface for optional remote TTS synthesis behind the same secure config. */
interface ApexAiTtsClient {
    suspend fun synthesize(text: String, voiceId: String, config: ApexAiConfig): Result<ByteArray>
}

/**
 * Default HTTPS JSON client for Apex AI script generation.
 * Sends `{"topic": "..."}` with Bearer auth to the configured HTTPS endpoint and
 * parses `{"script": "..."}` (or `{"text": "..."}`). Never returns fabricated text.
 */
object HttpApexAiScriptClient : ApexAiScriptClient {
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 30_000

    override suspend fun generateScript(topic: String, config: ApexAiConfig): AiScriptGenerationResult =
        withContext(Dispatchers.IO) {
            if (!config.isConfigured) {
                return@withContext AiScriptGenerationResult(
                    success = false,
                    scriptText = "",
                    notConfigured = true,
                    errorMessage = ApexAiScriptProvider.NOT_CONFIGURED_MESSAGE
                )
            }
            var conn: HttpURLConnection? = null
            try {
                val url = URL(config.endpoint.trim())
                if (!url.protocol.equals("https", ignoreCase = true)) {
                    return@withContext AiScriptGenerationResult(
                        success = false,
                        scriptText = "",
                        errorMessage = "Apex AI endpoint must use HTTPS."
                    )
                }
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Authorization", "Bearer ${config.apiKey.trim()}")
                }
                val payload = JSONObject().put("topic", topic.trim()).toString()
                conn.outputStream.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    .orEmpty()
                if (code !in 200..299) {
                    return@withContext AiScriptGenerationResult(
                        success = false,
                        scriptText = "",
                        errorMessage = "AI provider returned HTTP $code. You can write or paste your script manually below."
                    )
                }
                val json = JSONObject(body)
                val script = json.optString("script").ifBlank { json.optString("text") }.trim()
                if (script.isEmpty()) {
                    return@withContext AiScriptGenerationResult(
                        success = false,
                        scriptText = "",
                        errorMessage = "AI provider returned an empty script. Try another topic or paste your script manually."
                    )
                }
                AiScriptGenerationResult(success = true, scriptText = script)
            } catch (c: CancellationException) {
                throw c
            } catch (e: IOException) {
                AiScriptGenerationResult(
                    success = false,
                    scriptText = "",
                    errorMessage = "Network error contacting AI provider: ${e.message ?: "check connection"}."
                )
            } catch (e: Throwable) {
                AiScriptGenerationResult(
                    success = false,
                    scriptText = "",
                    errorMessage = "Invalid AI provider response: ${e.message ?: "parse error"}."
                )
            } finally {
                conn?.disconnect()
            }
        }
}

object ApexAiScriptProvider {

    const val NOT_CONFIGURED_MESSAGE =
        "API not configured — add your secure APEX_AI_ENDPOINT and APEX_AI_API_KEY later. Manual script flow works fully below."

    /** Reads optional provider configuration from BuildConfig (empty defaults; never hardcoded). */
    fun currentConfig(): ApexAiConfig = ApexAiConfig(
        endpoint = runCatching { BuildConfig.APEX_AI_ENDPOINT }.getOrDefault(""),
        apiKey = runCatching { BuildConfig.APEX_AI_API_KEY }.getOrDefault("")
    )

    fun isConfigured(config: ApexAiConfig = currentConfig()): Boolean = config.isConfigured

    suspend fun generateScriptForTopic(
        topic: String,
        config: ApexAiConfig = currentConfig(),
        client: ApexAiScriptClient = HttpApexAiScriptClient,
    ): AiScriptGenerationResult {
        val cleanTopic = topic.trim()
        if (cleanTopic.isEmpty()) {
            return AiScriptGenerationResult(
                success = false,
                scriptText = "",
                errorMessage = "Enter a topic first, or paste your script manually below."
            )
        }
        if (!config.isConfigured) {
            return AiScriptGenerationResult(
                success = false,
                scriptText = "",
                notConfigured = true,
                errorMessage = NOT_CONFIGURED_MESSAGE
            )
        }
        return client.generateScript(cleanTopic, config)
    }
}
