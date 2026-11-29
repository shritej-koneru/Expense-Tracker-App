package fm.mrc.expensetracker.ai

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

data class ChatTurn(val fromUser: Boolean, val text: String)

data class HttpResponse(val status: Int, val body: String)

/** The one network call, kept separate so tests can stand in for a provider. */
fun interface Transport {
    @Throws(IOException::class)
    fun send(
        url: String,
        headers: Map<String, String>,
        body: String?,
        timeoutMillis: Int
    ): HttpResponse
}

private const val MAX_RESPONSE_CHARS = 4_000_000

val HttpsTransport = Transport { url, headers, body, timeoutMillis ->
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = timeoutMillis
        // Never follow a redirect: it could carry the key to another server.
        connection.instanceFollowRedirects = false
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        if (body != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = connection.responseCode
        val stream = if (status < 400) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use { reader ->
            val out = StringBuilder()
            val buffer = CharArray(8192)
            while (out.length < MAX_RESPONSE_CHARS) {
                val count = reader.read(buffer)
                if (count < 0) break
                out.appendRange(buffer, 0, count)
            }
            out.toString()
        }
        HttpResponse(status, text.orEmpty())
    } finally {
        connection.disconnect()
    }
}

/** A failure with a message that is safe to show. It never contains the key. */
class AiException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { BAD_KEY, FORBIDDEN, RATE_LIMIT, NETWORK, TIMEOUT, MODEL, BAD_REPLY }
}

data class Connection(val model: String, val models: List<String>)

// Claude models that can re-run a declined request on another model by themselves.
private val CLAUDE_WITH_FALLBACKS = setOf(
    "claude-fable-5-2", "claude-fable-5-1", "claude-opus-5-5", "claude-opus-5",
    "claude-sonnet-5-5"
)

class AiClient(
    private val provider: AiProvider,
    private val apiKey: String,
    private val transport: Transport = HttpsTransport
) {
    private val anthropic = provider == AiProvider.ANTHROPIC

    private fun headers(): Map<String, String> =
        if (anthropic) mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01")
        else mapOf("Authorization" to "Bearer $apiKey")

    private fun request(
        path: String,
        body: JSONObject?,
        timeoutMillis: Int,
        extra: Map<String, String> = emptyMap()
    ): String {
        val response = try {
            transport.send(
                provider.baseUrl + path, headers() + extra, body?.toString(), timeoutMillis
            )
        } catch (e: SocketTimeoutException) {
            throw AiException(AiException.Kind.TIMEOUT, "${provider.label} took too long to reply.")
        } catch (e: IOException) {
            throw AiException(
                AiException.Kind.NETWORK,
                "Could not reach ${provider.label}. Check your internet connection."
            )
        } catch (e: IllegalArgumentException) {
            // Thrown for characters that cannot go in a header, such as a pasted line break.
            throw AiException(AiException.Kind.BAD_KEY, "That key contains invalid characters.")
        }
        if (response.status in 200..299) return response.body
        throw failure(response)
    }

    private fun failure(response: HttpResponse): AiException {
        val name = provider.label
        // Some providers report a wrong key as 400 rather than 401.
        val saysBadKey = response.status == 400 &&
            Regex("api.?key.{0,40}(not valid|invalid)|invalid.{0,20}api.?key", RegexOption.IGNORE_CASE)
                .containsMatchIn(response.body)
        return when {
            response.status == 401 || saysBadKey ->
                AiException(AiException.Kind.BAD_KEY, "$name rejected the API key.")
            response.status == 403 -> AiException(
                AiException.Kind.FORBIDDEN, "$name refused access. Check the key and its permissions."
            )
            response.status == 429 || response.status == 402 -> AiException(
                AiException.Kind.RATE_LIMIT,
                "$name says the limit or credit for this key is used up. Try again later."
            )
            else -> AiException(
                AiException.Kind.MODEL, "$name returned error ${response.status}."
            )
        }
    }

    fun listModels(): List<String> {
        val body = request(if (anthropic) "/models?limit=1000" else "/models", null, 20_000)
        return try {
            val data = JSONObject(body).getJSONArray("data")
            List(data.length()) { data.getJSONObject(it).getString("id").removePrefix("models/") }
        } catch (e: Exception) {
            throw AiException(AiException.Kind.BAD_REPLY, "${provider.label} sent an unreadable list.")
        }
    }

    fun complete(
        model: String,
        system: String,
        turns: List<ChatTurn>,
        timeoutMillis: Int = 90_000
    ): String {
        val messages = JSONArray()
        if (!anthropic) messages.put(JSONObject().put("role", "system").put("content", system))
        turns.forEach {
            messages.put(
                JSONObject()
                    .put("role", if (it.fromUser) "user" else "assistant")
                    .put("content", it.text)
            )
        }
        val body = JSONObject().put("model", model).put("messages", messages)
        val extra = mutableMapOf<String, String>()
        // Generous, because models that think first spend part of this before answering.
        val limit = 4096
        when {
            anthropic -> {
                body.put("system", system).put("max_tokens", limit * 2)
                if (model in CLAUDE_WITH_FALLBACKS) {
                    body.put("fallbacks", "default")
                    extra["anthropic-beta"] = "server-side-fallback-2026-07-01"
                }
            }
            provider == AiProvider.OPENAI -> body.put("max_completion_tokens", limit)
            else -> body.put("max_tokens", limit)
        }
        if (provider == AiProvider.NVIDIA || provider == AiProvider.GROQ) {
            body.put("temperature", 0.2)
        }
        // These think at length by default: slow, and the answer can run out of room. The
        // tasks here are short, so thinking is switched off.
        if (provider == AiProvider.NVIDIA && model.startsWith("nvidia/nemotron-3")) {
            body.put("chat_template_kwargs", JSONObject().put("enable_thinking", false))
        }

        val path = if (anthropic) "/messages" else "/chat/completions"
        val reply = request(path, body, timeoutMillis, extra)
        val text = try {
            if (anthropic) anthropicText(JSONObject(reply)) else openAiText(JSONObject(reply))
        } catch (e: AiException) {
            throw e
        } catch (e: Exception) {
            ""
        }
        // Some models put their reasoning inline before the answer.
        val answer = text.replace(Regex("(?s)<think>.*?</think>"), "").trim()
        if (answer.isEmpty()) {
            throw AiException(AiException.Kind.BAD_REPLY, "${provider.label} sent an empty reply.")
        }
        return answer
    }

    private fun anthropicText(reply: JSONObject): String {
        if (reply.optString("stop_reason") == "refusal") {
            throw AiException(AiException.Kind.BAD_REPLY, "Claude declined to answer that.")
        }
        val content = reply.getJSONArray("content")
        return (0 until content.length())
            .map { content.getJSONObject(it) }
            .filter { it.optString("type") == "text" }
            .joinToString("") { it.getString("text") }
    }

    private fun openAiText(reply: JSONObject): String {
        val message = reply.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        return if (message.isNull("content")) "" else message.getString("content")
    }

    /** Sends the smallest useful request to prove that this key and [model] work. */
    fun test(model: String) {
        complete(
            model, "You are a connection test.",
            listOf(ChatTurn(true, "Reply with the word OK.")), timeoutMillis = 25_000
        )
    }

    /**
     * Checks the key and picks a working model. A listed model is not proof that it works, so
     * each candidate gets a real request.
     */
    fun connect(): Connection {
        val listed = try {
            listModels()
        } catch (e: AiException) {
            // A wrong key or no network will not improve with another model.
            if (e.kind == AiException.Kind.BAD_KEY || e.kind == AiException.Kind.NETWORK) throw e
            emptyList()
        }
        val failures = mutableListOf<AiException>()
        for (model in candidates(provider, listed)) {
            try {
                test(model)
                return Connection(model, chatModels(listed).ifEmpty { listOf(model) })
            } catch (e: AiException) {
                when (e.kind) {
                    AiException.Kind.BAD_KEY,
                    AiException.Kind.NETWORK,
                    AiException.Kind.RATE_LIMIT -> throw e
                    else -> failures += e
                }
            }
        }
        if (failures.all { it.kind == AiException.Kind.FORBIDDEN }) throw failures.first()
        throw AiException(
            AiException.Kind.MODEL,
            "The ${provider.label} API is not working: no model answered. " +
                (failures.lastOrNull()?.message ?: "")
        )
    }
}
