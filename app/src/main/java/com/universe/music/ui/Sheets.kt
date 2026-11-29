package com.universe.music.ui

import com.universe.music.data.LocalMusic
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import com.universe.music.R
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.data.Store
import com.universe.music.player.Sleep
import com.universe.music.player.SleepTimer
import com.universe.music.source.Track
import kotlinx.coroutines.delay

fun share(context: Context, track: Track) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(
            Intent.EXTRA_TEXT,
            "${track.title} - ${track.artist}" +
                if (LocalMusic.isLocal(track.id)) "" else "\nhttps://music.youtube.com/watch?v=${track.id}",
        )
    context.startActivity(Intent.createChooser(intent, "Share song"))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheets(vm: AppViewModel) {
    val sheet = vm.sheet ?: return
    val close = { vm.sheet = null }
    when (sheet) {
        is Sheet.NewPlaylist -> NameDialog("New playlist", "", "Create", close) { name ->
            val created = Store.createPlaylist(name, sheet.folderId, sheet.first)
            if (sheet.first == null) {
                vm.playerOpen = false
                vm.open(Page.PlaylistPage(created.id))
            } else {
                vm.message = "Saved to $name"
            }
        }
        Sheet.NewFolder -> NameDialog("New playlist folder", "", "Create", close) { name ->
            val folder = Store.createFolder(name)
            vm.open(Page.FolderPage(folder.id))
        }
        else -> ModalBottomSheet(
            onDismissRequest = close,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = sheet == Sheet.Create),
        ) {
            when (sheet) {
                Sheet.Create -> CreatePanel(vm)
                is Sheet.TrackMenu -> TrackMenu(vm, sheet.track)
                is Sheet.AddToPlaylist -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    SectionTitle("Add to playlist")
                    MenuRow(Icons.AutoMirrored.Filled.PlaylistAdd, "New playlist") { vm.sheet = Sheet.NewPlaylist(first = sheet.track) }
                    Store.playlists.forEach { playlist ->
                        MenuRow(Icons.AutoMirrored.Filled.QueueMusic, playlist.name, "${playlist.tracks.size} songs") {
                            val added = Store.addToPlaylist(playlist.id, sheet.track)
                            vm.message = if (added) "Saved to ${playlist.name}" else "Already in ${playlist.name}"
                            close()
                        }
                    }
                }
                Sheet.Queue -> Queue(vm)
                Sheet.Timer -> Timer(vm)
                Sheet.Speed -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    SectionTitle("Playback speed")
                    listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                        MenuRow(if (vm.speed == speed) Icons.Filled.Check else Icons.Filled.Speed, "${speed}x") {
                            vm.player?.setPlaybackSpeed(speed)
                            close()
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun CreatePanel(vm: AppViewModel) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        ScreenTitle("Create")
        Image(
            painterResource(R.drawable.art_folder),
            null,
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).heightIn(max = 220.dp),
            contentScale = ContentScale.Fit,
        )
        Text("Create Playlist", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Make your own playlist\nand enjoy your music!", color = Dim, textAlign = TextAlign.Center, modifier = Modifier.padding(8.dp))
        Box(
            Modifier.padding(top = 12.dp).fillMaxWidth(.75f).height(48.dp).clip(CircleShape).background(Glow)
                .clickable { vm.sheet = Sheet.NewPlaylist() },
            contentAlignment = Alignment.Center,
        ) { Text("Create Now", fontWeight = FontWeight.Bold) }
        TextButton({ vm.sheet = Sheet.NewFolder }) {
            Icon(Icons.Filled.CreateNewFolder, null)
            Text("  Create playlist folder")
        }
        SectionTitle("Your Collections", "See All") {
            vm.sheet = null
            vm.selectTab(Tab.LIBRARY)
        }
        if (Store.playlists.isEmpty()) Text("No playlists yet", color = Dim, modifier = Modifier.padding(8.dp))
        Store.playlists.take(5).forEach { playlist ->
            val open = {
                vm.sheet = null
                vm.open(Page.PlaylistPage(playlist.id))
            }
            CollectionCard(playlist.name, "${playlist.tracks.size} songs", playlist.tracks.firstOrNull()?.thumbnailUrl, open) {
                IconButton(open) { Icon(Icons.Filled.MoreVert, "Manage playlist") }
            }
        }
    }
}

@Composable
private fun TrackMenu(vm: AppViewModel, track: Track) {
    val context = LocalContext.current
    fun done(action: () -> Unit) {
        vm.sheet = null
        action()
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        MenuRow(Icons.AutoMirrored.Filled.QueueMusic, track.title, track.artist, art = track.thumbnailUrl) {}
        MenuRow(Icons.AutoMirrored.Filled.PlaylistPlay, "Play next") { done { vm.playNext(track) } }
        MenuRow(Icons.AutoMirrored.Filled.QueueMusic, "Add to queue") { done { vm.enqueue(track) } }
        val liked = Store.isLiked(track.id)
        MenuRow(
            if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            if (liked) "Remove from Liked Songs" else "Like",
            tint = Pink,
        ) { done { vm.toggleLike(track) } }
        MenuRow(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to playlist") { vm.sheet = Sheet.AddToPlaylist(track) }
        if (!LocalMusic.isLocal(track.id)) {
            MenuRow(Icons.Filled.Radio, "Start song radio") { done { vm.startRadio(track) } }
        }
        MenuRow(Icons.Filled.Person, "View artist") {
            done {
                vm.playerOpen = false
                vm.lyricsOpen = false
                vm.open(Page.Results(track.artist, track.artist))
            }
        }
        MenuRow(Icons.Filled.Bedtime, "Sleep timer") { vm.sheet = Sheet.Timer }
        MenuRow(Icons.Filled.Share, "Share") { done { share(context, track) } }
    }
}

@Composable
private fun Queue(vm: AppViewModel) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = vm.index.coerceAtLeast(0))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Queue", color = Teal, fontWeight = FontWeight.Bold)
            Text("Autoplay similar songs", color = Dim, fontSize = 12.sp)
        }
        Switch(Store.autoplay, { Store.autoplay = it })
    }
    Row(Modifier.padding(horizontal = 8.dp)) {
        TextButton(vm::shuffleUpcoming) { Text("Shuffle upcoming") }
        TextButton({
            vm.player?.let { if (it.currentMediaItemIndex + 1 < it.mediaItemCount) it.removeMediaItems(it.currentMediaItemIndex + 1, it.mediaItemCount) }
        }) { Text("Clear upcoming") }
    }
    LazyColumn(state = list) {
        itemsIndexed(vm.queue) { i, track ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TrackRow(
                        track,
                        active = i == vm.index,
                        onClick = {
                            vm.player?.seekToDefaultPosition(i)
                            vm.player?.play()
                        },
                        onMenu = { vm.sheet = Sheet.TrackMenu(track) },
                    )
                }
                IconButton({ vm.player?.moveMediaItem(i, i - 1) }, enabled = i > 0, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                IconButton({ vm.player?.moveMediaItem(i, i + 1) }, enabled = i < vm.queue.lastIndex, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                IconButton({ vm.player?.removeMediaItem(i) }, enabled = i != vm.index, modifier = Modifier.size(32.dp)) { Icon(Icons.Filled.Close, "Remove") }
            }
        }
    }
}

@Composable
private fun Timer(vm: AppViewModel) {
    val sleep by SleepTimer.state.collectAsState()
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000)
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        SectionTitle("Sleep timer")
        val status = when (val s = sleep) {
            Sleep.Off -> "Off"
            Sleep.EndOfTrack -> "Stops at the end of this song"
            is Sleep.At -> {
                val left = ((s.endsAtMillis - now) / 1000).coerceAtLeast(0)
                "Stops in %d:%02d".format(left / 60, left % 60)
            }
        }
        Text(status, color = Dim, modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp))
        fun pick(action: () -> Unit) {
            action()
            vm.sheet = null
        }
        listOf(5, 10, 15, 30, 45, 60).forEach { minutes ->
            MenuRow(Icons.Filled.Bedtime, "$minutes minutes") { pick { SleepTimer.minutes(minutes) } }
        }
        MenuRow(Icons.Filled.Bedtime, "End of song") { pick { SleepTimer.state.value = Sleep.EndOfTrack } }
        if (sleep != Sleep.Off) MenuRow(Icons.Filled.Close, "Turn off timer", tint = Pink) { pick { SleepTimer.state.value = Sleep.Off } }
    }
}
