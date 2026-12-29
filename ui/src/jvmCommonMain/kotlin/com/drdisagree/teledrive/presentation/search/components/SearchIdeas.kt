package com.drdisagree.teledrive.presentation.search.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_open
import com.drdisagree.teledrive.resources.search_example_1
import com.drdisagree.teledrive.resources.search_example_2
import com.drdisagree.teledrive.resources.search_example_3
import com.drdisagree.teledrive.resources.search_example_4
import com.drdisagree.teledrive.resources.search_ideas_title
import com.drdisagree.teledrive.resources.search_smart_description
import org.jetbrains.compose.resources.stringResource

/** Teaches by example what smart search understands. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchIdeas(onUse: (String) -> Unit, onAskAssistant: () -> Unit, contentPadding: PaddingValues) {
    val entrance = rememberEntranceState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        // From the top, so the keyboard does not cover the examples.
        verticalArrangement = Arrangement.Top
    ) {
        Text(
            stringResource(Res.string.search_ideas_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.entrance(entrance, 0)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(Res.string.search_smart_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.entrance(entrance, 1)
        )
        Spacer(Modifier.height(20.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            modifier = Modifier.entrance(entrance, 2)
        ) {
            Examples.forEach { example ->
                val text = stringResource(example)
                SuggestionChip(onClick = { onUse(text) }, label = { Text(text) })
            }
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onAskAssistant, modifier = Modifier.entrance(entrance, 3)) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.ai_open))
        }
    }
}

private val Examples = listOf(
    Res.string.search_example_1,
    Res.string.search_example_2,
    Res.string.search_example_3,
    Res.string.search_example_4
)
