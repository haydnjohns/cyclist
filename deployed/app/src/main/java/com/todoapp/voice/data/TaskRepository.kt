package com.todoapp.voice.data

import com.todoapp.voice.contract.ApplyResult
import com.todoapp.voice.contract.TaskItem
import com.todoapp.voice.contract.TaskOperation
import com.todoapp.voice.contract.TaskOperationApplier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Single source of truth over Room with atomic pre-mutation Undo snapshots.
 */
class TaskRepository(private val dao: TaskDao) {
    @Volatile
    private var undoSnapshot: List<TaskEntity>? = null

    val tasks: Flow<List<TaskItem>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    fun hasUndoSnapshot(): Boolean = undoSnapshot != null

    suspend fun getSnapshot(): List<TaskItem> =
        dao.getAllSnapshot().map { it.toDomain() }

    suspend fun applyOperations(operations: List<TaskOperation>): ApplyResult {
        val before = dao.getAllSnapshot()
        undoSnapshot = before
        val result = TaskOperationApplier.apply(before.map { it.toDomain() }, operations)
        dao.replaceAll(result.tasks.map { TaskEntity.fromDomain(it) })
        return result
    }

    suspend fun replaceTasks(newTasks: List<TaskItem>, recordUndo: Boolean = true) {
        if (recordUndo) {
            undoSnapshot = dao.getAllSnapshot()
        }
        val normalized = (newTasks.filter { !it.completed } + newTasks.filter { it.completed })
            .mapIndexed { idx, item -> item.copy(sortOrder = idx) }
        dao.replaceAll(normalized.map { TaskEntity.fromDomain(it) })
    }

    suspend fun undo(): Boolean {
        val prev = undoSnapshot ?: return false
        undoSnapshot = null
        dao.replaceAll(prev)
        return true
    }
}
