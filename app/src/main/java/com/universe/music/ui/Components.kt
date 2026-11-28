package com.universe.music.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.universe.music.R
import com.universe.music.data.Store
import java.io.File
import com.universe.music.source.Track

@Composable
fun Logo(modifier: Modifier = Modifier) {
    Text(
        "UNIVERSE\nMUSIC",
        modifier = modifier,
        textAlign = TextAlign.Center,
        style = TextStyle(
            brush = Brush.linearGradient(listOf(Teal, Color(0xFFB9A4FF), Pink)),
            fontSize = 19.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
        ),
    )
}

/** Judul halaman di kiri dengan tombol aksi di kanan. */
@Composable
fun ScreenTitle(title: String, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Foto profil; sebelum dipilih, memakai karakter bawaan. */
@Composable
fun Avatar(size: Dp) {
    val modifier = Modifier.size(size).clip(CircleShape).border(2.dp, Glow, CircleShape)
    val photo = Store.photo
    if (photo == null) {
        Image(painterResource(R.drawable.art_avatar), null, modifier, contentScale = ContentScale.Crop)
    } else {
        AsyncImage(File(photo), null, modifier, contentScale = ContentScale.Crop)
    }
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        if (action != null) TextButton(onAction) { Text("$action  ›", fontSize = 13.sp, color = Dim) }
    }
}

@Composable
fun Artwork(url: String?, size: Dp, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.size(size).clip(Chamfer).background(Panel),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track,
    active: Boolean,
    onClick: () -> Unit,
    onMenu: () -> Unit,
    onQueue: (() -> Unit)? = null,
) {
    SwipeToQueue(track.id, onQueue) { slide ->
    Row(
        slide.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onMenu)
            .padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(track.thumbnailUrl, 50.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                track.title,
                color = if (active) Teal else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(track.artist, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onMenu) { Icon(Icons.Filled.MoreVert, "Song options", tint = Dim) }
    }
    }
}

/** Geser baris ke kanan lalu lepas untuk memasukkan lagu ke antrean. */
@Composable
private fun SwipeToQueue(key: String, onQueue: (() -> Unit)?, content: @Composable (Modifier) -> Unit) {
    if (onQueue == null) {
        content(Modifier)
        return
    }
    val action by rememberUpdatedState(onQueue)
    var offset by remember(key) { mutableStateOf(0f) }
    val shown by animateFloatAsState(offset, label = "geser")
    val density = LocalDensity.current
    val threshold = with(density) { 88.dp.toPx() }
    val limit = with(density) { 120.dp.toPx() }
    Box(
        Modifier.pointerInput(key) {
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (offset >= threshold) action()
                    offset = 0f
                },
                onDragCancel = { offset = 0f },
            ) { _, amount -> offset = (offset + amount).coerceIn(0f, limit) }
        },
    ) {
        if (shown > 1f) {
            Box(
                Modifier.matchParentSize().background(if (offset >= threshold) Teal else Panel).padding(start = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    "Add to queue",
                    tint = if (offset >= threshold) Night else Teal,
                )
            }
        }
        content(Modifier.offset { IntOffset(shown.roundToInt(), 0) }.background(if (shown > 1f) Night else Color.Transparent))
    }
}

@Composable
fun TrackCard(track: Track, onClick: () -> Unit) {
    Column(Modifier.width(104.dp).clickable(onClick = onClick)) {
        Artwork(track.thumbnailUrl, 104.dp)
        Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        Text(track.artist, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
    }
}

@Composable
fun StateNotice(state: Loadable?, onRetry: () -> Unit) {
    if (state == null || (!state.loading && state.error == null)) return
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.loading) {
            CircularProgressIndicator()
        } else {
            Text(state.error.orEmpty(), color = Dim)
            Button(onRetry, shape = Chamfer) { Text("Try again") }
        }
    }
}
