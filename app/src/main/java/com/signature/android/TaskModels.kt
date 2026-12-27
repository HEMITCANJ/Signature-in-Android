package com.signature.android

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class TaskState { QUEUED, RUNNING, SUCCESS, FAILED, CANCELED }

@Immutable
data class SigningTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val state: TaskState = TaskState.QUEUED,
    val progress: Float = 0f,
    val stage: String = "等待中",
    val error: String? = null,
    val dismissible: Boolean = state != TaskState.RUNNING,
)
