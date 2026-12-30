package com.drdisagree.teledrive.core.search

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.faces.People

/** Looks for faces in short turns, so it never holds the phone up for long. */
class PeopleWorker(appContext: Context, params: WorkerParameters, private val people: People) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        people.look(TURN_MS)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "people"
        const val UNIQUE_NAME_NOW = "people_now"
        private const val TURN_MS = 8 * 60_000L
    }
}
