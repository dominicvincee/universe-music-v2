package com.universe.music.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.SingletonImageLoader
import com.universe.music.Sources
import com.universe.music.data.LyricsRepository
import com.universe.music.data.Store
import com.universe.music.player.AudioSession
import com.universe.music.source.Quality
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun displayName() = Store.name.ifBlank { "Pendengar" }

/** Panel samping yang muncul saat emblem di kiri atas ditekan. */
@Composable
fun AccountDrawer(vm: AppViewModel) {
    if (!vm.accountOpen) return
    fun go(action: () -> Unit) {
        vm.accountOpen = false
        action()
    }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = .6f))
            .clickable(remember { MutableInteractionSource() }, indication = null) { vm.accountOpen = false },
    ) {
        Surface(Modifier.fillMaxHeight().fillMaxWidth(.84f), color = Panel, contentColor = Color.White) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState())) {
                Row(
                    Modifier.fillMaxWidth().clickable { go { vm.open(Page.Profile) } }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(56.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(displayName(), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text("Lihat profil", color = Dim, fontSize = 13.sp)
                    }
                }
                HorizontalDivider(color = Dim.copy(alpha = .25f))
                MenuRow(Icons.Filled.History, "Baru diputar") {
                    go {
                        vm.selectTab(Tab.LIBRARY)
                        vm.open(Page.History)
                    }
                }
                MenuRow(Icons.Filled.Bedtime, "Pewaktu tidur") { go { vm.sheet = Sheet.Timer } }
                MenuRow(Icons.Filled.Settings, "Pengaturan dan privasi") { go { vm.open(Page.Settings) } }
            }
        }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            // Disalin ke penyimpanan aplikasi supaya tetap bisa dibuka setelah restart.
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val target = File(context.filesDir, "profile-${System.currentTimeMillis()}")
                    context.contentResolver.openInputStream(uri)!!.use { input ->
                        target.outputStream().use { input.copyTo(it) }
                    }
                    target.absolutePath
                }.getOrNull()
            }
            if (saved == null) {
                vm.message = "Foto gagal disimpan"
            } else {
                Store.photo?.let { File(it).delete() }
                Store.photo = saved
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopBar(vm, "Profil")
        Avatar(128.dp)
        Text(displayName(), fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat(Store.playlists.size, "Playlist")
            Stat(Store.liked.size, "Disukai")
            Stat(Store.folders.size, "Folder")
        }
        Button({ editing = true }, shape = Chamfer, modifier = Modifier.padding(top = 16.dp)) { Text("Edit nama") }
        TextButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("Ganti foto profil")
        }
        Text("Profil disimpan di HP ini saja.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
    }
    if (editing) NameDialog("Edit nama", Store.name, "Simpan", { editing = false }) { Store.name = it }
}

@Composable
private fun Stat(value: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", color = Teal, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Dim, fontSize = 12.sp)
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val equalizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, "Pengaturan dan privasi")

            SectionTitle("AKUN")
            MenuRow(Icons.Filled.Person, displayName(), "Lihat dan edit profil") { vm.open(Page.Profile) }

            SectionTitle("PEMUTARAN")
            Toggle("Autoplay", "Putar lagu serupa saat antrean habis", Store.autoplay) { Store.autoplay = it }
            Toggle("Lewati bagian hening", "Percepat jeda tanpa suara di dalam lagu", Store.skipSilence) { Store.skipSilence = it }
            MenuRow(Icons.Filled.Equalizer, "Equalizer", "Buka equalizer bawaan HP") {
                val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                    .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioSession.id)
                    .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                try {
                    equalizer.launch(intent)
                } catch (e: ActivityNotFoundException) {
                    vm.message = "HP ini tidak punya equalizer bawaan"
                }
            }
            MenuRow(Icons.Filled.Bedtime, "Pewaktu tidur") { vm.sheet = Sheet.Timer }

            SectionTitle("KUALITAS AUDIO")
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Quality.entries.forEach { quality ->
                    FilterChip(
                        selected = Store.quality == quality,
                        onClick = {
                            Store.quality = quality
                            Sources.music.clearCache()
                        },
                        label = { Text(quality.label) },
                        shape = Chamfer,
                    )
                }
            }
            Text("Berlaku mulai lagu berikutnya yang dimuat.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))

            SectionTitle("PRIVASI")
            Toggle("Sesi pribadi", "Jangan simpan riwayat putar dan pencarian", Store.privateSession) { Store.privateSession = it }
            MenuRow(Icons.Filled.Delete, "Hapus riwayat putar") {
                Store.clearRecent()
                vm.message = "Riwayat putar dihapus"
            }
            MenuRow(Icons.Filled.Delete, "Hapus riwayat pencarian") {
                Store.clearSearches()
                vm.message = "Riwayat pencarian dihapus"
            }

            SectionTitle("PENYIMPANAN")
            MenuRow(Icons.Filled.Delete, "Hapus cache", "Gambar, lirik, dan alamat stream") {
                val images = SingletonImageLoader.get(context)
                images.memoryCache?.clear()
                images.diskCache?.clear()
                LyricsRepository.clear()
                Sources.music.clearCache()
                vm.message = "Cache dihapus"
            }

            SectionTitle("TENTANG")
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            MenuRow(Icons.Filled.Info, "Universe Music $version", "GPL-3.0 • InnerTubeX, NewPipeExtractor, LRCLIB") {}
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title)
            Text(subtitle, color = Dim, fontSize = 12.sp)
        }
        Switch(checked, onChange)
    }
}
