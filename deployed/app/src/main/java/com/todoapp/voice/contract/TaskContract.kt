package com.todoapp.voice.contract

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID

/**
 * Strict, minimal domain model matching the approved design:
 * task name + completion flag + order only (no notes, dates, or categories).
 */
@Immutable
data class TaskItem(
    val id: String,
    val title: String,
    val completed: Boolean = false,
    val sortOrder: Int = 0,
)

@Serializable
data class TaskOperation(
    val action: String,
    val taskId: String? = null,
    val title: String? = null,
)

@Serializable
data class TaskOperationsPayload(
    val operations: List<TaskOperation> = emptyList(),
)

data class ValidationResult(
    val ok: Boolean,
    val operations: List<TaskOperation>,
    val rejected: List<String>,
    val rawJson: String,
)

data class ApplyResult(
    val tasks: List<TaskItem>,
    val highlights: Map<String, String>,
    val summary: String,
)

data class InterpretationResult(
    val operations: List<TaskOperation>,
    val rawJson: String,
    val rejected: List<String> = emptyList(),
    val notes: List<String> = emptyList(),
    val source: String = "local",
)

object TaskContractConstants {
    val ALLOWED_ACTIONS: Set<String> = setOf(
        "add",
        "rename",
        "complete",
        "uncomplete",
        "delete",
        "delete_completed",
    )
    const val MAX_OPERATIONS = 15
    const val MAX_TITLE_LEN = 120
}

/**
 * Deterministic client-side JSON contract validator.
 * Strips markdown fences & surrounding prose, enforces strict allowlist,
 * validates taskId membership, sanitizes/truncates titles, and strips extra fields.
 */
object TaskOperationValidator {
    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = false
    }

    private val EDGE_PUNCT_RE = Regex("""^[\s\-—–,:;.?!]+|[\s\-—–,:;.?!]+$""")
    private val TRAILING_INSTEAD_RE = Regex("""\s+\binstead\b\s*$""", RegexOption.IGNORE_CASE)
    private val TRAILING_AFTER_ALL_RE = Regex("""\s+\bafter\s+all\b\s*$""", RegexOption.IGNORE_CASE)
    private val TRAILING_LIST_RE = Regex("""\s+\b(?:to\s+(?:the|my)\s+list|on\s+(?:the|my)\s+list)\s*$""", RegexOption.IGNORE_CASE)
    private val EDGE_QUOTES_RE = Regex("""^["']|["']$""")
    private val MULTI_SPACE_RE = Regex("""\s+""")
    private val JSON_FENCE_RE = Regex("```json", RegexOption.IGNORE_CASE)

    fun cleanTitle(raw: String?): String {
        if (raw == null) return ""
        var t = raw
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .replace(EDGE_PUNCT_RE, "")
            .replace(TRAILING_INSTEAD_RE, "")
            .replace(TRAILING_AFTER_ALL_RE, "")
            .replace(TRAILING_LIST_RE, "")
            .replace(EDGE_QUOTES_RE, "")
            .replace(MULTI_SPACE_RE, " ")
            .trim()
        if (t.isEmpty()) return ""
        if (t.length > TaskContractConstants.MAX_TITLE_LEN) {
            t = t.substring(0, TaskContractConstants.MAX_TITLE_LEN).trim()
        }
        return t.replaceFirstChar { it.uppercaseChar() }
    }

    private fun extractJsonObject(raw: String): String? {
        val cleaned = raw
            .replace(JSON_FENCE_RE, "")
            .replace("```", "")
            .trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start == -1 || end <= start) return null
        return cleaned.substring(start, end + 1)
    }

    fun validate(rawJson: String, currentTasks: List<TaskItem>): ValidationResult {
        val extracted = extractJsonObject(rawJson)
            ?: return ValidationResult(
                ok = false,
                operations = emptyList(),
                rejected = listOf("No JSON object found"),
                rawJson = rawJson,
            )

        val root = try {
            lenientJson.parseToJsonElement(extracted) as? JsonObject
        } catch (err: Exception) {
            return ValidationResult(
                ok = false,
                operations = emptyList(),
                rejected = listOf("JSON parse error: ${err.message}"),
                rawJson = extracted,
            )
        } ?: return ValidationResult(
            ok = false,
            operations = emptyList(),
            rejected = listOf("Payload must be a JSON object"),
            rawJson = extracted,
        )

        val opsElement = root["operations"] as? JsonArray
            ?: return ValidationResult(
                ok = false,
                operations = emptyList(),
                rejected = listOf("Payload must include an \"operations\" array"),
                rawJson = extracted,
            )

        val validIds = currentTasks.map { it.id }.toSet()
        val validated = mutableListOf<TaskOperation>()
        val rejected = mutableListOf<String>()

        for (element in opsElement) {
            if (validated.size >= TaskContractConstants.MAX_OPERATIONS) break
            val obj = element as? JsonObject
            if (obj == null) {
                rejected += "Non-object operation skipped"
                continue
            }

            val action = try {
                obj["action"]?.jsonPrimitive?.content?.trim().orEmpty()
            } catch (_: Exception) {
                ""
            }

            if (action !in TaskContractConstants.ALLOWED_ACTIONS) {
                rejected += "Unsupported action \"$action\""
                continue
            }

            when (action) {
                "delete_completed" -> validated += TaskOperation(action = "delete_completed")
                "add" -> {
                    val title = cleanTitle(
                        try { obj["title"]?.jsonPrimitive?.content } catch (_: Exception) { null }
                    )
                    if (title.isEmpty()) {
                        rejected += "Add operation missing title"
                    } else {
                        validated += TaskOperation(action = "add", title = title)
                    }
                }
                "rename" -> {
                    val taskId = try {
                        obj["taskId"]?.jsonPrimitive?.content?.trim().orEmpty()
                    } catch (_: Exception) {
                        ""
                    }
                    val title = cleanTitle(
                        try { obj["title"]?.jsonPrimitive?.content } catch (_: Exception) { null }
                    )
                    when {
                        taskId !in validIds -> rejected += "rename referenced unknown taskId \"$taskId\""
                        title.isEmpty() -> rejected += "rename for \"$taskId\" missing title"
                        else -> validated += TaskOperation(action = "rename", taskId = taskId, title = title)
                    }
                }
                else -> {
                    val taskId = try {
                        obj["taskId"]?.jsonPrimitive?.content?.trim().orEmpty()
                    } catch (_: Exception) {
                        ""
                    }
                    if (taskId !in validIds) {
                        rejected += "$action referenced unknown taskId \"$taskId\""
                    } else {
                        validated += TaskOperation(action = action, taskId = taskId)
                    }
                }
            }
        }

        val canonicalJson = prettyJson.encodeToString(
            TaskOperationsPayload.serializer(),
            TaskOperationsPayload(validated),
        )

        return ValidationResult(
            ok = validated.isNotEmpty() || rejected.isEmpty(),
            operations = validated,
            rejected = rejected,
            rawJson = canonicalJson,
        )
    }
}

/**
 * Pure state transition engine applying validated operations with active-first partitioning
 * and sequential sortOrder values.
 */
object TaskOperationApplier {
    fun apply(tasks: List<TaskItem>, operations: List<TaskOperation>): ApplyResult {
        val combined = tasks.toMutableList()
        val highlights = mutableMapOf<String, String>()

        var added = 0
        var renamed = 0
        var doneCount = 0
        var reopened = 0
        var deleted = 0

        for (op in operations) {
            when (op.action) {
                "add" -> {
                    val title = op.title ?: continue
                    val newId = "t_${UUID.randomUUID().toString().take(8)}"
                    combined.add(0, TaskItem(id = newId, title = title, completed = false))
                    highlights[newId] = "Added"
                    added++
                }
                "rename" -> {
                    val idx = combined.indexOfFirst { it.id == op.taskId }
                    val newTitle = op.title ?: continue
                    if (idx != -1) {
                        val existing = combined[idx]
                        combined[idx] = existing.copy(title = newTitle)
                        highlights[existing.id] = "Renamed"
                        renamed++
                    }
                }
                "complete" -> {
                    val idx = combined.indexOfFirst { it.id == op.taskId }
                    if (idx != -1) {
                        val existing = combined[idx]
                        combined[idx] = existing.copy(completed = true)
                        highlights[existing.id] = "Done"
                        doneCount++
                    }
                }
                "uncomplete" -> {
                    val idx = combined.indexOfFirst { it.id == op.taskId }
                    if (idx != -1) {
                        val existing = combined[idx]
                        combined[idx] = existing.copy(completed = false)
                        highlights[existing.id] = "Reopened"
                        reopened++
                    }
                }
                "delete" -> {
                    val removed = combined.removeAll { it.id == op.taskId }
                    if (removed) deleted++
                }
                "delete_completed" -> {
                    val before = combined.size
                    combined.removeAll { it.completed }
                    deleted += before - combined.size
                }
            }
        }

        val partitioned = (combined.filter { !it.completed } + combined.filter { it.completed })
            .mapIndexed { index, item -> item.copy(sortOrder = index) }

        val parts = buildList {
            if (added > 0) add("added $added")
            if (renamed > 0) add("renamed $renamed")
            if (doneCount > 0) add("completed $doneCount")
            if (reopened > 0) add("reopened $reopened")
            if (deleted > 0) add("deleted $deleted")
        }
        val summary = if (parts.isEmpty()) {
            "No matching task changes"
        } else {
            parts.joinToString(", ").replaceFirstChar { it.uppercaseChar() }
        }

        return ApplyResult(
            tasks = partitioned,
            highlights = highlights,
            summary = summary,
        )
    }
}
