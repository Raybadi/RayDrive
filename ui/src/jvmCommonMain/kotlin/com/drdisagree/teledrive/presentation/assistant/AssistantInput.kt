package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.platform.LocalVoiceInput
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_attach
import com.drdisagree.teledrive.resources.ai_attach_remove
import com.drdisagree.teledrive.resources.ai_change_model
import com.drdisagree.teledrive.resources.ai_input_hint
import com.drdisagree.teledrive.resources.ai_input_hint_file
import com.drdisagree.teledrive.resources.ai_input_hint_photo
import com.drdisagree.teledrive.resources.ai_send
import com.drdisagree.teledrive.resources.ai_speak
import com.drdisagree.teledrive.resources.ai_stop
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AssistantInput(
    text: String,
    onTextChange: (String) -> Unit,
    busy: Boolean,
    photo: ByteArray?,
    fileName: String?,
    model: String?,
    onAttach: () -> Unit,
    onDropPhoto: () -> Unit,
    onDropFile: () -> Unit,
    onChangeModel: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    val canSend = (text.isNotBlank() || photo != null) && !busy
    val voice = LocalVoiceInput.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.3f to MaterialTheme.colorScheme.background
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            model?.let {
                AssistChip(
                    onClick = onChangeModel,
                    label = { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp)) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.ExpandMore,
                            contentDescription = stringResource(Res.string.ai_change_model),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
            fileName?.let {
                InputChip(
                    selected = true,
                    onClick = onDropFile,
                    label = { Text(it, maxLines = 1, overflow = TextOverflow.MiddleEllipsis) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(Res.string.ai_attach_remove),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            }
        }
        photo?.let {
            Box(Modifier.padding(vertical = 6.dp)) {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(84.dp).clip(MaterialTheme.shapes.large)
                )
                FilledTonalIconButton(
                    onClick = onDropPhoto,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp)
                ) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.ai_attach_remove),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            TextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = {
                    val hint = when {
                        photo != null -> Res.string.ai_input_hint_photo
                        fileName != null -> Res.string.ai_input_hint_file
                        else -> Res.string.ai_input_hint
                    }
                    Text(stringResource(hint), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                leadingIcon = {
                    IconButton(onClick = onAttach) {
                        Icon(
                            Icons.Outlined.AddPhotoAlternate,
                            contentDescription = stringResource(Res.string.ai_attach)
                        )
                    }
                },
                maxLines = 5,
                shape = RoundedCornerShape(28.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send
                ),
                keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                modifier = Modifier
                    .weight(1f)
                    .dpadExit()
                    .onPreviewKeyEvent { event ->
                        val enter = event.key == Key.Enter && !event.isShiftPressed
                        if (enter && event.type == KeyEventType.KeyDown && canSend) onSend()
                        enter
                    }
            )
            Spacer(Modifier.width(8.dp))
            val speak = voice != null && !busy && text.isEmpty() && photo == null
            FilledIconButton(
                onClick = {
                    when {
                        busy -> onStop()
                        speak -> voice.listen(onTextChange)
                        else -> onSend()
                    }
                },
                enabled = busy || speak || canSend,
                modifier = Modifier.size(56.dp)
            ) {
                val icon = when {
                    busy -> Icons.Filled.Stop
                    speak -> Icons.Filled.Mic
                    else -> Icons.AutoMirrored.Filled.Send
                }
                val label = when {
                    busy -> Res.string.ai_stop
                    speak -> Res.string.ai_speak
                    else -> Res.string.ai_send
                }
                Icon(icon, contentDescription = stringResource(label))
            }
        }
    }
}
