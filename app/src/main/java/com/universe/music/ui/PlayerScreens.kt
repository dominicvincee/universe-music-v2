package com.universe.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import kotlin.math.PI
import kotlin.math.sin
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
        Modifier.padding(horizontal = 8.dp, vertical = 4.dp).clip(Chamfer).background(Panel)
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
            Artwork(track.thumbnailUrl, 42.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
                Text(track.artist, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
            }
            LikeButton(vm, track)
            IconButton(vm::toggle) {
                if (vm.buffering) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Icon(if (vm.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", Modifier.size(32.dp))
                }
            }
        }
        LinearProgressIndicator(
            progress = { if (progress.duration > 0) progress.position.toFloat() / progress.duration else 0f },
            modifier = Modifier.fillMaxWidth().height(2.dp),
        )
    }
}

private const val TITLE_MS = 4_000L
private const val LYRICS_MS = 12_000L

/** Isi banner beranda: judul lagu dan lirik berjalan muncul bergantian, bergeser ke atas. */
@Composable
fun NowPlayingTicker(vm: AppViewModel, modifier: Modifier) {
    val track = vm.current
    if (track == null) {
        Box(modifier, contentAlignment = Alignment.CenterStart) {
            Text("Play a song to see it here", color = Dim, fontSize = 13.sp)
        }
        return
    }
    val progress = progress(vm)
    val lyrics = lyrics(track, progress.duration, 0)
    val synced = lyrics.lines.firstOrNull()?.timeMs != null
    val line = if (synced) lyrics.lines.lastOrNull { (it.timeMs ?: 0) <= progress.position + 200 }?.text else null
    var showLyrics by remember(track.id) { mutableStateOf(false) }
    LaunchedEffect(track.id, synced) {
        showLyrics = false
        while (synced) {
            delay(if (showLyrics) LYRICS_MS else TITLE_MS)
            showLyrics = !showLyrics
        }
    }
    // null = tampilkan judul; selain itu baris lirik yang sedang dinyanyikan.
    val content = if (showLyrics) line else null
    AnimatedContent(
        targetState = content,
        transitionSpec = {
            (slideInVertically(tween(450)) { it } + fadeIn(tween(450))) togetherWith
                (slideOutVertically(tween(450)) { -it } + fadeOut(tween(250)))
        },
        modifier = modifier.clipToBounds().clickable { vm.playerOpen = true },
        label = "lagu dan lirik",
    ) { lyric ->
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            if (lyric == null) {
                Text(if (vm.playing) "♫ NOW PLAYING" else "❚❚ PAUSED", color = Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(track.title, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 19.sp, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(lyric, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun LikeButton(vm: AppViewModel, track: Track) {
    val liked = Store.isLiked(track.id)
    IconButton({ vm.toggleLike(track) }) {
        Icon(if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Like", tint = Pink)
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
            TextButton(onRetry) { Text("Couldn't load lyrics. Try again") }
        }
        state.lines.isEmpty() -> Box(modifier, contentAlignment = Alignment.Center) { Text("No lyrics for this song yet", color = Dim) }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Controls(vm: AppViewModel, progress: Progress) {
    var scrub by remember(vm.current?.id) { mutableStateOf<Float?>(null) }
    val fraction = if (progress.duration > 0) progress.position.toFloat() / progress.duration else 0f
    val shown = scrub ?: fraction.coerceIn(0f, 1f)
    Slider(
        value = shown,
        onValueChange = { scrub = it },
        onValueChangeFinished = {
            scrub?.let { vm.player?.seekTo((it * progress.duration).toLong()) }
            scrub = null
        },
        enabled = progress.duration > 0,
        thumb = {
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFFB44BFF)).border(2.dp, Color(0xFFF0DCFF), CircleShape))
        },
        track = {
            Box(Modifier.fillMaxWidth().height(5.dp).clip(CircleShape).background(Color(0xFF3A2C80))) {
                Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xFFE3B8FF), Color(0xFFA24BFF)))))
            }
        },
    )
    Row(Modifier.fillMaxWidth()) {
        Text(time(scrub?.let { (it * progress.duration).toLong() } ?: progress.position), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(time(progress.duration), fontSize = 12.sp)
    }
    val accent = Color(0xFFC79BFF)
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        IconButton(vm::shuffleUpcoming) { Icon(Icons.Filled.Shuffle, "Shuffle queue", tint = accent) }
        IconButton({ vm.player?.seekToPrevious() }) { Icon(Icons.Filled.SkipPrevious, "Previous", Modifier.size(40.dp)) }
        Box(
            Modifier.size(74.dp).clip(CircleShape)
                .background(Brush.radialGradient(listOf(Color(0xFF4B1D9E), Night)))
                .border(3.dp, Brush.linearGradient(listOf(Color(0xFFE7C2FF), Violet, Color(0xFF6A7BFF))), CircleShape)
                .clickable(onClick = vm::toggle),
            contentAlignment = Alignment.Center,
        ) {
            if (vm.buffering) {
                CircularProgressIndicator()
            } else {
                Icon(if (vm.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", Modifier.size(40.dp))
            }
        }
        IconButton({ vm.player?.seekToNext() }) { Icon(Icons.Filled.SkipNext, "Next", Modifier.size(40.dp)) }
        IconButton(vm::cycleRepeat) {
            Icon(
                if (vm.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                "Repeat",
                tint = if (vm.repeatMode == androidx.media3.common.Player.REPEAT_MODE_OFF) accent else Teal,
            )
        }
    }
}

/** Hiasan batang suara; bergerak saat lagu diputar, bukan analisis audio asli. */
@Composable
private fun Bars(playing: Boolean) {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        while (playing) {
            phase.animateTo(phase.value + 6.2832f, tween(2400, easing = LinearEasing))
        }
    }
    Canvas(Modifier.fillMaxWidth().height(40.dp)) {
        val count = 36
        val step = size.width / count
        repeat(count) { i ->
            val envelope = sin(PI.toFloat() * (i + .5f) / count)
            val wave = .55f + .45f * sin(phase.value * (1 + i % 3) + i * 1.7f)
            val height = (size.height * envelope * wave).coerceAtLeast(3f)
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFA45BFF), Color(0x333A1D9E))),
                topLeft = Offset(i * step, size.height - height),
                size = Size(step * .7f, height),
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
    var expanded by rememberSaveable { mutableStateOf(false) }
    val sleep by SleepTimer.state.collectAsState()
    val context = LocalContext.current
    val scroll = rememberScrollState()
    LaunchedEffect(expanded) {
        if (expanded) {
            delay(150)
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    Surface(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Backdrop).safeDrawingPadding()) {
            val art = minOf(maxWidth - 64.dp, maxHeight * 0.42f)
            val side = (maxWidth - art) / 2
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().padding(4.dp)) {
                    IconButton({ vm.playerOpen = false }, Modifier.align(Alignment.CenterStart)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Back", Modifier.size(32.dp))
                    }
                    Text("Now Playing", fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center))
                    IconButton({ vm.sheet = Sheet.TrackMenu(track) }, Modifier.align(Alignment.CenterEnd)) {
                        Icon(Icons.Filled.MoreVert, "Options")
                    }
                }
                // Sampul lagu berikutnya mengintip di sisi kanan.
                Box(Modifier.fillMaxWidth().height(art + 16.dp).clipToBounds()) {
                    Artwork(
                        track.thumbnailUrl,
                        art,
                        Modifier.offset(x = side, y = 8.dp).border(1.dp, Violet.copy(alpha = .7f), Chamfer),
                    )
                    vm.queue.getOrNull(vm.index + 1)?.let { next ->
                        Artwork(next.thumbnailUrl, art, Modifier.offset(x = side + art + 14.dp, y = 8.dp))
                    }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            Icon(Icons.Filled.Bedtime, "Sleep timer", tint = if (sleep == Sleep.Off) Dim else Teal)
                        }
                        IconButton({ vm.sheet = Sheet.Speed }) {
                            Icon(Icons.Filled.Speed, "Speed", tint = if (vm.speed == 1f) Dim else Teal)
                        }
                        IconButton({ share(context, track) }) { Icon(Icons.Filled.Share, "Share", tint = Dim) }
                        IconButton({ vm.sheet = Sheet.Queue }) { Icon(Icons.AutoMirrored.Filled.QueueMusic, "Queue", tint = Dim) }
                    }
                    Bars(vm.playing && !vm.buffering)
                    Column(
                        Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp).clip(Chamfer)
                            .background(Panel.copy(alpha = .8f)).border(1.dp, Violet.copy(alpha = .8f), Chamfer),
                    ) {
                        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.MusicNote, null)
                            Text("Lyrics", modifier = Modifier.weight(1f).padding(start = 14.dp))
                            Icon(if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (expanded) "Hide lyrics" else "Show lyrics")
                        }
                        if (expanded) {
                            LyricsView(vm, lyrics, progress.position, Modifier.fillMaxWidth().height(320.dp)) { attempt++ }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Lyrics by LRCLIB", color = Dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
                                TextButton({ vm.lyricsOpen = true }, enabled = lyrics.lines.isNotEmpty()) { Text("Full screen") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (vm.lyricsOpen) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().background(Backdrop).safeDrawingPadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ vm.lyricsOpen = false }) { Icon(Icons.Filled.KeyboardArrowDown, "Close lyrics") }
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
