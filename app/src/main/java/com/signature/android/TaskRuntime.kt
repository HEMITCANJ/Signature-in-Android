package com.signature.android

import kotlinx.coroutines.Job
import java.util.concurrent.ConcurrentHashMap

class TaskRuntime {
    private val jobs = ConcurrentHashMap<String, Job>()
    fun register(id: String, job: Job) { jobs[id]?.cancel(); jobs[id] = job; job.invokeOnCompletion { jobs.remove(id) } }
    fun cancel(id: String): Boolean = jobs.remove(id)?.let { it.cancel(); true } ?: false
}
