package com.drdisagree.teledrive.presentation.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.home_stat_backed_up
import com.drdisagree.teledrive.resources.home_stat_failed
import com.drdisagree.teledrive.resources.home_stat_waiting
import org.jetbrains.compose.resources.stringResource

/** The three counts behind the headline, which only ever names the most urgent one. */
@Composable
internal fun BackupSummary(backedUp: Int, waiting: Int, failed: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf(
            stringResource(Res.string.home_stat_backed_up) to backedUp,
            stringResource(Res.string.home_stat_waiting) to waiting,
            stringResource(Res.string.home_stat_failed) to failed
        ).forEach { (label, count) ->
            Column(
                modifier = Modifier
                    .weight(1f)
                    .background(
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
                        MaterialTheme.shapes.medium
                    )
                    .semantics(mergeDescendants = true) {}
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
