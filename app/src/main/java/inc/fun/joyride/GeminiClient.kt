package inc.`fun`.joyride

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

/** Minimal Gemini REST client. Call from a coroutine; API keys must not be hard-coded. */
internal class GeminiClient(
    private val apiKey: String,
    private val model: String = DEFAULT_MODEL,
) {
    init {
        require(apiKey.isNotBlank()) { "Gemini API key is empty" }
        require(model.matches(Regex("[A-Za-z0-9._-]{1,100}"))) { "Invalid Gemini model name" }
    }

    suspend fun generateText(prompt: String): String = withContext(Dispatchers.IO) {
        require(prompt.isNotBlank()) { "Prompt is empty" }
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        request(parts)
    }

    /** Analyze one JPEG/PNG screenshot supplied by the app's user-approved screen capture. */
    suspend fun analyzeImage(prompt: String, imageBytes: ByteArray, mimeType: String = "image/jpeg"): String =
        withContext(Dispatchers.IO) {
            require(prompt.isNotBlank()) { "Prompt is empty" }
            require(imageBytes.isNotEmpty()) { "Image is empty" }
            require(mimeType == "image/jpeg" || mimeType == "image/png" || mimeType == "image/webp") {
                "Unsupported image type"
            }
            val parts = JSONArray()
                .put(JSONObject().put("text", prompt))
                .put(JSONObject().put("inlineData", JSONObject()
                    .put("mimeType", mimeType)
                    .put("data", Base64.encodeToString(imageBytes, Base64.NO_WRAP))))
            request(parts)
        }

    private fun request(parts: JSONArray): String {
        val endpoint = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
        val connection = (endpoint.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            val body = JSONObject()
                .put("contents", JSONArray().put(JSONObject()
                    .put("role", "user")
                    .put("parts", parts)))
                .put("generationConfig", JSONObject().put("temperature", 0.4))

            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            val json = runCatching { JSONObject(response) }.getOrElse {
                throw GeminiApiException("Gemini returned an unreadable response (HTTP $status)")
            }
            if (status !in 200..299) {
                val message = json.optJSONObject("error")?.optString("message")
                    ?.takeIf { it.isNotBlank() } ?: "HTTP $status"
                throw GeminiApiException(message, status)
            }
            val candidates = json.optJSONArray("candidates")
                ?: throw GeminiApiException("Gemini returned no candidates")
            val content = candidates.optJSONObject(0)?.optJSONObject("content")
                ?: throw GeminiApiException("Gemini returned an empty answer")
            val responseParts = content.optJSONArray("parts") ?: JSONArray()
            val answer = buildString {
                for (index in 0 until responseParts.length()) {
                    responseParts.optJSONObject(index)?.optString("text")
                        ?.takeIf { it.isNotBlank() }?.let { append(it) }
                }
            }.trim()
            if (answer.isBlank()) throw GeminiApiException("Gemini returned no text answer")
            answer
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        // Keep this configurable; model availability can vary by API key and region.
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    }
}

internal class GeminiApiException(message: String, val httpStatus: Int? = null) :
    Exception(message)
