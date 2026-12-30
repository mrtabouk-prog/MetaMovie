package com.metamovie.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

val Night = Color(0xFF080B1A)
val Surface1 = Color(0xFF141933)
val Red = Color(0xFFE5182B)
val Blue = Color(0xFF2F7BFF)
val Gold = Color(0xFFFFC857)
val Mist = Color(0xFFA7ADC8)

@Composable
fun MetaTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Red, onPrimary = Color.White, secondary = Blue,
        background = Night, onBackground = Color.White,
        surface = Night, onSurface = Color.White,
        surfaceVariant = Surface1, onSurfaceVariant = Mist,
        secondaryContainer = Surface1, onSecondaryContainer = Color.White
    )
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }
}
