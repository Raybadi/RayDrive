package com.drdisagree.teledrive.presentation.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.HorizontalScrollbar
import com.drdisagree.teledrive.presentation.components.horizontalBleed
import com.drdisagree.teledrive.presentation.components.horizontalFadingEdges
import com.drdisagree.teledrive.presentation.components.keyboardCollection
import com.drdisagree.teledrive.presentation.components.keyboardCollectionItem
import com.drdisagree.teledrive.presentation.components.rememberKeyboardCollection
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.memories_last_year
import com.drdisagree.teledrive.resources.memories_title
import com.drdisagree.teledrive.resources.memories_years
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun Memories(files: List<DriveFile>, onOpen: (String) -> Unit) {
    val thisYear = LocalDate.now().year
    val state = rememberLazyListState()
    val keyboard = rememberKeyboardCollection(state, horizontal = true)
    Column(Modifier.horizontalBleed(16.dp)) {
        LazyRow(
            state = state,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier
                .horizontalFadingEdges(state, 24.dp)
                .keyboardCollection(keyboard, files.size, label = stringResource(Res.string.memories_title))
        ) {
            itemsIndexed(files, key = { _, it -> it.id }) { index, file ->
                val years = thisYear -
                    Instant.ofEpochMilli(file.createdAt).atZone(ZoneId.systemDefault()).year
                Box(
                    modifier = Modifier
                        .keyboardCollectionItem(keyboard, index)
                        .size(width = 136.dp, height = 176.dp)
                        .clip(MaterialTheme.shapes.extraLarge)
                        .clickable(role = Role.Button) { onOpen(file.id) }
                ) {
                    FileThumbnail(file = file, contentDescription = file.name, modifier = Modifier.fillMaxSize())
                    Text(
                        text = if (years == 1) {
                            stringResource(Res.string.memories_last_year)
                        } else {
                            stringResource(Res.string.memories_years, years)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                            .padding(start = 12.dp, top = 28.dp, end = 12.dp, bottom = 10.dp)
                    )
                }
            }
        }
        HorizontalScrollbar(state, Modifier.padding(start = 16.dp, top = 6.dp, end = 16.dp))
    }
}
