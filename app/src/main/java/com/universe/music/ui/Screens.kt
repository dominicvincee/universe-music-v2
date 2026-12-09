package com.universe.music.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Share
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.universe.music.R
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
import androidx.compose.material.icons.automirrored.filled.QueueMusic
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
import androidx.compose.material3.Switch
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
    "New Indonesian Songs" to "lagu indonesia terbaru",
    "Global Hits" to "top global hits",
    "Lo-Fi Beats" to "lofi chill beats",
    "Synthwave" to "synthwave",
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
            in 4..10 -> "Good Morning"
            in 11..17 -> "Good Afternoon"
            else -> "Good Evening"
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                Box(
                    Modifier.align(Alignment.CenterStart).padding(start = 4.dp)
                        .clickable(onClickLabel = "Open account menu") { vm.accountOpen = true },
                ) { Avatar(46.dp) }
                Logo(Modifier.align(Alignment.Center))
                IconButton({ vm.selectTab(Tab.SEARCH) }, Modifier.align(Alignment.CenterEnd)) {
                    Icon(Icons.Filled.Search, "Search", Modifier.size(28.dp))
                }
            }
        }
        item { Banner(vm, greeting) }
        items(vm.topCards) { card -> TopListenerCard(card, vm) }
        if (Store.recent.isNotEmpty()) {
            item {
                SectionTitle("Recently Played", "See All") { vm.open(Page.History) }
                CardRow(vm, Store.recent.take(15))
            }
        }
        item {
            SectionTitle("Your Playlist", "See All") { vm.selectTab(Tab.LIBRARY) }
            CollectionCard("My Favorites", "${Store.liked.size} songs", null, { vm.open(Page.Liked) }) {
                PlayCircle(36.dp) { vm.play(Store.liked.toList()) }
            }
            Store.playlists.take(2).forEach { playlist ->
                CollectionCard(playlist.name, "${playlist.tracks.size} songs", playlist.tracks.firstOrNull()?.thumbnailUrl, { vm.open(Page.PlaylistPage(playlist.id)) }) {
                    PlayCircle(36.dp) { vm.play(playlist.tracks) }
                }
            }
        }
        HOME_SHELVES.forEach { (title, query) ->
            val state = vm.shelves[query]
            item {
                SectionTitle(title, "See All") { vm.open(Page.Results(title, query)) }
                StateNotice(state) { vm.loadShelf(query, retry = true) }
                CardRow(vm, state?.tracks.orEmpty())
            }
        }
    }
}

@Composable
private fun Banner(vm: AppViewModel, greeting: String) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(204.dp).clip(shape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF241078), Color(0xFF2A1182), Color(0xFF15277A))))
            .border(1.dp, Violet.copy(alpha = .6f), shape),
    ) {
        Image(
            painterResource(R.drawable.art_banner),
            null,
            Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
            contentScale = ContentScale.FillHeight,
        )
        Column(Modifier.fillMaxHeight().fillMaxWidth(.6f).padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(
                "$greeting,\n${Store.name.ifBlank { Store.DEFAULT_NAME }}! ✨",
                fontSize = 20.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            NowPlayingTicker(vm, Modifier.fillMaxWidth().height(76.dp))
        }
    }
}

@Composable
fun PlayCircle(size: Dp, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFB44BFF), Color(0xFF3B137F))))
            .border(2.dp, Color(0xFFD9A8FF), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, "Play", Modifier.size(size * .6f))
    }
}

/** Kartu playlist: sampul, nama, jumlah lagu, dan aksi di kanan. */
@Composable
fun CollectionCard(title: String, subtitle: String, art: String?, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(Chamfer)
            .background(Panel.copy(alpha = .85f)).clickable(onClick = onClick).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (art != null) {
            Artwork(art, 52.dp)
        } else {
            Box(
                Modifier.size(52.dp).clip(Chamfer).background(Brush.linearGradient(listOf(Pink, Violet))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Favorite, null) }
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Dim, fontSize = 13.sp)
        }
        trailing()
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 8.dp)) {
        item {
            TextField(
                value = vm.query,
                onValueChange = { if (it.isEmpty()) vm.clearSearch() else vm.query = it },
                placeholder = { Text("Search songs or artists", color = Dim) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (vm.query.isNotEmpty()) IconButton(vm::clearSearch) { Icon(Icons.Filled.Close, "Clear") }
                },
                singleLine = true,
                shape = Chamfer,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Panel,
                    unfocusedContainerColor = Panel,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { run(vm.query) }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        if (idle) {
            if (Store.searches.isNotEmpty()) {
                item { SectionTitle("Recent Searches", "Clear") { Store.clearSearches() } }
                items(Store.searches.toList()) { q -> MenuRow(Icons.Filled.History, q) { run(q) } }
            }
            item {
                SectionTitle("Explore", "See All") { vm.open(Page.Genres) }
                Honeycomb(vm, GENRES.take(7))
            }
        } else {
            item { StateNotice(vm.search) { run(vm.query) } }
            if (vm.publicResults.isNotEmpty()) {
                item { SectionTitle("Playlists") }
                items(vm.publicResults, key = { it.id }) { p ->
                    val owner = vm.infoFor(p.ownerId)
                    MenuRow(Icons.AutoMirrored.Filled.QueueMusic, p.name, "By ${nameLabel(p.ownerName, owner?.role)} • ${p.trackCount} songs") {
                        vm.open(Page.Shared(p.id, public = true))
                    }
                }
                item { SectionTitle("Songs") }
            }
            trackList(vm, vm.search.tracks)
        }
        item { Mascot() }
    }
}

@Composable
private fun Mascot() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.art_mascot), null, Modifier.widthIn(max = 180.dp).fillMaxWidth(), contentScale = ContentScale.FillWidth)
        }
        Text(
            "Find your\nfavorite music! 💜",
            fontSize = 14.sp,
            modifier = Modifier.padding(start = 4.dp).clip(Chamfer).background(Panel).border(1.dp, Violet, Chamfer).padding(14.dp),
        )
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
    var joining by rememberSaveable { mutableStateOf(false) }
    if (joining) NameDialog("Enter share code", "", "Open", { joining = false }) { vm.openShared(it) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            ScreenTitle("Library") {
                IconButton({ vm.sheet = Sheet.Create }) { Icon(Icons.Filled.Add, "Create", Modifier.size(28.dp)) }
                IconButton({ vm.selectTab(Tab.SEARCH) }) { Icon(Icons.Filled.Search, "Search", Modifier.size(28.dp)) }
            }
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Playlists", "Songs", "Artists", "Folders").forEachIndexed { i, name ->
                    FilterChip(selected = section == i, onClick = { section = i }, label = { Text(name) }, shape = CircleShape)
                }
            }
        }
        when (section) {
            1 -> {
                if (Store.recent.isEmpty()) item { Hint("Songs you play will show up here.") }
                trackList(vm, Store.recent.toList())
            }
            0 -> {
                item { MenuRow(Icons.Filled.Favorite, "Liked Songs", "${Store.liked.size} songs", Pink) { vm.open(Page.Liked) } }
                item { MenuRow(Icons.Filled.Folder, "Offline Mode", "Music/UNIVERSE MUSIC") { vm.open(Page.Offline) } }
                item { MenuRow(Icons.Filled.Group, "Open a friend's playlist", "Enter a share code") { joining = true } }
                playlistRows(vm, null)
                if (Store.playlists.isEmpty()) item { Hint("Tap + to create a playlist or folder.") }
            }
            2 -> {
                val artists = (Store.liked + Store.playlists.flatMap { it.tracks } + Store.recent)
                    .map { it.artist }.filter { it.isNotBlank() }.distinct().sorted()
                if (artists.isEmpty()) item { Hint("Artists appear after you play or save songs.") }
                items(artists) { artist -> MenuRow(Icons.Filled.Person, artist) { vm.open(Page.Results(artist, artist)) } }
            }
            else -> {
                if (Store.folders.isEmpty()) item { Hint("Tap + to create a folder.") }
                items(Store.folders.toList(), key = { it.id }) { folder ->
                    val count = Store.playlists.count { it.folderId == folder.id }
                    MenuRow(Icons.Filled.Folder, folder.name, "Folder • $count playlists") { vm.open(Page.FolderPage(folder.id)) }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.playlistRows(vm: AppViewModel, folderId: String?) {
    items(Store.playlists.filter { it.folderId == folderId }, key = { it.id }) { playlist ->
        MenuRow(Icons.Filled.LibraryMusic, playlist.name, "Playlist • ${playlist.tracks.size} songs", art = playlist.tracks.firstOrNull()?.thumbnailUrl) {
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
fun TopBar(vm: AppViewModel, title: String, showBack: Boolean = true, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showBack) IconButton(vm::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } else Spacer(Modifier.width(16.dp))
        Text(title, fontWeight = FontWeight.Bold, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun PlayButtons(vm: AppViewModel, tracks: List<Track>) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button({ vm.play(tracks) }, enabled = tracks.isNotEmpty(), shape = Chamfer) {
            Icon(Icons.Filled.PlayArrow, null)
            Text("Play")
        }
        OutlinedButton({ vm.shufflePlay(tracks) }, enabled = tracks.isNotEmpty(), shape = Chamfer) {
            Icon(Icons.Filled.Shuffle, null)
            Text(" Shuffle")
        }
    }
}

@Composable
fun PageScreen(vm: AppViewModel, page: Page) {
    when (page) {
        Page.Liked -> TrackPage(vm, "Liked Songs", Store.liked.toList(), "Tap the heart on a song to save it.")
        Page.Genres -> LazyColumn(Modifier.fillMaxSize()) {
            item { TopBar(vm, "All Genres") }
            items(GENRES) { (name, query) ->
                MenuRow(Icons.Filled.LibraryMusic, name) { vm.open(Page.Results(name.uppercase(), query)) }
            }
        }
        Page.History -> TrackPage(vm, "Recently Played", Store.recent.toList(), "No history yet.")
        Page.Settings -> SettingsScreen(vm)
        Page.Login -> LoginScreen(vm)
        Page.Download -> DownloadScreen(vm)
        Page.Offline -> OfflineScreen(vm)
        Page.RecapHub -> RecapHubScreen(vm)
        Page.Admin -> AdminScreen(vm)
        // Recap digambar penuh layar di MainActivity.
        is Page.Recap -> Unit
        is Page.Shared -> SharedScreen(vm, page.code, page.public)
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
                        }) { Icon(Icons.Filled.Delete, "Delete folder") }
                    }
                    OutlinedButton(
                        { vm.sheet = Sheet.NewPlaylist(folderId = folder.id) },
                        shape = Chamfer,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) { Text("+ New playlist in this folder") }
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
    val context = LocalContext.current

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TopBar(vm, playlist.name) {
                IconButton({ vm.sharePlaylist(id) { name, code -> sharePlaylistText(context, name, code) } }, enabled = !vm.busy) {
                    Icon(Icons.Filled.Share, "Share playlist")
                }
                IconButton({ renaming = true }) { Icon(Icons.Filled.Edit, "Rename") }
                IconButton({ moving = true }) { Icon(Icons.Filled.Folder, "Move to folder") }
                IconButton({ deleting = true }) { Icon(Icons.Filled.Delete, "Delete playlist") }
            }
            playlist.shareCode?.let { code ->
                Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Share code: $code", color = Teal)
                        Text("Tap share again to send your latest changes.", color = Dim, fontSize = 12.sp)
                    }
                    TextButton({ vm.stopSharing(id) }, enabled = !vm.busy) { Text("Stop") }
                }
            }
            Row(Modifier.padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Public", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (playlist.isPublic) "Anyone signed in can find this in Search." else "Only you (and people with your share code).",
                        color = Dim,
                        fontSize = 12.sp,
                    )
                }
                Switch(playlist.isPublic, { vm.setPublic(id, it) })
            }
            PlayButtons(vm, playlist.tracks)
            if (playlist.tracks.isEmpty()) Hint("This playlist is empty. Open a song's menu (⋮) and choose Add to playlist.")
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
                IconButton({ Store.removeFromPlaylist(id, track.id) }) { Icon(Icons.Filled.Close, "Remove", tint = Dim) }
            }
        }
    }

    if (renaming) NameDialog("Rename playlist", playlist.name, "Save", { renaming = false }) { Store.renamePlaylist(id, it) }
    if (moving) {
        AlertDialog(
            onDismissRequest = { moving = false },
            title = { Text("Move to") },
            text = {
                LazyColumn {
                    items(listOf<Pair<String?, String>>(null to "No folder") + Store.folders.map { it.id to it.name }) { (folderId, name) ->
                        MenuRow(Icons.Filled.Folder, name) {
                            Store.movePlaylist(id, folderId)
                            moving = false
                        }
                    }
                }
            },
            confirmButton = { TextButton({ moving = false }) { Text("Close") } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete playlist?") },
            text = { Text(playlist.name) },
            confirmButton = {
                TextButton({
                    deleting = false
                    vm.deletePlaylist(id)
                }) { Text("Delete", color = Pink) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name") }) },
        confirmButton = {
            TextButton(
                {
                    onDismiss()
                    onSave(name.trim())
                },
                enabled = name.isNotBlank(),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
