package com.universe.music.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.R

@Composable
fun BottomBar(vm: AppViewModel) {
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF100945))
            .border(1.dp, Violet.copy(alpha = .45f), shape).navigationBarsPadding().height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Item(vm, Tab.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home)
        Item(vm, Tab.LIBRARY, "Library", Icons.Filled.MusicNote, Icons.Outlined.MusicNote)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(58.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color(0xFF8A35E8), Color(0xFF1E0B62))))
                    .border(3.dp, Brush.linearGradient(listOf(Color(0xFFF0C4FF), Violet, Color(0xFF5F7BFF))), CircleShape)
                    .clickable(onClick = vm::openPlayer),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.PlayArrow, "Now playing", Modifier.size(34.dp)) }
        }
        Item(vm, Tab.SEARCH, "Explore", Icons.Filled.Explore, Icons.Outlined.Explore)
        Item(vm, Tab.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    }
}

@Composable
private fun RowScope.Item(vm: AppViewModel, tab: Tab, label: String, filled: ImageVector, outlined: ImageVector) {
    val selected = vm.tab == tab
    val color = if (selected) Teal else Dim
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable { vm.selectTab(tab) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(if (selected) filled else outlined, null, Modifier.size(28.dp), tint = color)
        Text(label, color = color, fontSize = 11.sp)
    }
}

@Composable
fun SplashScreen() {
    val progress by rememberInfiniteTransition(label = "memuat").animateFloat(
        initialValue = .08f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Restart),
        label = "bar",
    )
    // pointerInput kosong menahan sentuhan agar tidak tembus ke layar di belakang.
    Column(
        Modifier.fillMaxSize().background(Color(0xFF0A0538)).pointerInput(Unit) {}.safeDrawingPadding().padding(bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painterResource(R.drawable.art_splash),
            "Universe Music",
            Modifier.weight(1f).fillMaxWidth(),
            contentScale = ContentScale.Fit,
        )
        Box(Modifier.padding(top = 12.dp).fillMaxWidth(.65f).height(10.dp).clip(CircleShape).border(1.dp, Violet, CircleShape)) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(CircleShape).background(Glow))
        }
        Text("Loading your universe... ♫", fontSize = 14.sp, modifier = Modifier.padding(top = 14.dp))
    }
}
