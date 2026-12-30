package com.drdisagree.teledrive.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors
import com.drdisagree.teledrive.presentation.theme.accentTint

/** [seed] gives folders without a chosen color their own steady hue. */
@Composable
fun FolderGlyph(icon: String?, modifier: Modifier = Modifier, seed: String? = null) {
    Icon(
        imageVector = FolderIcons.styleOf(icon)?.icon ?: Icons.Filled.Folder,
        contentDescription = null,
        tint = folderTint(icon, seed),
        modifier = modifier
    )
}

@Composable
fun folderTint(icon: String?, seed: String?): Color {
    FolderIcons.styleOf(icon)?.color?.let { return it }
    return if (seed != null && LocalBrandColors.current != null) {
        accentTint(seed)
    } else {
        MaterialTheme.colorScheme.primary
    }
}
