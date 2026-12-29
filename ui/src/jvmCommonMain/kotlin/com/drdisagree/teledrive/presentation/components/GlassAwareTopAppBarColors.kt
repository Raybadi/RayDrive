package com.drdisagree.teledrive.presentation.components

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.drdisagree.teledrive.presentation.components.glass.LocalGlassBackdrop
import com.drdisagree.teledrive.presentation.theme.LocalBrandColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun glassAwareTopAppBarColors(): TopAppBarColors = when {
    LocalGlassBackdrop.current != null -> TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent
    )

    LocalBrandColors.current != null ->
        TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)

    else -> TopAppBarDefaults.topAppBarColors()
}
