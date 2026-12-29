package com.drdisagree.teledrive.presentation.quick

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.drdisagree.teledrive.R

/** Raybot on the home screen: tap to write, or the microphone to ask out loud. */
class AssistantWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_assistant).apply {
            setOnClickPendingIntent(R.id.widget_ask, QuickAction.ASSISTANT.pendingIntent(context))
            setOnClickPendingIntent(R.id.widget_talk, QuickAction.TALK.pendingIntent(context))
        }
        manager.updateAppWidget(ids, views)
    }
}
