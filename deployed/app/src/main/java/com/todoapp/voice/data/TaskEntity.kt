package com.todoapp.voice.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.todoapp.voice.contract.TaskItem

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val completed: Boolean,
    val sortOrder: Int,
) {
    fun toDomain(): TaskItem = TaskItem(
        id = id,
        title = title,
        completed = completed,
        sortOrder = sortOrder,
    )

    companion object {
        fun fromDomain(item: TaskItem): TaskEntity = TaskEntity(
            id = item.id,
            title = item.title,
            completed = item.completed,
            sortOrder = item.sortOrder,
        )
    }
}
