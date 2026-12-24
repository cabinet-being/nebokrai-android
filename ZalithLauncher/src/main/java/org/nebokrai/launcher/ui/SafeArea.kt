package org.nebokrai.launcher.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Keeps content clear of the system bars and of the camera cutout (in landscape it is on a side, not on top). */
@Composable
fun Modifier.nbSafeArea(): Modifier = windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
