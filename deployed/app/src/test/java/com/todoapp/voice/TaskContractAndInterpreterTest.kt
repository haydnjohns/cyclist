package com.todoapp.voice

import com.todoapp.voice.contract.TaskContractConstants
import com.todoapp.voice.contract.TaskItem
import com.todoapp.voice.contract.TaskOperation
import com.todoapp.voice.contract.TaskOperationApplier
import com.todoapp.voice.contract.TaskOperationValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskContractAndInterpreterTest {
    private val defaultTasks = listOf(
        TaskItem("t1", "Confirm dentist appointment", completed = false, sortOrder = 0),
        TaskItem("t2", "Pay electric bill", completed = false, sortOrder = 1),
        TaskItem("t3", "Reply to Sarah's email", completed = false, sortOrder = 2),
        TaskItem("t4", "Buy groceries for dinner", completed = false, sortOrder = 3),
        TaskItem("t5", "Pack gym bag", completed = false, sortOrder = 4),
        TaskItem("t6", "Renew car registration", completed = true, sortOrder = 5),
        TaskItem("t7", "Send budget notes", completed = true, sortOrder = 6),
        TaskItem("t8", "Do a workout at the gym", completed = false, sortOrder = 7),
    )

    @Test
    fun validator_stripsMarkdownFencesAndProse() {
        val raw = """
            Sure, here is the JSON:
            ```json
            {"operations":[{"action":"add","title":"Read book"}]}
            ```
            Done!
        """.trimIndent()
        val res = TaskOperationValidator.validate(raw, defaultTasks)
        assertTrue(res.ok)
        assertEquals(listOf(TaskOperation("add", title = "Read book")), res.operations)
        assertTrue(res.rejected.isEmpty())
    }

    @Test
    fun validator_rejectsUnknownActionAndTaskId() {
        val raw = """
            {"operations":[
              {"action":"nuke","taskId":"t1"},
              {"action":"delete","taskId":"t999"},
              {"action":"complete","taskId":"t2"}
            ]}
        """.trimIndent()
        val res = TaskOperationValidator.validate(raw, defaultTasks)
        assertEquals(2, res.rejected.size)
        assertEquals(listOf(TaskOperation("complete", taskId = "t2")), res.operations)
    }

    @Test
    fun validator_rejectsBlankAddAndRenameTitles() {
        val raw = """
            {"operations":[
              {"action":"add","title":"   "},
              {"action":"rename","taskId":"t1","title":""},
              {"action":"add","title":"Valid task"}
            ]}
        """.trimIndent()
        val res = TaskOperationValidator.validate(raw, defaultTasks)
        assertEquals(2, res.rejected.size)
        assertEquals(listOf(TaskOperation("add", title = "Valid task")), res.operations)
    }

    @Test
    fun validator_stripsExtraProperties() {
        val raw = """{"operations":[{"action":"add","title":"Test","evil":123,"nested":{"a":1}}]}"""
        val res = TaskOperationValidator.validate(raw, defaultTasks)
        assertEquals(1, res.operations.size)
        assertFalse(res.rawJson.contains("evil"))
        assertFalse(res.rawJson.contains("nested"))
    }

    @Test
    fun validator_enforcesMaxOperationsCap() {
        val items = (1..20).joinToString(",") { """{"action":"add","title":"Task $it"}""" }
        val res = TaskOperationValidator.validate("""{"operations":[$items]}""", emptyList())
        assertEquals(TaskContractConstants.MAX_OPERATIONS, res.operations.size)
    }

    @Test
    fun validator_truncatesTitleToMaxLen() {
        val longTitle = "word ".repeat(40).trim()
        val res = TaskOperationValidator.validate("""{"operations":[{"action":"add","title":"$longTitle"}]}""", emptyList())
        assertEquals(1, res.operations.size)
        assertTrue(res.operations[0].title!!.length <= TaskContractConstants.MAX_TITLE_LEN)
    }

    @Test
    fun validator_handlesMalformedJsonSafely() {
        val res = TaskOperationValidator.validate("not json at all", defaultTasks)
        assertFalse(res.ok)
        assertTrue(res.operations.isEmpty())
    }

    @Test
    fun applier_addsAtTopAndPartitionsActiveBeforeCompleted() {
        val res = TaskOperationApplier.apply(
            defaultTasks,
            listOf(
                TaskOperation("add", title = "Buy soy milk"),
                TaskOperation("complete", taskId = "t2"),
                TaskOperation("uncomplete", taskId = "t6"),
            ),
        )
        assertEquals("Buy soy milk", res.tasks.first().title)
        val firstCompletedIdx = res.tasks.indexOfFirst { it.completed }
        val lastActiveIdx = res.tasks.indexOfLast { !it.completed }
        assertTrue(lastActiveIdx < firstCompletedIdx)
        assertEquals((0 until res.tasks.size).toList(), res.tasks.map { it.sortOrder })
    }

    @Test
    fun applier_deleteCompletedRemovesOnlyDoneTasks() {
        val res = TaskOperationApplier.apply(defaultTasks, listOf(TaskOperation("delete_completed")))
        assertEquals(6, res.tasks.size)
        assertTrue(res.tasks.none { it.completed })
    }
}
