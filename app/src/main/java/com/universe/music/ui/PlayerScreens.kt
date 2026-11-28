package com.universe.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.data.LyricLine
import com.universe.music.data.LyricsRepository
import com.universe.music.data.Store
import com.universe.music.player.Sleep
import com.universe.music.player.SleepTimer
import com.universe.music.source.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private data class Progress(val position: Long = 0, val duration: Long = 0)

@Composable
private fun progress(vm: AppViewModel): Progress {
    val value by produceState(Progress(), vm.current?.id, vm.player) {
        while (true) {
            vm.player?.let { value = Progress(it.currentPosition.coerceAtLeast(0), it.duration.coerceAtLeast(0)) }
            delay(300)
        }
    }
    return value
}

private fun time(ms: Long) = "%d:%02d".format(ms / 60000, ms / 1000 % 60)

@Composable
fun MiniPlayer(vm: AppViewModel) {
    val track = vm.current ?: return
    val progress = progress(vm)
    var drag by remember { mutableStateOf(0f) }
    Column(
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clip(Chamfer).background(Panel).border(NeonBorder, Chamfer)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (drag < -120) vm.player?.seekToNext()
                        if (drag > 120) vm.player?.seekToPrevious()
                    },
                ) { _, amount -> drag += amount }
            }
            .clickable { vm.playerOpen = true },
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(track.thumbnailUrl, 44.dp)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Text(track.artist, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
            }
            LikeButton(vm, track)
            IconButton(vm::toggle) {
                if (vm.buffering) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(if (vm.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Putar atau jeda", tint = Teal)
                }
            }
        }
        LinearProgressIndicator(
            progress = { if (progress.duration > 0) progress.position.toFloat() / progress.duration else 0f },
            modifier = Modifier.fillMaxWidth().height(2.dp),
        )
    }
}

@Composable
private fun LikeButton(vm: AppViewModel, track: Track) {
    val liked = Store.isLiked(track.id)
    IconButton({ vm.toggleLike(track) }) {
        Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Suka", tint = if (liked) Pink else Color.White)
    }
}

private data class LyricsState(val loading: Boolean = true, val lines: List<LyricLine> = emptyList(), val failed: Boolean = false)

@Composable
private fun lyrics(track: Track, durationMs: Long, attempt: Int): LyricsState {
    // Tunggu durasi diketahui supaya versi lirik yang dipilih cocok.
    val ready = durationMs > 0
    val state by produceState(LyricsState(), track.id, ready, attempt) {
        value = LyricsState()
        if (!ready) return@produceState
        value = try {
            LyricsState(false, LyricsRepository.get(track.id, track.title, track.artist, durationMs))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LyricsState(false, failed = true)
        }
    }
    return state
}

@Composable
private fun LyricsView(vm: AppViewModel, state: LyricsState, position: Long, modifier: Modifier, onRetry: () -> Unit) {
    val list = rememberLazyListState()
    val synced = state.lines.firstOrNull()?.timeMs != null
    val active = if (synced) state.lines.indexOfLast { (it.timeMs ?: 0) <= position + 200 } else -1
    LaunchedEffect(active, state.lines) {
        if (active >= 0) list.animateScrollToItem((active - 2).coerceAtLeast(0))
    }
    when {
        state.loading -> Box(modifier, contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        state.failed -> Box(modifier, contentAlignment = Alignment.Center) {
            TextButton(onRetry) { Text("Lirik gagal dimuat. Coba lagi") }
        }
        state.lines.isEmpty() -> Box(modifier, contentAlignment = Alignment.Center) { Text("Lirik belum tersedia untuk lagu ini", color = Dim) }
        else -> LazyColumn(modifier, state = list, contentPadding = PaddingValues(16.dp)) {
            itemsIndexed(state.lines) { i, line ->
                Text(
                    line.text,
                    fontSize = 21.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        !synced || i == active -> Color.White
                        i < active -> Teal.copy(alpha = .55f)
                        else -> Color.White.copy(alpha = .35f)
                    },
                    modifier = Modifier.fillMaxWidth()
                        .clickable(enabled = line.timeMs != null) { line.timeMs?.let { vm.player?.seekTo(it) } }
                        .padding(vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun Controls(vm: AppViewModel, progress: Progress) {
    var scrub by remember(vm.current?.id) { mutableStateOf<Float?>(null) }
    val fraction = if (progress.duration > 0) progress.position.toFloat() / progress.duration else 0f
    Slider(
        value = scrub ?: fraction.coerceIn(0f, 1f),
        onValueChange = { scrub = it },
        onValueChangeFinished = {
            scrub?.let { vm.player?.seekTo((it * progress.duration).toLong()) }
            scrub = null
        },
        enabled = progress.duration > 0,
    )
    Row(Modifier.fillMaxWidth()) {
        Text(time(scrub?.let { (it * progress.duration).toLong() } ?: progress.position), color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(time(progress.duration), color = Dim, fontSize = 12.sp)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(vm::shuffleUpcoming) { Icon(Icons.Filled.Shuffle, "Acak antrean") }
        IconButton({ vm.player?.seekToPrevious() }) { Icon(Icons.Filled.SkipPrevious, "Sebelumnya", Modifier.size(36.dp)) }
        Box(
            Modifier.size(72.dp).clip(Hexagon).background(Teal).clickable(onClick = vm::toggle),
            contentAlignment = Alignment.Center,
        ) {
            if (vm.buffering) {
                CircularProgressIndicator(color = Night)
            } else {
                Icon(if (vm.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Putar atau jeda", Modifier.size(40.dp), tint = Night)
            }
        }
        IconButton({ vm.player?.seekToNext() }) { Icon(Icons.Filled.SkipNext, "Berikutnya", Modifier.size(36.dp)) }
        IconButton(vm::cycleRepeat) {
            Icon(
                if (vm.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                "Ulangi",
                tint = if (vm.repeatMode == androidx.media3.common.Player.REPEAT_MODE_OFF) Color.White else Teal,
            )
        }
    }
}

@Composable
fun PlayerScreen(vm: AppViewModel) {
    val track = vm.current ?: return
    val progress = progress(vm)
    var attempt by remember { mutableStateOf(0) }
    val lyrics = lyrics(track, progress.duration, attempt)
    val sleep by SleepTimer.state.collectAsState()
    val context = LocalContext.current

    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Backdrop).safeDrawingPadding()) {
            val art = minOf(maxWidth - 48.dp, maxHeight * 0.48f)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ vm.playerOpen = false }) { Icon(Icons.Filled.KeyboardArrowDown, "Tutup") }
                    Text("SEDANG DIPUTAR", color = Teal, letterSpacing = 2.sp, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
                    IconButton({ vm.sheet = Sheet.TrackMenu(track) }) { Icon(Icons.Filled.MoreVert, "Opsi") }
                }
                Artwork(track.thumbnailUrl, art, Modifier.padding(vertical = 0.dp).border(NeonBorder, Chamfer))
                Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            track.artist,
                            color = Dim,
                            maxLines = 1,
                            modifier = Modifier.clickable {
                                vm.playerOpen = false
                                vm.open(Page.Results(track.artist, track.artist))
                            },
                        )
                    }
                    LikeButton(vm, track)
                }
                Controls(vm, progress)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton({ vm.sheet = Sheet.Timer }) {
                        Icon(Icons.Filled.Bedtime, "Pewaktu tidur", tint = if (sleep == Sleep.Off) Dim else Teal)
                    }
                    IconButton({ vm.sheet = Sheet.Speed }) {
                        Icon(Icons.Filled.Speed, "Kecepatan", tint = if (vm.speed == 1f) Dim else Teal)
                    }
                    IconButton({ share(context, track) }) { Icon(Icons.Filled.Share, "Bagikan", tint = Dim) }
                    IconButton({ vm.sheet = Sheet.Queue }) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "Antrean", tint = Dim) }
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp).clip(Chamfer).background(Panel).border(NeonBorder, Chamfer)) {
                    Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("LIRIK", color = Teal, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton({ vm.lyricsOpen = true }, enabled = lyrics.lines.isNotEmpty()) { Text("LAYAR PENUH") }
                    }
                    LyricsView(vm, lyrics, progress.position, Modifier.fillMaxWidth().height(320.dp)) { attempt++ }
                }
                Text("Lirik dari LRCLIB", color = Dim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 16.dp))
            }
        }
    }

    if (vm.lyricsOpen) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().background(Backdrop).safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ vm.lyricsOpen = false }) { Icon(Icons.Filled.KeyboardArrowDown, "Tutup lirik") }
                    Column {
                        Text(track.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, color = Dim, fontSize = 12.sp, maxLines = 1)
                    }
                }
                LyricsView(vm, lyrics, progress.position, Modifier.fillMaxWidth().weight(1f)) { attempt++ }
                Controls(vm, progress)
            }
        }
    }
}
