package com.universe.music.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Teal = Color(0xFF45E3E0)
val Pink = Color(0xFFFF4FB0)
val Violet = Color(0xFF8B5CF6)
val Night = Color(0xFF080B16)
val Panel = Color(0xFF111A2B)
val Dim = Color(0xFFB6C4DA)

val Chamfer = CutCornerShape(topStart = 14.dp, bottomEnd = 14.dp)
val NeonBorder = BorderStroke(1.dp, Brush.linearGradient(listOf(Teal, Violet, Pink)))
val Backdrop = Brush.verticalGradient(listOf(Color(0xFF1B0F3A), Night, Night))

val Hexagon = GenericShape { size, _ ->
    moveTo(size.width * 0.25f, 0f)
    lineTo(size.width * 0.75f, 0f)
    lineTo(size.width, size.height * 0.5f)
    lineTo(size.width * 0.75f, size.height)
    lineTo(size.width * 0.25f, size.height)
    lineTo(0f, size.height * 0.5f)
    close()
}

@Composable
fun UniverseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Teal,
            onPrimary = Night,
            secondary = Pink,
            secondaryContainer = Color(0xFF16384A),
            onSecondaryContainer = Teal,
            background = Night,
            onBackground = Color.White,
            surface = Night,
            onSurface = Color.White,
            onSurfaceVariant = Dim,
            surfaceContainer = Panel,
            surfaceContainerLow = Panel,
            surfaceContainerHigh = Panel,
            surfaceContainerHighest = Color(0xFF18243A),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}
