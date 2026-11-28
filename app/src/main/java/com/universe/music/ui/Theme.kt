package com.universe.music.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Teal = Color(0xFF45D6FF)
val Pink = Color(0xFFE84BF0)
val Violet = Color(0xFF8B3DFF)
val Night = Color(0xFF080426)
val Panel = Color(0xFF1A1250)
val Dim = Color(0xFFB4ACE0)

val Chamfer = RoundedCornerShape(14.dp)
val NeonBorder = BorderStroke(1.dp, Brush.linearGradient(listOf(Teal, Violet, Pink)))
val Backdrop = Brush.verticalGradient(listOf(Color(0xFF160A48), Night, Color(0xFF0B0533)))
val Glow = Brush.horizontalGradient(listOf(Pink, Violet, Teal))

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
            primary = Color(0xFFB57BFF),
            onPrimary = Night,
            secondary = Pink,
            secondaryContainer = Color(0xFF7B2CF0),
            onSecondaryContainer = Color.White,
            background = Night,
            onBackground = Color.White,
            surface = Night,
            onSurface = Color.White,
            onSurfaceVariant = Dim,
            surfaceContainer = Panel,
            surfaceContainerLow = Panel,
            surfaceContainerHigh = Panel,
            surfaceContainerHighest = Color(0xFF241866),
        ),
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White, content = content)
    }
}
