package com.drdisagree.teledrive.presentation.quick

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import org.jetbrains.compose.resources.getString

/**
 * Published at start instead of from XML, because the launcher entry is one of many aliases and a
 * static list would have to hang on each of them.
 */
internal object AppShortcuts {

    fun publish(context: Context) {
        val shortcuts = (QuickAction.entries - QuickAction.TALK).mapIndexed { index, action ->
            ShortcutInfoCompat.Builder(context, action.name.lowercase())
                .setShortLabel(context.getString(action.label))
                .setIcon(IconCompat.createWithResource(context, action.icon))
                .setIntent(action.intent(context))
                .setRank(index)
                .build()
        }
        // Some launchers and rate limits refuse; the app works the same without them.
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }
}
