package com.todoapp.voice

import com.todoapp.voice.ai.GroqAudioTaskInterpreter
import com.todoapp.voice.contract.TaskItem
import com.todoapp.voice.data.VoiceSettingsStore
import com.todoapp.voice.voice.ScrollingWaveformBuffer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudVoiceAndWaveformTest {

    private val sampleTasks = listOf(
        TaskItem("t1", "Pay electric bill", completed = false, sortOrder = 0),
        TaskItem("t2", "Do a workout at the gym", completed = false, sortOrder = 1),
        TaskItem("t3", "Pack gym bag", completed = false, sortOrder = 2),
    )

    @Test
    fun scrollingWaveformBuffer_shiftsLeftAndClampsBounds() {
        val base = ScrollingWaveformBuffer.baseline()
        assertEquals(ScrollingWaveformBuffer.BAR_COUNT, base.size)
        assertEquals(ScrollingWaveformBuffer.MIN_LEVEL, ScrollingWaveformBuffer.amplitudeToNormalized(0), 0.001f)
        assertEquals(ScrollingWaveformBuffer.MAX_LEVEL, ScrollingWaveformBuffer.amplitudeToNormalized(32767), 0.001f)

        val step1 = ScrollingWaveformBuffer.pushSample(base, 0.72f)
        assertEquals(0.72f, step1.last(), 0.001f)
        assertEquals(ScrollingWaveformBuffer.MIN_LEVEL, step1[step1.lastIndex - 1], 0.001f)

        val step2 = ScrollingWaveformBuffer.pushSample(step1, 0.45f)
        assertEquals(0.45f, step2.last(), 0.001f)
        assertEquals(0.72f, step2[step2.lastIndex - 1], 0.001f)
    }

    @Test
    fun groqInterpreter_defaultsToActiveFreeTierModelsAndLowReasoning() {
        assertEquals(
            listOf("openai/gpt-oss-20b", "openai/gpt-oss-120b"),
            GroqAudioTaskInterpreter.DEFAULT_MODELS,
        )
        val body = GroqAudioTaskInterpreter.buildChatRequestBody(
            model = "openai/gpt-oss-20b",
            transcript = "Do two loads of laundry, actually make that one",
            currentTasks = sampleTasks,
            includeReasoningEffort = true,
        )
        assertTrue(body.contains("\"model\":\"openai/gpt-oss-20b\""))
        assertTrue(body.contains("\"reasoning_effort\":\"low\""))
        assertTrue(body.contains("\"type\":\"json_object\""))
        assertTrue(body.contains("t1|Pay electric bill|0"))
    }

    @Test
    fun groqInterpreter_extractsChatContentAndPicksFallbackModels() {
        val resp = """
            {
              "choices": [
                {
                  "message": {
                    "content": "{\"operations\":[{\"action\":\"add\",\"title\":\"Pick up groceries\"}]}"
                  }
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            """{"operations":[{"action":"add","title":"Pick up groceries"}]}""",
            GroqAudioTaskInterpreter.extractChatContent(resp),
        )

        val modelsJson = """
            {
              "data": [
                {"id": "whisper-large-v3-turbo"},
                {"id": "meta-llama/llama-guard-4-12b"},
                {"id": "openai/gpt-oss-120b"},
                {"id": "openai/gpt-oss-20b"}
              ]
            }
        """.trimIndent()
        val picked = GroqAudioTaskInterpreter.pickFallbackModels(modelsJson)
        assertTrue("whisper-large-v3-turbo" !in picked)
        assertTrue("meta-llama/llama-guard-4-12b" !in picked)
        assertTrue("openai/gpt-oss-20b" in picked)
        assertTrue("openai/gpt-oss-120b" in picked)
    }

    @Test
    fun sanitizeApiKey_stripsWhitespaceNewlinesAndControlChars() {
        val messy = "  abc\n\r\tdef\u0000\u007F 123\u200B  "
        assertEquals("abcdef123", VoiceSettingsStore.sanitizeApiKey(messy))
        assertEquals("", VoiceSettingsStore.sanitizeApiKey(" \n\r\t\u0000 "))
    }

    @Test
    fun groqInterpreter_returnsErrorForBlankOrControlCharKey() = runBlocking {
        val interpreter = GroqAudioTaskInterpreter()
        val result = interpreter.interpretAudio(" \n\r\t\u0000 ", ByteArray(512), sampleTasks)
        assertEquals("groq-error", result.source)
        assertTrue(result.operations.isEmpty())
    }
}
