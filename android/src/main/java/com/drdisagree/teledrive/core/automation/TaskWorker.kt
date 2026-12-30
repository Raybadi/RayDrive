package com.drdisagree.teledrive.core.automation

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.ai.AssistantTasks

/** Lets the assistant do what is due. The result is told by [AssistantNotifier]. */
class TaskWorker(
    appContext: Context,
    params: WorkerParameters,
    private val tasks: AssistantTasks
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        tasks.runDue()
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "assistant-tasks"
    }
}
