package com.todoapp.voice.ai

import com.todoapp.voice.contract.InterpretationResult
import com.todoapp.voice.contract.TaskItem
import com.todoapp.voice.contract.TaskOperationValidator
import com.todoapp.voice.data.VoiceSettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ultra-fast 2-stage Groq LPU audio-to-task interpreter ($0 free tier, no credit card):
 *   1. whisper-large-v3-turbo transcribes audio in ~250-500ms.
 *   2. Groq LPU LLM maps transcript + current tasks to strict JSON in ~200-450ms.
 * Client-side TaskOperationValidator always enforces allowlist and valid taskIds.
 */
class GroqAudioTaskInterpreter {

    @Volatile
    private var cachedModel: String? = null

    companion object {
        private const val STT_URL = "https://api.groq.com/openai/v1/audio/transcriptions"
        private const val CHAT_URL = "https://api.groq.com/openai/v1/chat/completions"
        private const val MODELS_URL = "https://api.groq.com/openai/v1/models"
        private const val STT_MODEL = "whisper-large-v3-turbo"
        private const val USER_AGENT = "Cyclist/1.0"
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 8_000

        val DEFAULT_MODELS = listOf(
            "openai/gpt-oss-20b",
            "openai/gpt-oss-120b",
        )

        private val EXCLUDED_CHAT_TOKENS = listOf(
            "whisper",
            "guard",
            "tts",
            "playai",
            "embedding",
            "distil",
            "safeguard",
        )

        private val SYSTEM_INSTRUCTIONS = """
            Map the spoken transcript to ONLY valid JSON:
            {"operations":[{"action":"add|rename|complete|uncomplete|delete|delete_completed","taskId":"id?","title":"text?"}]}
            Rules:
            - Output JSON only, no fences or prose.
            - Resolve ALL self-corrections, backtracking, rambling, and "actually / wait no / never mind / make that" reversals cleanly.
            - Keep unaffected sibling tasks when only one item is corrected.
            - Fuzzy-match existing taskIds ("go to the gym" -> workout at gym, "power bill" -> electric bill).
            - Never invent taskIds. For "add", omit taskId and write a concise title starting with a capital letter.
            - For "rename", include an existing taskId and new concise title.
            - For "complete", "uncomplete", and "delete", include an existing taskId only.
            - Skip adding duplicates of active tasks unless the user explicitly asks for another/second/extra one.
            - If there is no actionable task request, return {"operations":[]}.
        """.trimIndent()

        private val lenientJson = Json { ignoreUnknownKeys = true }

        fun buildChatRequestBody(
            model: String,
            transcript: String,
            currentTasks: List<TaskItem>,
            includeReasoningEffort: Boolean = true,
        ): String {
            val tasksBlock = if (currentTasks.isEmpty()) {
                "(empty)"
            } else {
                currentTasks.joinToString("\n") { t ->
                    val done = if (t.completed) "1" else "0"
                    "${t.id}|${t.title.replace("\n", " ")}|$done"
                }
            }
            val userContent = "Tasks (id|title|done):\n$tasksBlock\n\nTranscript: \"${transcript.trim()}\""

            val payload = buildJsonObject {
                put("model", model)
                put("temperature", 0.0)
                put("max_completion_tokens", 512)
                if (includeReasoningEffort && model.startsWith("openai/gpt-oss")) {
                    put("reasoning_effort", "low")
                }
                putJsonObject("response_format") {
                    put("type", "json_object")
                }
                putJsonArray("messages") {
                    add(
                        buildJsonObject {
                            put("role", "system")
                            put("content", SYSTEM_INSTRUCTIONS)
                        },
                    )
                    add(
                        buildJsonObject {
                            put("role", "user")
                            put("content", userContent)
                        },
                    )
                }
            }
            return payload.toString()
        }

        fun extractChatContent(responseJson: String): String? {
            return try {
                val root = lenientJson.parseToJsonElement(responseJson).jsonObject
                val choices = root["choices"]?.jsonArray ?: return null
                if (choices.isEmpty()) return null
                choices[0].jsonObject["message"]?.jsonObject?.get("content")?.jsonPrimitive?.content
            } catch (_: Exception) {
                null
            }
        }

        fun extractErrorMessage(responseJson: String): String? {
            return try {
                val root = lenientJson.parseToJsonElement(responseJson).jsonObject
                root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content?.take(320)
            } catch (_: Exception) {
                null
            }
        }

        fun pickFallbackModels(modelsListJson: String): List<String> {
            return try {
                val root = lenientJson.parseToJsonElement(modelsListJson).jsonObject
                val data = root["data"]?.jsonArray ?: return emptyList()
                val candidates = data.mapNotNull { el ->
                    val id = el.jsonObject["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val lower = id.lowercase()
                    if (EXCLUDED_CHAT_TOKENS.any { lower.contains(it) }) return@mapNotNull null
                    id
                }
                val preferred = candidates.filter {
                    val l = it.lowercase()
                    l.contains("gpt-oss-20b") || l.contains("gpt-oss-120b") || l.contains("qwen") || l.contains("llama-3.1-8b")
                }
                (preferred + candidates).distinct()
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    /**
     * Opens a lightweight HEAD request while the user is still speaking so DNS + TLS
     * handshake to api.groq.com completes before the Finish button is tapped.
     */
    suspend fun prewarmConnection() = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("https://api.groq.com/").openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", USER_AGENT)
                requestMethod = "HEAD"
                connectTimeout = 3_000
                readTimeout = 3_000
            }
            conn.responseCode
        } catch (_: Exception) {
            // Non-fatal prewarm
        } finally {
            conn?.disconnect()
        }
    }

    private fun buildMultipartAudio(
        boundary: String,
        audioBytes: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream(audioBytes.size + 1024)
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.UTF_8))

        val fields = listOf(
            "model" to STT_MODEL,
            "response_format" to "text",
            "language" to "en",
            "temperature" to "0",
        )
        for ((name, value) in fields) {
            writeAscii("--$boundary\r\n")
            writeAscii("Content-Disposition: form-data; name=\"$name\"\r\n\r\n")
            writeAscii("$value\r\n")
        }

        writeAscii("--$boundary\r\n")
        writeAscii("Content-Disposition: form-data; name=\"file\"; filename=\"audio.m4a\"\r\n")
        writeAscii("Content-Type: audio/mp4\r\n\r\n")
        out.write(audioBytes)
        writeAscii("\r\n--$boundary--\r\n")
        return out.toByteArray()
    }

    private fun executePost(
        url: String,
        apiKey: String,
        contentType: String,
        bodyBytes: ByteArray,
    ): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Content-Type", contentType)
            }
            conn.outputStream.use { it.write(bodyBytes) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn?.disconnect()
        }
    }

    private fun transcribeAudio(apiKey: String, audioBytes: ByteArray): Pair<Int, String> {
        val boundary = "----CyclistGroq${System.nanoTime()}"
        val body = buildMultipartAudio(boundary, audioBytes)
        return executePost(
            url = STT_URL,
            apiKey = apiKey,
            contentType = "multipart/form-data; boundary=$boundary",
            bodyBytes = body,
        )
    }

    private fun postChat(apiKey: String, body: String): Pair<Int, String> =
        executePost(
            url = CHAT_URL,
            apiKey = apiKey,
            contentType = "application/json; charset=UTF-8",
            bodyBytes = body.toByteArray(Charsets.UTF_8),
        )

    private fun discoverFallbackModels(apiKey: String): List<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(MODELS_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = CONNECT_TIMEOUT_MS
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val text = conn.inputStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            pickFallbackModels(text)
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun interpretAudio(
        apiKey: String,
        audioBytes: ByteArray,
        currentTasks: List<TaskItem>,
    ): InterpretationResult = withContext(Dispatchers.IO) {
        val trimmedKey = VoiceSettingsStore.sanitizeApiKey(apiKey)
        if (trimmedKey.isEmpty()) {
            return@withContext InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Missing Groq API key"),
                source = "groq-error",
            )
        }

        // Stage 1: Whisper transcription
        val sttStart = System.currentTimeMillis()
        val (sttCode, sttText) = try {
            transcribeAudio(trimmedKey, audioBytes)
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: IOException) {
            return@withContext InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Groq STT network error: ${ex.message ?: ex.javaClass.simpleName}"),
                source = "groq-error",
            )
        } catch (ex: Exception) {
            return@withContext InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Groq STT error: ${ex.message ?: ex.javaClass.simpleName}"),
                source = "groq-error",
            )
        }
        val sttMs = System.currentTimeMillis() - sttStart

        if (sttCode !in 200..299) {
            val err = extractErrorMessage(sttText)
            val suffix = if (!err.isNullOrBlank()) ": $err" else ""
            val note = when (sttCode) {
                401, 403 -> "Invalid Groq API key (HTTP $sttCode)$suffix"
                429 -> "Groq free-tier rate limit reached — try again in a moment"
                else -> "Groq STT error (HTTP $sttCode)$suffix"
            }
            return@withContext InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf(note),
                source = "groq-error",
            )
        }

        val transcript = sttText.trim()
        if (transcript.isEmpty()) {
            return@withContext InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Whisper ${sttMs}ms · No speech transcribed"),
                source = "groq-empty",
            )
        }

        // Stage 2: Groq LPU JSON extraction with automatic model fallback
        val llmStart = System.currentTimeMillis()
        val queue = ArrayDeque<String>().apply {
            cachedModel?.let { add(it) }
            DEFAULT_MODELS.forEach { if (it !in this) add(it) }
        }
        val tried = mutableSetOf<String>()
        var didDiscover = false
        var lastStatus = 0
        var lastErr: String? = null

        return@withContext try {
            while (queue.isNotEmpty() && tried.size < 5) {
                val model = queue.removeFirst()
                if (!tried.add(model)) continue

                var useReasoningEffort = model.startsWith("openai/gpt-oss")
                var code = 0
                var body = ""

                for (attempt in 0..1) {
                    val req = buildChatRequestBody(
                        model = model,
                        transcript = transcript,
                        currentTasks = currentTasks,
                        includeReasoningEffort = useReasoningEffort,
                    )
                    val pair = postChat(trimmedKey, req)
                    code = pair.first
                    body = pair.second

                    if (code == 400 && useReasoningEffort) {
                        val errMsg = extractErrorMessage(body).orEmpty()
                        if (errMsg.contains("reasoning", ignoreCase = true)) {
                            useReasoningEffort = false
                            continue
                        }
                    }
                    break
                }

                if (code == 404 || code == 429 || code == 503) {
                    lastStatus = code
                    lastErr = extractErrorMessage(body)
                    if (queue.isEmpty() && !didDiscover) {
                        didDiscover = true
                        discoverFallbackModels(trimmedKey).forEach { found ->
                            if (found !in tried && found !in queue) queue.addLast(found)
                        }
                    }
                    continue
                }

                if (code !in 200..299) {
                    val err = extractErrorMessage(body)
                    val suffix = if (!err.isNullOrBlank()) ": $err" else ""
                    val note = if (code == 401 || code == 403) {
                        "Invalid Groq API key (HTTP $code)$suffix"
                    } else {
                        "Groq LLM error (HTTP $code)$suffix"
                    }
                    return@withContext InterpretationResult(
                        operations = emptyList(),
                        rawJson = """{"operations":[]}""",
                        notes = listOf(note),
                        source = "groq-error",
                    )
                }

                val content = extractChatContent(body)
                if (content.isNullOrBlank()) {
                    return@withContext InterpretationResult(
                        operations = emptyList(),
                        rawJson = """{"operations":[]}""",
                        notes = listOf("Groq returned empty content · Heard: \"$transcript\""),
                        source = "groq-error",
                    )
                }

                val validated = TaskOperationValidator.validate(content, currentTasks)
                if (!validated.ok) {
                    return@withContext InterpretationResult(
                        operations = emptyList(),
                        rawJson = validated.rawJson,
                        rejected = validated.rejected,
                        notes = listOf("Groq JSON failed validation · Heard: \"$transcript\""),
                        source = "groq-error",
                    )
                }

                cachedModel = model
                val llmMs = System.currentTimeMillis() - llmStart
                return@withContext InterpretationResult(
                    operations = validated.operations,
                    rawJson = validated.rawJson,
                    rejected = validated.rejected,
                    notes = listOf("Whisper ${sttMs}ms + LLM ${llmMs}ms · Heard: \"$transcript\""),
                    source = "groq ($model)",
                )
            }

            val suffix = if (!lastErr.isNullOrBlank()) ": $lastErr" else ""
            InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Groq error (HTTP $lastStatus)$suffix · Heard: \"$transcript\""),
                source = "groq-error",
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (ex: IOException) {
            InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Groq LLM network error: ${ex.message ?: ex.javaClass.simpleName}"),
                source = "groq-error",
            )
        } catch (ex: Exception) {
            InterpretationResult(
                operations = emptyList(),
                rawJson = """{"operations":[]}""",
                notes = listOf("Groq LLM error: ${ex.message ?: ex.javaClass.simpleName}"),
                source = "groq-error",
            )
        }
    }
}
