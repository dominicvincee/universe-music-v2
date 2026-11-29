package com.universe.music.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.universe.music.data.LocalMusic

@Composable
fun OfflineScreen(vm: AppViewModel) {
    val context = LocalContext.current
    fun granted() = ContextCompat.checkSelfPermission(context, LocalMusic.permission) == PackageManager.PERMISSION_GRANTED
    var allowed by remember { mutableStateOf(granted()) }
    var refresh by remember { mutableStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }

    // Cek ulang saat kembali dari pengaturan atau dari pengelola file.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allowed = granted()
                refresh++
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(allowed, refresh) { if (allowed) vm.loadLocal() }

    val state = vm.local
    val tracks = if (allowed) state.tracks else emptyList()
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, "Offline Mode") {
                IconButton({ refresh++ }, enabled = allowed) { Icon(Icons.Filled.Refresh, "Rescan") }
            }
            Text(
                "Music/UNIVERSE MUSIC • ${tracks.size} songs",
                color = Dim,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            if (!allowed) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Allow access to music files to play songs stored on this phone.")
                    Button({ ask.launch(LocalMusic.permission) }) { Text("Allow access") }
                    TextButton({
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                        )
                    }) { Text("Button not working? Open app settings") }
                }
            } else {
                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button({ vm.play(tracks) }, enabled = tracks.isNotEmpty()) { Text("Play") }
                    OutlinedButton({ vm.shufflePlay(tracks) }, enabled = tracks.isNotEmpty()) { Text("Shuffle") }
                }
                // Saat memindai ulang, daftar lama tetap ditampilkan.
                if (tracks.isEmpty()) StateNotice(state) { refresh++ }
            }
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { i, track ->
            TrackRow(
                track,
                active = vm.current?.id == track.id,
                onClick = { vm.play(tracks, i) },
                onMenu = { vm.sheet = Sheet.TrackMenu(track) },
                onQueue = { vm.enqueue(track) },
            )
        }
    }
}
