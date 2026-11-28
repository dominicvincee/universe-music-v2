package com.universe.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.universe.music.player.largeArtwork
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.data.Store
import com.universe.music.source.Track
import java.util.Calendar

private val HOME_SHELVES = listOf(
    "SIKLUS HARIAN" to "lagu indonesia terbaru",
    "SEKTOR GLOBAL" to "top global hits",
    "LO-FI HACKERS" to "lofi chill beats",
    "SYNTHWAVE" to "synthwave",
)

private val GENRES = listOf(
    "Pop Indonesia" to "pop indonesia hits",
    "Cyberpunk" to "cyberpunk music",
    "Synthwave" to "synthwave",
    "Lo-Fi" to "lofi chill beats",
    "Anime" to "anime songs",
    "K-Pop" to "kpop hits",
    "Hip Hop" to "hip hop hits",
    "Rock" to "rock hits",
    "EDM" to "edm hits",
    "Dangdut" to "dangdut terbaru",
    "Jazz" to "jazz relax",
    "Galau" to "lagu galau indonesia",
)

@Composable
fun HomeScreen(vm: AppViewModel) {
    LaunchedEffect(Unit) { HOME_SHELVES.forEach { vm.loadShelf(it.second) } }
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..10 -> "SELAMAT PAGI"
            in 11..14 -> "SELAMAT SIANG"
            in 15..17 -> "SELAMAT SORE"
            else -> "SELAMAT MALAM"
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item { Header(greeting) { vm.accountOpen = true } }
        item {
            val featured = vm.shelves[HOME_SHELVES[0].second]?.tracks?.firstOrNull()
            Row(
                Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(140.dp).clip(Chamfer)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF35136B), Color(0xFF0E4A66))))
                    .border(NeonBorder, Chamfer)
                    .clickable(enabled = featured != null) { featured?.let { vm.startRadio(it) } }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("NEO-SOUND\nMALAM INI", fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Black)
                    Text(featured?.title ?: "Memuat…", color = Teal, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("▶ PUTAR RADIO", color = Pink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (featured != null) Artwork(featured.thumbnailUrl, 104.dp)
            }
        }
        if (Store.recent.isNotEmpty()) shelf(vm, "BARU DIPUTAR", Store.recent.take(15))
        HOME_SHELVES.forEach { (title, query) ->
            val state = vm.shelves[query]
            item {
                SectionTitle(title, "LIHAT SEMUA") { vm.open(Page.Results(title, query)) }
                StateNotice(state) { vm.loadShelf(query, retry = true) }
                CardRow(vm, state?.tracks.orEmpty())
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.shelf(vm: AppViewModel, title: String, tracks: List<Track>) {
    item {
        SectionTitle(title)
        CardRow(vm, tracks)
    }
}

@Composable
private fun CardRow(vm: AppViewModel, tracks: List<Track>) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(tracks) { i, track -> TrackCard(track) { vm.play(tracks, i) } }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.trackList(
    vm: AppViewModel,
    tracks: List<Track>,
) {
    itemsIndexed(tracks) { i, track ->
        TrackRow(
            track,
            active = vm.current?.id == track.id,
            onClick = { vm.play(tracks, i) },
            onMenu = { vm.sheet = Sheet.TrackMenu(track) },
            onQueue = { vm.enqueue(track) },
        )
    }
}

@Composable
fun SearchScreen(vm: AppViewModel) {
    val focus = LocalFocusManager.current
    fun run(q: String) {
        focus.clearFocus()
        vm.submitSearch(q)
    }
    val idle = vm.search == Loadable()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Header("PENCARIAN") { vm.accountOpen = true }
            OutlinedTextField(
                value = vm.query,
                onValueChange = { if (it.isEmpty()) vm.clearSearch() else vm.query = it },
                placeholder = { Text("Lagu atau artis") },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (vm.query.isNotEmpty()) IconButton(vm::clearSearch) { Icon(Icons.Filled.Close, "Hapus") }
                },
                singleLine = true,
                shape = Chamfer,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { run(vm.query) }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        if (idle) {
            if (Store.searches.isNotEmpty()) {
                item { SectionTitle("RIWAYAT PENCARIAN", "HAPUS") { Store.clearSearches() } }
                items(Store.searches.toList()) { q -> MenuRow(Icons.Filled.History, q) { run(q) } }
            }
            item {
                SectionTitle("PETA SEKTOR", "LIHAT SEMUA") { vm.open(Page.Genres) }
                Honeycomb(vm, GENRES.take(7))
            }
        } else {
            item { StateNotice(vm.search) { run(vm.query) } }
            trackList(vm, vm.search.tracks)
        }
    }
}

/** Tujuh hexagon dalam susunan sarang lebah 2-3-2. */
@Composable
private fun Honeycomb(vm: AppViewModel, genres: List<Pair<String, String>>) {
    LaunchedEffect(Unit) { genres.forEach { vm.loadShelf(it.second) } }
    // (kolom, baris) dalam satuan 0,75 lebar dan 1 tinggi hexagon. Urutan pertama di tengah.
    val slots = listOf(1f to 1f, 1f to 0f, 0f to .5f, 2f to .5f, 0f to 1.5f, 2f to 1.5f, 1f to 2f)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        val width = minOf(maxWidth, 420.dp) / 2.5f
        val height = width * 0.866f
        val left = (maxWidth - width * 2.5f) / 2
        Box(Modifier.fillMaxWidth().height(height * 3)) {
            genres.zip(slots).forEachIndexed { i, (genre, slot) ->
                val (name, query) = genre
                val color = if (i == 0) Pink else Teal
                Box(
                    Modifier.offset(x = left + width * 0.75f * slot.first, y = height * slot.second)
                        .size(width, height)
                        .padding(3.dp)
                        .clip(Hexagon)
                        .background(Brush.verticalGradient(listOf(color.copy(alpha = .35f), Panel)))
                        .clickable { vm.open(Page.Results(name.uppercase(), query)) },
                    contentAlignment = Alignment.Center,
                ) {
                    val art = vm.shelves[query]?.tracks?.firstOrNull()?.thumbnailUrl
                    if (art != null) {
                        AsyncImage(largeArtwork(art), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Box(
                        Modifier.fillMaxSize()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = .25f), Night.copy(alpha = .9f))))
                            .border(2.dp, color, Hexagon),
                    )
                    Text(
                        name.uppercase(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        lineHeight = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun LibraryScreen(vm: AppViewModel) {
    var section by rememberSaveable { mutableStateOf(0) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Header("BRANKAS DIGITAL") { vm.accountOpen = true }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Playlist", "Artis", "Riwayat").forEachIndexed { i, name ->
                    FilterChip(selected = section == i, onClick = { section = i }, label = { Text(name) }, shape = Chamfer)
                }
            }
        }
        when (section) {
            0 -> {
                item {
                    MenuRow(Icons.Filled.Favorite, "Lagu yang Disukai", "${Store.liked.size} lagu", Pink) { vm.open(Page.Liked) }
                }
                items(Store.folders.toList(), key = { it.id }) { folder ->
                    val count = Store.playlists.count { it.folderId == folder.id }
                    MenuRow(Icons.Filled.Folder, folder.name, "Folder • $count playlist") { vm.open(Page.FolderPage(folder.id)) }
                }
                playlistRows(vm, null)
                if (Store.playlists.isEmpty()) item { Hint("Tekan tombol Buat untuk membuat playlist atau folder.") }
            }
            1 -> {
                val artists = (Store.liked + Store.playlists.flatMap { it.tracks } + Store.recent)
                    .map { it.artist }.filter { it.isNotBlank() }.distinct().sorted()
                if (artists.isEmpty()) item { Hint("Artis muncul setelah kamu memutar atau menyimpan lagu.") }
                items(artists) { artist -> MenuRow(Icons.Filled.Person, artist) { vm.open(Page.Results(artist, artist)) } }
            }
            else -> {
                if (Store.recent.isEmpty()) item { Hint("Belum ada riwayat.") }
                trackList(vm, Store.recent.toList())
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.playlistRows(vm: AppViewModel, folderId: String?) {
    items(Store.playlists.filter { it.folderId == folderId }, key = { it.id }) { playlist ->
        MenuRow(Icons.Filled.LibraryMusic, playlist.name, "Playlist • ${playlist.tracks.size} lagu", art = playlist.tracks.firstOrNull()?.thumbnailUrl) {
            vm.open(Page.PlaylistPage(playlist.id))
        }
    }
}

@Composable
fun MenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = Teal,
    art: String? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art != null) {
            Artwork(art, 48.dp)
        } else {
            Box(Modifier.size(48.dp).clip(Chamfer).background(Panel), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = tint)
            }
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, color = Dim, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, color = Dim, modifier = Modifier.padding(24.dp))

@Composable
fun TopBar(vm: AppViewModel, title: String, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
        Text(title, color = Teal, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun PlayButtons(vm: AppViewModel, tracks: List<Track>) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button({ vm.play(tracks) }, enabled = tracks.isNotEmpty(), shape = Chamfer) {
            Icon(Icons.Filled.PlayArrow, null)
            Text("Putar")
        }
        OutlinedButton({ vm.shufflePlay(tracks) }, enabled = tracks.isNotEmpty(), shape = Chamfer) {
            Icon(Icons.Filled.Shuffle, null)
            Text(" Acak")
        }
    }
}

@Composable
fun PageScreen(vm: AppViewModel, page: Page) {
    when (page) {
        Page.Liked -> TrackPage(vm, "Lagu yang Disukai", Store.liked.toList(), "Tekan ikon hati pada lagu untuk menyimpannya.")
        Page.Genres -> LazyColumn(Modifier.fillMaxSize()) {
            item { TopBar(vm, "Semua genre") }
            items(GENRES) { (name, query) ->
                MenuRow(Icons.Filled.LibraryMusic, name) { vm.open(Page.Results(name.uppercase(), query)) }
            }
        }
        Page.History -> TrackPage(vm, "Baru diputar", Store.recent.toList(), "Belum ada riwayat.")
        Page.Settings -> SettingsScreen(vm)
        Page.Profile -> ProfileScreen(vm)
        is Page.Results -> {
            LaunchedEffect(page.query) { vm.loadShelf(page.query, retry = true) }
            val state = vm.shelves[page.query]
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    TopBar(vm, page.title)
                    PlayButtons(vm, state?.tracks.orEmpty())
                    StateNotice(state) { vm.loadShelf(page.query, retry = true) }
                }
                trackList(vm, state?.tracks.orEmpty())
            }
        }
        is Page.PlaylistPage -> PlaylistScreen(vm, page.id)
        is Page.FolderPage -> {
            val folder = Store.folders.firstOrNull { it.id == page.id } ?: return
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    TopBar(vm, folder.name) {
                        IconButton({
                            vm.back()
                            Store.deleteFolder(folder.id)
                        }) { Icon(Icons.Filled.Delete, "Hapus folder") }
                    }
                    OutlinedButton(
                        { vm.sheet = Sheet.NewPlaylist(folderId = folder.id) },
                        shape = Chamfer,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) { Text("+ Playlist baru di folder ini") }
                }
                playlistRows(vm, folder.id)
            }
        }
    }
}

@Composable
private fun TrackPage(vm: AppViewModel, title: String, tracks: List<Track>, empty: String) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, title)
            PlayButtons(vm, tracks)
            if (tracks.isEmpty()) Hint(empty)
        }
        trackList(vm, tracks)
    }
}

@Composable
private fun PlaylistScreen(vm: AppViewModel, id: String) {
    val playlist = Store.playlists.firstOrNull { it.id == id } ?: return
    var renaming by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, playlist.name) {
                IconButton({ renaming = true }) { Icon(Icons.Filled.Edit, "Ganti nama") }
                IconButton({ moving = true }) { Icon(Icons.Filled.Folder, "Pindah folder") }
                IconButton({ deleting = true }) { Icon(Icons.Filled.Delete, "Hapus playlist") }
            }
            PlayButtons(vm, playlist.tracks)
            if (playlist.tracks.isEmpty()) Hint("Playlist masih kosong. Buka opsi lagu (⋮) lalu pilih Tambahkan ke playlist.")
        }
        itemsIndexed(playlist.tracks, key = { _, t -> t.id }) { i, track ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    TrackRow(
                        track,
                        active = vm.current?.id == track.id,
                        onClick = { vm.play(playlist.tracks, i) },
                        onMenu = { vm.sheet = Sheet.TrackMenu(track) },
                        onQueue = { vm.enqueue(track) },
                    )
                }
                IconButton({ Store.removeFromPlaylist(id, track.id) }) { Icon(Icons.Filled.Close, "Keluarkan", tint = Dim) }
            }
        }
    }

    if (renaming) NameDialog("Ganti nama playlist", playlist.name, "Simpan", { renaming = false }) { Store.renamePlaylist(id, it) }
    if (moving) {
        AlertDialog(
            onDismissRequest = { moving = false },
            title = { Text("Pindahkan ke") },
            text = {
                LazyColumn {
                    items(listOf<Pair<String?, String>>(null to "Tanpa folder") + Store.folders.map { it.id to it.name }) { (folderId, name) ->
                        MenuRow(Icons.Filled.Folder, name) {
                            Store.movePlaylist(id, folderId)
                            moving = false
                        }
                    }
                }
            },
            confirmButton = { TextButton({ moving = false }) { Text("Tutup") } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Hapus playlist?") },
            text = { Text(playlist.name) },
            confirmButton = {
                TextButton({
                    vm.back()
                    Store.deletePlaylist(id)
                }) { Text("Hapus", color = Pink) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text("Batal") } },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Nama") }) },
        confirmButton = {
            TextButton(
                {
                    onDismiss()
                    onSave(name.trim())
                },
                enabled = name.isNotBlank(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Batal") } },
    )
}
