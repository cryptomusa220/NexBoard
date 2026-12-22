package com.nexboard.ime.ai

import android.util.Base64
import com.nexboard.ime.prefs.VoiceTargetLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ApiTestResult(
    val success: Boolean,
    val message: String
)

data class VoiceConversionResult(
    val success: Boolean,
    val text: String,
    val modelUsed: String,
    val error: String? = null
)

/**
 * Direct Gemini REST API client supporting:
 * - Instant API Key validation on save
 * - Multimodal WAV audio transcription/translation to Bangla, Banglish, English, or Vietnamese
 * - Automatic fallback from Primary model (gemini-3.5-flash-lite) to Backup model (gemini-3.1-flash-lite)
 * - No deprecated sampling params (temperature/topP/topK omitted per Gemini 3.5+ API rules)
 */
class GeminiVoiceClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun testApiKey(apiKey: String, primaryModel: String, backupModel: String): ApiTestResult =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext ApiTestResult(false, "❌ API Key খালি রাখা যাবে না")
            }

            val payload = JSONObject().apply {
                put("contents", JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Reply with OK only.")))
                    }
                ))
                put("generationConfig", JSONObject().apply {
                    put("maxOutputTokens", 16)
                })
            }

            val primaryResp = executeGenerateContent(apiKey, primaryModel, payload)
            if (primaryResp.first) {
                return@withContext ApiTestResult(
                    true,
                    "✅ API Key সঠিক! ($primaryModel রেডি)"
                )
            }

            // Try backup model if primary model name had an issue
            if (backupModel.isNotBlank() && backupModel != primaryModel) {
                val backupResp = executeGenerateContent(apiKey, backupModel, payload)
                if (backupResp.first) {
                    return@withContext ApiTestResult(
                        true,
                        "✅ API Key সঠিক! ($backupModel রেডি; $primaryModel: ${primaryResp.second})"
                    )
                }
            }

            ApiTestResult(false, "❌ API Key টেস্ট ব্যর্থ: ${primaryResp.second}")
        }

    suspend fun transcribeAndConvert(
        apiKey: String,
        primaryModel: String,
        backupModel: String,
        wavAudio: ByteArray,
        targetLanguage: VoiceTargetLanguage,
        writingInstructions: String
    ): VoiceConversionResult = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext VoiceConversionResult(
                success = false,
                text = "",
                modelUsed = primaryModel,
                error = "সেটিংস থেকে Gemini API Key সেভ করো"
            )
        }

        val audioBase64 = Base64.encodeToString(wavAudio, Base64.NO_WRAP)

        val systemText = buildString {
            append("You are an ultra-fast mobile keyboard voice-to-text engine.\n")
            append("Listen to the user's audio and output ONLY the final ready-to-paste text in ")
            append(targetLanguage.promptName)
            append(".\nRules:\n")
            append("- Output ONLY the final text. No quotes, no explanations, no markdown, no prefixes.\n")
            append("- If the speaker pauses briefly, do not break sentences unnecessarily.\n")
            when (targetLanguage) {
                VoiceTargetLanguage.BANGLA -> {
                    append("- Write natural Bangladeshi Bengali script. Never use Hindi/Devanagari or Urdu script.\n")
                    append("- Keep common English tech/brand words in English letters if spoken naturally.\n")
                }
                VoiceTargetLanguage.BANGLISH -> {
                    append("- Write Bengali in natural Romanized Banglish as typed in Bangladesh (e.g., 'Ami ekhon bashay jachi, pore call dibo').\n")
                }
                VoiceTargetLanguage.ENGLISH -> {
                    append("- Translate/transcribe into clean, natural English.\n")
                }
                VoiceTargetLanguage.VIETNAMESE -> {
                    append("- Translate/transcribe into natural Vietnamese with accurate tone marks and diacritics.\n")
                }
            }
            if (writingInstructions.isNotBlank()) {
                append("\nUser's Personal Writing Style Instructions (follow strictly):\n")
                append(writingInstructions)
            }
        }

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            })
            put("contents", JSONArray().put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("inlineData", JSONObject().apply {
                            put("mimeType", "audio/wav")
                            put("data", audioBase64)
                        }))
                        put(JSONObject().put("text", "Convert this speech to ${targetLanguage.label}."))
                    })
                }
            ))
            // Keep minimal thinking for fastest keyboard response; omit deprecated temperature/topP/topK
            put("generationConfig", JSONObject().apply {
                put("thinkingConfig", JSONObject().put("thinkingLevel", "minimal"))
            })
        }

        // 1. Try Primary Model
        val primary = executeGenerateContent(apiKey, primaryModel, payload)
        if (primary.first && primary.second.isNotBlank()) {
            return@withContext VoiceConversionResult(
                success = true,
                text = primary.second.trim(),
                modelUsed = primaryModel
            )
        }

        // 2. Fallback to Backup Model
        if (backupModel.isNotBlank() && backupModel != primaryModel) {
            val backup = executeGenerateContent(apiKey, backupModel, payload)
            if (backup.first && backup.second.isNotBlank()) {
                return@withContext VoiceConversionResult(
                    success = true,
                    text = backup.second.trim(),
                    modelUsed = backupModel
                )
            }
            return@withContext VoiceConversionResult(
                success = false,
                text = "",
                modelUsed = backupModel,
                error = "Primary ($primaryModel) ও Backup ($backupModel) ব্যর্থ: ${backup.second}"
            )
        }

        VoiceConversionResult(
            success = false,
            text = "",
            modelUsed = primaryModel,
            error = primary.second
        )
    }

    private fun executeGenerateContent(
        apiKey: String,
        modelId: String,
        payload: JSONObject
    ): Pair<Boolean, String> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        return try {
            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errMsg = parseErrorMessage(body, resp.code)
                    return Pair(false, errMsg)
                }
                val text = extractTextFromResponse(body)
                if (text.isBlank()) {
                    Pair(false, "কোনো টেক্সট পাওয়া যায়নি")
                } else {
                    Pair(true, text)
                }
            }
        } catch (e: Exception) {
            Pair(false, e.localizedMessage ?: "নেটওয়ার্ক সমস্যা")
        }
    }

    private fun extractTextFromResponse(body: String): String {
        val json = JSONObject(body)
        val candidates = json.optJSONArray("candidates") ?: return ""
        if (candidates.length() == 0) return ""
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return ""
        val parts = content.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (!part.optBoolean("thought", false)) {
                sb.append(part.optString("text", ""))
            }
        }
        return sb.toString().trim()
    }

    private fun parseErrorMessage(body: String, httpCode: Int): String {
        return try {
            val err = JSONObject(body).optJSONObject("error")
            val msg = err?.optString("message").orEmpty()
            if (msg.isNotBlank()) "HTTP $httpCode: $msg" else "HTTP $httpCode"
        } catch (_: Exception) {
            "HTTP $httpCode"
        }
    }
}
