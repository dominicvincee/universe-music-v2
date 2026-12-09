package com.universe.music.ui

import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import com.universe.music.data.Cloud
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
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
import com.universe.music.data.Badges
import com.universe.music.data.Names
import com.universe.music.data.Standing
import com.universe.music.data.Tiers
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.universe.music.player.AudioSession
import com.universe.music.source.Quality
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun displayName() = Store.name.ifBlank { Store.DEFAULT_NAME }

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
                        Text("View profile", color = Dim, fontSize = 13.sp)
                    }
                }
                HorizontalDivider(color = Dim.copy(alpha = .25f))
                MenuRow(Icons.Filled.History, "Recently played") {
                    go {
                        vm.selectTab(Tab.LIBRARY)
                        vm.open(Page.History)
                    }
                }
                MenuRow(Icons.Filled.Bedtime, "Sleep timer") { go { vm.sheet = Sheet.Timer } }
                MenuRow(Icons.Filled.Settings, "Settings and privacy") { go { vm.open(Page.Settings) } }
            }
        }
    }
}

@Composable
fun ProfileScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var creatorEditing by remember { mutableStateOf(false) }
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
                vm.message = "Couldn't save photo"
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
        TopBar(vm, "Profile")
        Avatar(128.dp)
        NameTag(
            displayName(), Standing.role, Tiers.shown(Standing.monthMs, Standing.yearMs),
            fontSize = 24.sp, iconSize = 40.dp, modifier = Modifier.padding(12.dp),
        )
        BadgeRow(Store.equipped.toList(), Modifier.padding(bottom = 8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat(Store.playlists.size, "Playlist")
            Stat(Store.liked.size, "Liked")
            Stat(Store.folders.size, "Folder")
        }
        Button({ editing = true }, shape = Chamfer, modifier = Modifier.padding(top = 16.dp)) { Text("Edit name") }
        OutlinedButton({ vm.open(Page.RecapHub) }, shape = Chamfer) { Text("Recap & Wrapped") }
        if (Standing.isAdmin) OutlinedButton({ vm.open(Page.Admin) }, shape = Chamfer) { Text("Admin panel") }
        TextButton({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
            Text("Change profile photo")
        }
        StandingSection(vm) { creatorEditing = true }
        Text("Your name is saved to your account and follows you when you sign in. Your photo stays on this phone.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(16.dp))
    }
    if (editing) {
        NameDialog("Edit name", Store.name, "Save", { editing = false }) {
            if (Names.isAllowed(it)) Store.name = it else vm.message = "That name isn't allowed"
        }
    }
    if (creatorEditing) {
        NameDialog("Name on public playlists", Store.creatorName, "Save", { creatorEditing = false }) {
            if (Names.isAllowed(it)) Store.creatorName = it else vm.message = "That name isn't allowed"
        }
    }
}

@Composable
private fun StandingSection(vm: AppViewModel, onEditCreator: () -> Unit) {
    val context = LocalContext.current
    val account = Cloud.account
    val hour = 3_600_000L
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Tier", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        val month = Tiers.month(Standing.monthMs)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TierIcon(month, 36.dp)
            Column(Modifier.padding(start = 10.dp)) {
                Text("Bulan ini: ${month.label} • ${Standing.monthMs / hour} jam", fontWeight = FontWeight.SemiBold)
                val next = Tiers.nextMonth(Standing.monthMs)
                Text(
                    if (next == null) "Tier tertinggi bulan ini" else "Tinggal ${(next.second + hour - 1) / hour} jam lagi ke ${next.first.label}",
                    color = Dim, fontSize = 12.sp,
                )
            }
        }
        val year = Tiers.year(Standing.yearMs)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (year != null) TierIcon(year, 36.dp)
            Column(Modifier.padding(start = if (year != null) 10.dp else 0.dp)) {
                Text("Tahun ini: ${year?.label ?: "belum ada tier"} • ${Standing.yearMs / hour} jam", fontWeight = FontWeight.SemiBold)
                val next = Tiers.nextYear(Standing.yearMs)
                if (next != null) Text("Tinggal ${(next.second + hour - 1) / hour} jam lagi ke ${next.first.label}", color = Dim, fontSize = 12.sp)
            }
        }

        Text("Badge", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 10.dp))
        Text("Pilih sampai 3 badge untuk dipajang.", color = Dim, fontSize = 12.sp)
        val owned = (Store.earned.toList() + Standing.granted).distinct()
        Badges.all.forEach { badge ->
            val has = badge.id in owned
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(badge.name, fontWeight = FontWeight.SemiBold, color = if (has) Color.White else Dim)
                    Text(badge.how, color = Dim, fontSize = 12.sp)
                }
                if (has) {
                    val on = badge.id in Store.equipped
                    TextButton({ vm.toggleBadge(badge.id) }) { Text(if (on) "Lepas" else "Pasang") }
                } else {
                    Text("Terkunci", color = Dim, fontSize = 12.sp)
                }
            }
        }

        Text("Top Listener", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tampil di papan Top Listener")
                Text("Nama dan total dengarmu terlihat oleh pengguna yang login. Bawaan: mati.", color = Dim, fontSize = 12.sp)
            }
            Switch(Store.topOptIn, { vm.setTopOptIn(it) })
        }
        TextButton(onEditCreator, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
            Text("Nama di playlist publik: ${Store.creatorName.ifBlank { "pakai nama profil" }}")
        }
        if (Store.creatorName.isNotBlank()) TextButton({ Store.creatorName = "" }) { Text("Pakai nama profil lagi") }
        if (account != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("UID", color = Dim, fontSize = 12.sp)
                    Text(account.uid, fontSize = 12.sp)
                }
                TextButton({
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("UID", account.uid))
                    vm.message = "UID copied"
                }) { Text("Salin") }
            }
        }
    }
}

@Composable
private fun Stat(value: Int, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", color = Teal, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Dim, fontSize = 12.sp)
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, showBack: Boolean = true) {
    val context = LocalContext.current
    val equalizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
    var qualityOpen by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, "Settings", showBack)

            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Chamfer).background(Panel)
                    .clickable { vm.open(Page.Profile) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(68.dp)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    NameTag(displayName(), Standing.role, Tiers.shown(Standing.monthMs, Standing.yearMs), fontSize = 19.sp, iconSize = 30.dp)
                    Text(Cloud.account?.email ?: "Local profile", color = Dim, fontSize = 13.sp)
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
            }

            Group("Account") {
                MenuRow(Icons.Filled.Person, "Profile", "View and edit your profile") { vm.open(Page.Profile) }
                val account = Cloud.account
                if (account == null) {
                    MenuRow(Icons.AutoMirrored.Filled.Login, "Sign in", "Share playlists with friends") { vm.open(Page.Login) }
                } else {
                    MenuRow(Icons.AutoMirrored.Filled.Logout, "Logout", account.email, Pink) {
                        vm.signOut()
                    }
                }
                MenuRow(Icons.Filled.AutoAwesome, "Recap & Wrapped", "Ringkasan musik bulanan dan tahunan") { vm.open(Page.RecapHub) }
                MenuRow(Icons.Filled.GraphicEq, "Music Quality", Store.quality.label) { qualityOpen = !qualityOpen }
                if (qualityOpen) {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Quality.entries.forEach { quality ->
                            FilterChip(
                                selected = Store.quality == quality,
                                onClick = {
                                    Store.quality = quality
                                    Sources.music.clearCache()
                                },
                                label = { Text(quality.label) },
                                shape = CircleShape,
                            )
                        }
                    }
                    Text("Applies from the next song that loads.", color = Dim, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
                }
            }

            Group("Playback") {
                Toggle("Autoplay", "Play similar songs when the queue ends", Store.autoplay) { Store.autoplay = it }
                Toggle("Skip silence", "Skip silent parts inside songs", Store.skipSilence) { Store.skipSilence = it }
                MenuRow(Icons.Filled.Equalizer, "Equalizer", "Open the phone's equalizer") {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL)
                        .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioSession.id)
                        .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    try {
                        equalizer.launch(intent)
                    } catch (e: ActivityNotFoundException) {
                        vm.message = "This phone has no built-in equalizer"
                    }
                }
                MenuRow(Icons.Filled.Bedtime, "Sleep timer") { vm.sheet = Sheet.Timer }
            }

            Group("Privacy & storage") {
                MenuRow(Icons.Filled.Download, "Download Music") { vm.open(Page.Download) }
                Toggle("Private session", "Don't save play and search history", Store.privateSession) { Store.privateSession = it }
                MenuRow(Icons.Filled.Delete, "Clear play history") {
                    Store.clearRecent()
                    vm.message = "Play history cleared"
                }
                MenuRow(Icons.Filled.Delete, "Clear search history") {
                    Store.clearSearches()
                    vm.message = "Search history cleared"
                }
                MenuRow(Icons.Filled.Delete, "Clear cache", "Images, lyrics, and stream links") {
                    val images = SingletonImageLoader.get(context)
                    images.memoryCache?.clear()
                    images.diskCache?.clear()
                    LyricsRepository.clear()
                    Sources.music.clearCache()
                    vm.message = "Cache cleared"
                }
            }

            Group("About") {
                val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
                MenuRow(Icons.Filled.Info, "About App", "Universe Music $version • GPL-3.0 • InnerTubeX, NewPipeExtractor, LRCLIB") {}
            }
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    SectionTitle(title)
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(Chamfer).background(Panel.copy(alpha = .75f)).padding(vertical = 4.dp),
        content = content,
    )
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
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Pink, checkedThumbColor = Color.White))
    }
}
