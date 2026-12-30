package com.drdisagree.teledrive.core.automation

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.core.ai.AssistantTasks
import com.drdisagree.teledrive.core.common.AppNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Tells the user that an answer is ready when the app is not on screen. */
class AssistantNotifier(
    private val session: AssistantSession,
    private val tasks: AssistantTasks,
    private val notifications: AppNotifications
) : Application.ActivityLifecycleCallbacks {

    private var visible = 0

    fun start(application: Application, scope: CoroutineScope) {
        application.registerActivityLifecycleCallbacks(this)
        scope.launch {
            session.finished.collect { chatId ->
                val chat = session.state.value.chats.firstOrNull { it.id == chatId }
                if (visible == 0 && chat != null) notifications.notifyAnswered(chat.title)
            }
        }
        scope.launch {
            tasks.results.collect { result -> if (visible == 0) notifications.notifyTask(result.task, result.outcome) }
        }
    }

    override fun onActivityStarted(activity: Activity) {
        visible++
    }

    override fun onActivityStopped(activity: Activity) {
        visible--
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
