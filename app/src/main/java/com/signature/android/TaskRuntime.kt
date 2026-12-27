package com.signature.android

import kotlinx.coroutines.Job

class TaskRuntime {
    private val jobs = mutableMapOf<String, Job>()
    fun register(id: String, job: Job) { jobs[id]?.cancel(); jobs[id] = job; job.invokeOnCompletion { jobs.remove(id) } }
    fun cancel(id: String): Boolean = jobs.remove(id)?.let { it.cancel(); true } ?: false
}
