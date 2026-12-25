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
        require(apiKey.isNotBlank()) { "API key is empty. Open Vihu and add your key." }
        return when (provider) {
            Provider.GEMINI -> callGemini(systemPrompt, userPrompt)
            Provider.OPENROUTER -> callOpenRouter(systemPrompt, userPrompt)
        }
    }

    private fun callGemini(systemPrompt: String, userPrompt: String): String {
        val url = URL(
            "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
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

        val resp = postJson(url, body.toString(), emptyMap())
        val root = JSONObject(resp)
        val candidates = root.getJSONArray("candidates")
        val content = candidates.getJSONObject(0).getJSONObject("content")
        return content.getJSONArray("parts").getJSONObject(0).getString("text")
    }

    private fun callOpenRouter(systemPrompt: String, userPrompt: String): String {
        val url = URL("https://openrouter.ai/api/v1/chat/completions")
        val body = JSONObject().apply {
            put("model", modelId)
            put("temperature", 0.2)
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", userPrompt))
            })
        }
        val headers = mapOf(
            "Authorization" to "Bearer $apiKey",
            "HTTP-Referer" to "https://github.com/vihu",
            "X-Title" to "Vihu"
        )
        val resp = postJson(url, body.toString(), headers)
        val root = JSONObject(resp)
        return root.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
    }

    private fun postJson(url: URL, payload: String, headers: Map<String, String>): String {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 30000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: $text")
            }
            text
        } finally {
            conn.disconnect()
        }
    }
}
