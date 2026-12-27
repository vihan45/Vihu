package com.freefall.android.agent

import com.freefall.android.Provider
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class LlmClient(
    private val provider: Provider,
    private val apiKey: String,
    private val modelId: String
) {
    fun nextAction(systemPrompt: String, userPrompt: String): String {
        val cleanKey = apiKey.trim()
        val cleanModel = modelId.replace(" ", "").trim()
        require(cleanKey.isNotBlank()) { "API key is empty. Open Princess and add your key." }
        return when (provider) {
            Provider.GEMINI -> callGemini(systemPrompt, userPrompt, cleanKey, cleanModel)
            Provider.OPENROUTER -> callOpenRouter(systemPrompt, userPrompt, cleanKey, cleanModel)
        }
    }

    private fun callGemini(
        systemPrompt: String,
        userPrompt: String,
        cleanKey: String,
        cleanModel: String
    ): String {
        val url = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$cleanKey"
        )
        val body = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            })
        }

        val resp = postJsonWithRetry(url, body.toString(), emptyMap())
        val root = JSONObject(resp)
        val candidates = root.getJSONArray("candidates")
        val content = candidates.getJSONObject(0).getJSONObject("content")
        return content.getJSONArray("parts").getJSONObject(0).getString("text")
    }

    private fun callOpenRouter(
        systemPrompt: String,
        userPrompt: String,
        cleanKey: String,
        cleanModel: String
    ): String {
        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        // Do NOT force response_format=json_object because some free models reject it.
        val body = JSONObject().apply {
            put("model", cleanModel.ifBlank { "openrouter/free" })
            put("temperature", 0.1)
            put("max_tokens", 300)
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }
        val headers = mapOf(
            "Authorization" to "Bearer $cleanKey",
            "HTTP-Referer" to "https://github.com/vihan45/Vihu",
            "X-Title" to "Princess"
        )
        val resp = postJsonWithRetry(url, body.toString(), headers)
        val root = JSONObject(resp)
        val message = root.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
        val text = message.optString("content", "").trim()
        if (text.isBlank()) {
            throw IllegalStateException("Empty AI reply. Try again.")
        }
        return text
    }

    private fun postJsonWithRetry(
        url: URL,
        payload: String,
        headers: Map<String, String>
    ): String {
        var lastError: Throwable? = null
        for (attempt in 1..2) {
            try {
                return postJson(url, payload, headers)
            } catch (t: Throwable) {
                lastError = t
                if (attempt == 1) {
                    Thread.sleep(1200)
                }
            }
        }
        throw lastError ?: IllegalStateException("Network error")
    }

    private fun postJson(url: URL, payload: String, headers: Map<String, String>): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 45000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: $text")
            }
            text
        } finally {
            conn.disconnect()
        }
    }
}
