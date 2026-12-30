package com.drdisagree.teledrive.presentation.quick

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.core.common.AppNotifications
import com.drdisagree.teledrive.core.common.NotificationDestinations
import com.drdisagree.teledrive.presentation.MainActivity

/** What can be started from outside the app: launcher shortcuts, tiles and the home screen widget. */
internal enum class QuickAction(
    val destination: String,
    val requestCode: Int,
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int
) {
    SEARCH(NotificationDestinations.SEARCH, 31, R.string.quick_search, R.drawable.ic_quick_search),
    ASSISTANT(NotificationDestinations.ASSISTANT, 32, R.string.quick_assistant, R.drawable.ic_quick_assistant),
    UPLOAD(NotificationDestinations.UPLOAD, 33, R.string.quick_upload, R.drawable.ic_quick_upload),
    SCAN(NotificationDestinations.SCAN, 34, R.string.quick_scan, R.drawable.ic_quick_scan),
    TALK(NotificationDestinations.TALK, 35, R.string.quick_talk, R.drawable.ic_quick_mic);

    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(AppNotifications.ACTION_OPEN_DESTINATION)
        .putExtra(AppNotifications.EXTRA_DESTINATION, destination)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun pendingIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        intent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
