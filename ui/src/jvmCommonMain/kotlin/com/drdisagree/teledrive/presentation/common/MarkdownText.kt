package com.drdisagree.teledrive.presentation.common

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.Density
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.model.rememberMarkdownState

@Composable
fun MarkdownText(
    text: String,
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
    textScale: Float = 1f
) {
    val density = LocalDensity.current
    val openUrl by rememberUpdatedState(onOpenUrl)
    val uriHandler = remember {
        object : UriHandler {
            override fun openUri(uri: String) = openUrl(uri)
        }
    }
    CompositionLocalProvider(
        LocalUriHandler provides uriHandler,
        LocalDensity provides Density(density.density, density.fontScale * textScale)
    ) {
        // Text that grows keeps showing while the longer one is read.
        Markdown(rememberMarkdownState(text, retainState = true), modifier = modifier.fillMaxWidth())
    }
}
