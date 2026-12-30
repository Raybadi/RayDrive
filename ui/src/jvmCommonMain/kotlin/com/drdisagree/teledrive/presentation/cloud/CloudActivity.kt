package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.domain.model.CloudJobCounts
import com.drdisagree.teledrive.domain.model.CloudProgress
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_jobs_failed
import com.drdisagree.teledrive.resources.cloud_jobs_waiting
import com.drdisagree.teledrive.resources.common_clear
import com.drdisagree.teledrive.resources.common_retry
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the engine is copying now, what still waits and what went wrong. */
@Composable
internal fun CloudActivity(
    provider: CloudProvider,
    jobs: CloudJobCounts,
    progress: CloudProgress?,
    problem: CloudException.Reason?,
    onRetry: () -> Unit,
    onClear: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (progress != null) {
            Text(
                text = progress.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress.totalBytes > 0) {
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
        if (jobs.waiting > 0) {
            Text(
                text = pluralStringResource(Res.plurals.cloud_jobs_waiting, jobs.waiting, jobs.waiting),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (problem != null) {
            Text(
                text = problem.label(provider),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        if (jobs.failed > 0) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = pluralStringResource(Res.plurals.cloud_jobs_failed, jobs.failed, jobs.failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClear) { Text(stringResource(Res.string.common_clear)) }
                TextButton(onClick = onRetry) { Text(stringResource(Res.string.common_retry)) }
            }
        }
    }
}
