package com.drdisagree.teledrive.presentation.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.domain.model.TagColor

/** The colors people picked, by lowercase name. */
val LocalTagColors = compositionLocalOf<Map<String, TagColor>> { emptyMap() }

@Composable
fun tagColor(name: String): Color =
    (LocalTagColors.current[name.lowercase()] ?: TagColor.forName(name)).color

val TagColor.color: Color
    get() = when (this) {
        TagColor.RED -> Color(0xFFE5484D)
        TagColor.ORANGE -> Color(0xFFF2801F)
        TagColor.YELLOW -> Color(0xFFD9A400)
        TagColor.GREEN -> Color(0xFF30A46C)
        TagColor.TEAL -> Color(0xFF12A594)
        TagColor.BLUE -> Color(0xFF3E83F0)
        TagColor.PURPLE -> Color(0xFF8E5CE6)
        TagColor.PINK -> Color(0xFFE0529C)
    }
