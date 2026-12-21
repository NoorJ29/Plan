package com.borealis.planner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.borealis.planner.ui.theme.Aurora

/**
 * The app's background. It used to be an animated aurora; now it is the plain ground colour,
 * so the content is what you look at. The parameters stay so callers don't change.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun AuroraSky(intensity: Float, modifier: Modifier = Modifier, calm: Boolean = false) {
    Box(modifier.background(Aurora.Night))
}
