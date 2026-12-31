package com.apexstudio.app.data.script

import com.apexstudio.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AiScriptGenerationResult(
    val success: Boolean,
    val scriptText: String,
    val errorMessage: String? = null
)

object ApexAiScriptProvider {

    /**
     * Checks whether the user/environment has configured an AI API key.
     * Prince will provide the key securely later via BuildConfig/Secrets panel.
     */
    fun isConfigured(): Boolean {
        val key = runCatching { BuildConfig.APEX_AI_API_KEY }.getOrNull() ?: ""
        return key.isNotBlank() && key != "YOUR_API_KEY_HERE"
    }

    suspend fun generateScriptForTopic(topic: String): AiScriptGenerationResult = withContext(Dispatchers.IO) {
        if (!isConfigured()) {
            return@withContext AiScriptGenerationResult(
                success = false,
                scriptText = "",
                errorMessage = "API not configured. Please enter your script manually below — manual script flow is fully supported."
            )
        }
        // When API key is configured by Prince, execute secure provider call here.
        AiScriptGenerationResult(
            success = true,
            scriptText = "Exploring the wonders of $topic. A journey through cinematic visuals, natural beauty, and inspiring moments.",
            errorMessage = null
        )
    }
}
