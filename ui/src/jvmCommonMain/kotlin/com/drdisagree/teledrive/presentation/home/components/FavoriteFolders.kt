package com.drdisagree.teledrive.presentation.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.presentation.components.FolderGlyph
import com.drdisagree.teledrive.presentation.components.HorizontalScrollbar
import com.drdisagree.teledrive.presentation.components.contentsLabel
import com.drdisagree.teledrive.presentation.components.folderTint
import com.drdisagree.teledrive.presentation.components.horizontalBleed
import com.drdisagree.teledrive.presentation.components.horizontalFadingEdges
import com.drdisagree.teledrive.presentation.components.keyboardCollection
import com.drdisagree.teledrive.presentation.components.keyboardCollectionItem
import com.drdisagree.teledrive.presentation.components.rememberKeyboardCollection
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.home_section_favorites
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FavoriteFolders(folders: List<DriveFolder>, onOpenFolder: (String) -> Unit) {
    val listState = rememberLazyListState()
    val keyboard = rememberKeyboardCollection(listState, horizontal = true)
    Column(Modifier.horizontalBleed(16.dp)) {
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier
                .horizontalFadingEdges(listState, 24.dp)
                .keyboardCollection(
                    keyboard,
                    folders.size,
                    label = stringResource(Res.string.home_section_favorites)
                )
        ) {
            itemsIndexed(folders, key = { _, folder -> folder.id }) { index, folder ->
                val tint = folderTint(folder.icon, folder.id)
                Column(
                    modifier = Modifier
                        .keyboardCollectionItem(keyboard, index)
                        .width(CARD_WIDTH)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .background(
                            Brush.linearGradient(
                                listOf(tint.copy(alpha = 0.32f), tint.copy(alpha = 0.08f))
                            )
                        )
                        .clickable(role = Role.Button) { onOpenFolder(folder.id) }
                        .padding(14.dp)
                ) {
                    FolderGlyph(icon = folder.icon, modifier = Modifier.size(32.dp), seed = folder.id)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = folder.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = folder.contentsLabel(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        HorizontalScrollbar(listState, Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp))
    }
}

private val CARD_WIDTH = 148.dp
