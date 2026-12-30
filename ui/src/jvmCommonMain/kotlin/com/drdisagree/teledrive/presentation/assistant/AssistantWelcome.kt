package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_empty_text
import com.drdisagree.teledrive.resources.ai_empty_title
import com.drdisagree.teledrive.resources.ai_favorite_remove
import com.drdisagree.teledrive.resources.ai_favorites
import com.drdisagree.teledrive.resources.ai_setup_needed
import com.drdisagree.teledrive.resources.ai_setup_needed_text
import com.drdisagree.teledrive.resources.ai_suggest_1
import com.drdisagree.teledrive.resources.ai_suggest_10
import com.drdisagree.teledrive.resources.ai_suggest_2
import com.drdisagree.teledrive.resources.ai_suggest_3
import com.drdisagree.teledrive.resources.ai_suggest_4
import com.drdisagree.teledrive.resources.ai_suggest_5
import com.drdisagree.teledrive.resources.ai_suggest_6
import com.drdisagree.teledrive.resources.ai_suggest_7
import com.drdisagree.teledrive.resources.ai_suggest_8
import com.drdisagree.teledrive.resources.ai_suggest_9
import com.drdisagree.teledrive.resources.ai_try_ask
import com.drdisagree.teledrive.resources.ai_try_tell
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AssistantWelcome(
    ready: Boolean?,
    favorites: List<String>,
    onSetUp: () -> Unit,
    onAsk: (String) -> Unit,
    onRemoveFavorite: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val entrance = rememberEntranceState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Raybot(Modifier.entrance(entrance, 0).size(112.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(Res.string.ai_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.entrance(entrance, 1)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(if (ready == false) Res.string.ai_setup_needed_text else Res.string.ai_empty_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.entrance(entrance, 2)
        )
        Spacer(Modifier.height(24.dp))
        if (ready == false) {
            Button(onClick = onSetUp, modifier = Modifier.entrance(entrance, 3)) {
                Text(stringResource(Res.string.ai_setup_needed))
            }
        } else if (ready == true) {
            if (favorites.isNotEmpty()) {
                Section(Res.string.ai_favorites, Modifier.entrance(entrance, 3)) {
                    favorites.forEach { text ->
                        InputChip(
                            selected = false,
                            onClick = { onAsk(text) },
                            label = { Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                IconButton(onClick = { onRemoveFavorite(text) }, modifier = Modifier.size(24.dp)) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = stringResource(Res.string.ai_favorite_remove),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }
            Suggestions(Res.string.ai_try_tell, Commands, onAsk, Modifier.entrance(entrance, 4))
            Suggestions(Res.string.ai_try_ask, Questions, onAsk, Modifier.entrance(entrance, 5))
        }
    }
}

@Composable
private fun Suggestions(title: StringResource, texts: List<StringResource>, onAsk: (String) -> Unit, modifier: Modifier) {
    Section(title, modifier) {
        texts.forEach { suggestion ->
            val text = stringResource(suggestion)
            SuggestionChip(onClick = { onAsk(text) }, label = { Text(text) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: StringResource, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().widthIn(max = 640.dp).padding(bottom = 16.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

private val Commands = listOf(
    Res.string.ai_suggest_2,
    Res.string.ai_suggest_7,
    Res.string.ai_suggest_8,
    Res.string.ai_suggest_5,
    Res.string.ai_suggest_6
)
private val Questions = listOf(
    Res.string.ai_suggest_1,
    Res.string.ai_suggest_3,
    Res.string.ai_suggest_4,
    Res.string.ai_suggest_9,
    Res.string.ai_suggest_10
)
