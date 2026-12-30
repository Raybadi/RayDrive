package com.drdisagree.teledrive.presentation.quick

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import com.drdisagree.teledrive.R

/** A search bar for the home screen with the assistant, upload and scanner next to it. */
class QuickWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_quick).apply {
            setOnClickPendingIntent(R.id.widget_search, QuickAction.SEARCH.pendingIntent(context))
            setOnClickPendingIntent(R.id.widget_assistant, QuickAction.ASSISTANT.pendingIntent(context))
            setOnClickPendingIntent(R.id.widget_upload, QuickAction.UPLOAD.pendingIntent(context))
            setOnClickPendingIntent(R.id.widget_scan, QuickAction.SCAN.pendingIntent(context))
        }
        manager.updateAppWidget(ids, views)
    }
}
