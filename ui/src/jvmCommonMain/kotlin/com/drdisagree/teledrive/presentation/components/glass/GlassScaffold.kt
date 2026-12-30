package com.drdisagree.teledrive.presentation.components.glass

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.FabPosition
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors
import com.drdisagree.teledrive.presentation.theme.brandBackdrop

@Composable
fun GlassScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    floatingActionButton: @Composable () -> Unit = {},
    floatingActionButtonPosition: FabPosition = FabPosition.End,
    containerColor: Color = MaterialTheme.colorScheme.background,
    contentColor: Color = contentColorFor(containerColor),
    contentWindowInsets: WindowInsets = ScaffoldDefaults.contentWindowInsets,
    backdrop: GlassBackdrop? = rememberScaffoldBackdrop(),
    content: @Composable (PaddingValues) -> Unit
) {
    CompositionLocalProvider(LocalGlassMenuBackdrop provides backdrop) {
        GlassScaffoldContent(
            backdrop = backdrop,
            modifier = modifier,
            topBar = topBar,
            bottomBar = bottomBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            floatingActionButtonPosition = floatingActionButtonPosition,
            containerColor = containerColor,
            contentColor = contentColor,
            contentWindowInsets = contentWindowInsets,
            content = content
        )
    }
}

@Composable
private fun GlassScaffoldContent(
    backdrop: GlassBackdrop?,
    modifier: Modifier,
    topBar: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit,
    floatingActionButton: @Composable () -> Unit,
    floatingActionButtonPosition: FabPosition,
    containerColor: Color,
    contentColor: Color,
    contentWindowInsets: WindowInsets,
    content: @Composable (PaddingValues) -> Unit
) {
    val brand = LocalBrandColors.current
        ?.takeIf { containerColor == MaterialTheme.colorScheme.background }
    Scaffold(
        modifier = modifier.brandBackdrop(brand, containerColor, containerColor.luminance() < 0.5f),
        topBar = {
            if (backdrop == null) {
                topBar()
            } else {
                Box(Modifier.glassFade(backdrop, containerColor)) {
                    CompositionLocalProvider(LocalGlassBackdrop provides backdrop) { topBar() }
                }
            }
        },
        bottomBar = bottomBar,
        snackbarHost = snackbarHost,
        floatingActionButton = floatingActionButton,
        floatingActionButtonPosition = floatingActionButtonPosition,
        containerColor = Color.Transparent,
        contentColor = contentColor,
        contentWindowInsets = contentWindowInsets
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .glassSource(backdrop)
                .then(if (backdrop == null) Modifier else Modifier.brandBackdrop(brand, containerColor, containerColor.luminance() < 0.5f))
        ) { content(padding) }
    }
}
