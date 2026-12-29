package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.tags_title
import org.jetbrains.compose.resources.stringResource

/** Overlapping dots, so several tags still fit next to a file name. */
@Composable
fun TagDots(tags: List<String>, modifier: Modifier = Modifier) {
    if (tags.isEmpty()) return
    val label = stringResource(Res.string.tags_title) + ": " + tags.joinToString()
    Row(
        modifier = modifier.semantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy((-3).dp)
    ) {
        tags.take(MAX_DOTS).forEach { tag ->
            Box(
                Modifier
                    .size(10.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(1.dp)
                    .background(tagColor(tag), CircleShape)
            )
        }
    }
}

private const val MAX_DOTS = 3
