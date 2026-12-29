package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors
import com.drdisagree.teledrive.presentation.theme.brandHero
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_empty_text
import com.drdisagree.teledrive.resources.ai_empty_title
import com.drdisagree.teledrive.resources.ai_setup
import com.drdisagree.teledrive.resources.ai_setup_needed
import com.drdisagree.teledrive.resources.ai_setup_needed_text
import com.drdisagree.teledrive.resources.ai_suggest_1
import com.drdisagree.teledrive.resources.ai_suggest_2
import com.drdisagree.teledrive.resources.ai_suggest_3
import com.drdisagree.teledrive.resources.ai_suggest_4
import com.drdisagree.teledrive.resources.ai_suggest_5
import com.drdisagree.teledrive.resources.ai_suggest_6
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssistantWelcome(
    ready: Boolean?,
    onSetUp: () -> Unit,
    onAsk: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val entrance = rememberEntranceState()
    val brand = LocalBrandColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .entrance(entrance, 0)
                .size(80.dp)
                .clip(CircleShape)
                .then(
                    if (brand == null) Modifier.background(MaterialTheme.colorScheme.primaryContainer)
                    else Modifier.brandHero(brand)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = if (brand == null) MaterialTheme.colorScheme.onPrimaryContainer else Color.White,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(if (ready == false) Res.string.ai_setup_needed else Res.string.ai_empty_title),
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
                Text(stringResource(Res.string.ai_setup))
            }
        } else if (ready == true) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.entrance(entrance, 3)
            ) {
                Suggestions.forEach { suggestion ->
                    val text = stringResource(suggestion)
                    SuggestionChip(onClick = { onAsk(text) }, label = { Text(text) })
                }
            }
        }
    }
}

private val Suggestions = listOf(
    Res.string.ai_suggest_1,
    Res.string.ai_suggest_2,
    Res.string.ai_suggest_3,
    Res.string.ai_suggest_4,
    Res.string.ai_suggest_5,
    Res.string.ai_suggest_6
)
