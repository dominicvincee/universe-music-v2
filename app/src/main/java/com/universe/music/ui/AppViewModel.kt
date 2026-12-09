package com.universe.music.ui

import com.universe.music.data.RecapKind
import com.universe.music.data.LocalMusic
import com.universe.music.data.Cloud
import com.universe.music.data.CloudException
import com.universe.music.data.Library
import com.universe.music.data.Names
import com.universe.music.data.PublicInfo
import com.universe.music.data.PublicPlaylist
import com.universe.music.data.Standing
import com.universe.music.data.TopCard
import java.time.LocalDate
import kotlinx.coroutines.delay
import com.universe.music.data.SharedPlaylist
import android.app.Application
import android.content.ComponentName
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.universe.music.Sources
import com.universe.music.data.Store
import com.universe.music.player.PlayerService
import com.universe.music.player.isQueued
import com.universe.music.player.queueInsertIndex
import com.universe.music.player.toMediaItem
import com.universe.music.player.toTrack
import com.universe.music.source.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Tab { HOME, LIBRARY, SEARCH, PROFILE }

sealed interface Page {
    data class PlaylistPage(val id: String) : Page
    data object Liked : Page
    data object Genres : Page
    data object Settings : Page
    data object Profile : Page
    data object History : Page
    data object Login : Page
    data object Download : Page
    data object Offline : Page
    data object RecapHub : Page
    data object Admin : Page
    data class Recap(val kind: RecapKind, val year: Int, val month: Int, val sample: Boolean = false) : Page
    data class Shared(val code: String, val public: Boolean = false) : Page
    data class FolderPage(val id: String) : Page
    data class Results(val title: String, val query: String) : Page
}

sealed interface Sheet {
    data object Create : Sheet
    data class NewPlaylist(val folderId: String? = null, val first: Track? = null) : Sheet
    data object NewFolder : Sheet
    data class TrackMenu(val track: Track) : Sheet
    data class AddToPlaylist(val track: Track) : Sheet
    data object Queue : Sheet
    data object Timer : Sheet
    data object Speed : Sheet
}

data class SharedState(val playlist: SharedPlaylist? = null, val loading: Boolean = false, val error: String? = null)

data class Loadable(val tracks: List<Track> = emptyList(), val loading: Boolean = false, val error: String? = null)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    var tab by mutableStateOf(Tab.HOME)
    val pages = mutableStateListOf<Page>()
    var sheet by mutableStateOf<Sheet?>(null)
    var playerOpen by mutableStateOf(false)
    var lyricsOpen by mutableStateOf(false)
    var accountOpen by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)

    var query by mutableStateOf("")
    var search by mutableStateOf(Loadable())
    private var searchJob: Job? = null

    /** Hasil search yang dipakai beranda dan halaman genre. */
    val shelves = mutableStateMapOf<String, Loadable>()

    var current by mutableStateOf<Track?>(null)
        private set
    var queue by mutableStateOf(emptyList<Track>())
        private set
    var index by mutableStateOf(0)
        private set
    var playing by mutableStateOf(false)
        private set
    var buffering by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
        private set
    var speed by mutableStateOf(1f)
        private set

    var player by mutableStateOf<MediaController?>(null)
        private set

    private val future = MediaController.Builder(
        app,
        SessionToken(app, ComponentName(app, PlayerService::class.java)),
    ).buildAsync()

    init {
        future.addListener({
            if (future.isCancelled) return@addListener
            val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = sync(player)

                override fun onPlayerError(error: PlaybackException) {
                    message = "Couldn't play this song"
                }
            })
            player = controller
            sync(controller)
        }, ContextCompat.getMainExecutor(app))
        syncLibrary()
        refreshStanding()
        viewModelScope.launch {
            while (true) {
                delay(15 * 60_000L)
                refreshStanding()
            }
        }
    }

    // ---- Tier, peran, badge, Top Listener ----

    var topCards by mutableStateOf<List<TopCard>>(emptyList())
        private set
    private val infos = mutableStateMapOf<String, PublicInfo>()

    fun infoFor(uid: String): PublicInfo? = infos[uid]

    /** Peran dan badge orang lain untuk ditampilkan di samping namanya. */
    fun loadInfo(uid: String) {
        if (uid.isBlank() || Cloud.account == null || infos.containsKey(uid)) return
        viewModelScope.launch {
            val today = LocalDate.now()
            runCatching { Cloud.publicInfo(uid, Standing.monthPeriod(today), Standing.yearPeriod(today)) }
                .getOrNull()?.let { infos[uid] = it }
        }
    }

    fun refreshStanding() {
        viewModelScope.launch {
            try {
                Standing.refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            topCards = if (Cloud.account == null) emptyList() else Standing.cards()
            topCards.forEach { card -> card.entries.forEach { loadInfo(it.uid) } }
        }
    }

    fun setTopOptIn(value: Boolean) {
        if (value && Cloud.account == null) {
            message = "Sign in to join Top Listener"
            open(Page.Login)
            return
        }
        Store.topOptIn = value
        viewModelScope.launch {
            try {
                if (value) Standing.refresh() else Standing.withdraw()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
            message = if (value) "You're on the Top Listener board" else "Removed from Top Listener"
        }
    }

    // ---- Panel admin ----

    data class AdminTarget(val uid: String, val role: com.universe.music.data.Role?, val granted: List<String>, val offsets: Map<String, Long>)

    var admin by mutableStateOf<AdminTarget?>(null)
        private set

    private fun requireAdmin(): Boolean {
        if (!Standing.isAdmin) message = "Admin only"
        return Standing.isAdmin
    }

    fun adminLoad(uid: String) {
        val target = uid.trim()
        if (!requireAdmin()) return
        if (!target.matches(Regex("[A-Za-z0-9]{10,64}"))) {
            message = "That UID isn't valid"
            return
        }
        online {
            admin = AdminTarget(target, Cloud.getRole(target), Cloud.getGrantedBadges(target), Cloud.getOffsets(target))
        }
    }

    fun adminToggleBadge(id: String) {
        val cur = admin ?: return
        if (!requireAdmin()) return
        online {
            val on = id in cur.granted
            val next = if (on) cur.granted - id else cur.granted + id
            Cloud.putGrantedBadges(cur.uid, next)
            Cloud.logAdmin("badge", cur.uid, (if (on) "-" else "+") + id)
            admin = cur.copy(granted = next)
            message = if (on) "Badge removed" else "Badge granted"
        }
    }

    /** Tambah atau kurangi waktu dengar bulan ini dan tahun ini (dalam jam, boleh negatif). */
    fun adminAdjust(monthHours: Double, yearHours: Double) {
        val cur = admin ?: return
        if (!requireAdmin()) return
        online {
            val today = LocalDate.now()
            val next = cur.offsets.toMutableMap()
            fun add(key: String, hours: Double) {
                if (hours == 0.0) return
                next[key] = (next[key] ?: 0L) + (hours * 3_600_000).toLong()
            }
            add(Standing.monthPeriod(today), monthHours)
            add(Standing.yearPeriod(today), yearHours)
            Cloud.putOffsets(cur.uid, next)
            Cloud.logAdmin("time", cur.uid, "month ${monthHours}h, year ${yearHours}h")
            admin = cur.copy(offsets = next)
            message = "Saved"
        }
    }

    fun adminResetTime() {
        val cur = admin ?: return
        if (!requireAdmin()) return
        online {
            Cloud.putOffsets(cur.uid, emptyMap())
            Cloud.logAdmin("time-reset", cur.uid, "all offsets cleared")
            admin = cur.copy(offsets = emptyMap())
            message = "Adjustments cleared"
        }
    }

    fun toggleBadge(id: String) {
        val now = Store.equipped.toList()
        when {
            id in now -> Store.setEquipped(now - id)
            now.size >= 3 -> message = "You can show up to 3 badges"
            else -> Store.setEquipped(now + id)
        }
        viewModelScope.launch { runCatching { Cloud.putEquippedBadges(Store.equipped.toList()) } }
    }

    private fun sync(p: Player) {
        queue = List(p.mediaItemCount) { p.getMediaItemAt(it).toTrack() }
        index = p.currentMediaItemIndex
        current = p.currentMediaItem?.toTrack()
        playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED && p.playbackState != Player.STATE_IDLE
        buffering = p.playbackState == Player.STATE_BUFFERING
        repeatMode = p.repeatMode
        speed = p.playbackParameters.speed
        if (current == null) playerOpen = false
    }

    override fun onCleared() = MediaController.releaseFuture(future)

    fun play(tracks: List<Track>, start: Int = 0) {
        val p = player ?: return
        if (tracks.isEmpty()) return
        // Antrean pengguna yang belum diputar tetap dibawa saat ganti daftar lagu.
        val pending = (p.currentMediaItemIndex + 1 until p.mediaItemCount)
            .map { p.getMediaItemAt(it) }
            .filter { it.isQueued }
        val items = tracks.map { it.toMediaItem() }.toMutableList()
        items.addAll((start + 1).coerceAtMost(items.size), pending)
        p.setMediaItems(items, start, 0L)
        p.prepare()
        p.play()
    }

    fun shufflePlay(tracks: List<Track>) = play(tracks.shuffled())

    fun toggle() {
        val p = player ?: return
        when {
            playing -> p.pause()
            else -> {
                if (p.playbackState == Player.STATE_IDLE) p.prepare()
                if (p.playbackState == Player.STATE_ENDED) p.seekToDefaultPosition()
                p.play()
            }
        }
    }

    fun playNext(track: Track) {
        val p = player ?: return
        if (p.mediaItemCount == 0) return play(listOf(track))
        insert(p, p.currentMediaItemIndex + 1, track)
        message = "Playing next"
    }

    fun enqueue(track: Track) {
        val p = player ?: return
        if (p.mediaItemCount == 0) return play(listOf(track))
        val queued = List(p.mediaItemCount) { p.getMediaItemAt(it).isQueued }
        insert(p, queueInsertIndex(p.currentMediaItemIndex, queued), track)
        message = "Added to queue"
    }

    private fun insert(p: Player, at: Int, track: Track) {
        val ended = p.playbackState == Player.STATE_ENDED
        p.addMediaItem(at, track.toMediaItem(queued = true))
        // Kalau pemutaran sudah selesai, langsung lanjut ke lagu yang baru ditambahkan.
        if (ended) {
            p.seekToDefaultPosition(at)
            p.play()
        }
    }

    /** Mengacak sisa daftar; lagu antrean pengguna tetap di urutan terdepan. */
    fun shuffleUpcoming() {
        val p = player ?: return
        val queued = List(p.mediaItemCount) { p.getMediaItemAt(it).isQueued }
        val from = queueInsertIndex(p.currentMediaItemIndex, queued)
        if (from >= p.mediaItemCount - 1) return
        val rest = (from until p.mediaItemCount).map { p.getMediaItemAt(it) }.shuffled()
        p.replaceMediaItems(from, p.mediaItemCount, rest)
        message = "Queue shuffled"
    }

    fun cycleRepeat() {
        val p = player ?: return
        p.repeatMode = when (p.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun startRadio(track: Track) {
        message = "Starting radio…"
        viewModelScope.launch {
            try {
                play(listOf(track) + Sources.music.radio(track).take(25))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Couldn't start radio"
            }
        }
    }

    /** Tombol tengah: buka pemutar; kalau belum ada lagu, mulai dari riwayat atau beranda. */
    fun openPlayer() {
        if (current == null) {
            val tracks = Store.recent.toList().ifEmpty { shelves.values.firstOrNull { it.tracks.isNotEmpty() }?.tracks.orEmpty() }
            if (tracks.isEmpty() || player == null) {
                message = "Pick a song to start playing"
                return
            }
            play(tracks)
        }
        playerOpen = true
    }

    var busy by mutableStateOf(false)
        private set
    var shared by mutableStateOf<SharedState>(SharedState())
        private set
    private var sharedJob: Job? = null

    private fun online(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                message = e.message
            } catch (e: Exception) {
                message = "Something went wrong"
            } finally {
                busy = false
            }
        }
    }

    fun signIn(email: String, password: String) = online {
        Cloud.signIn(email.trim(), password)
        leaveLogin()
        message = "Signed in"
        syncLibrary()
        refreshStanding()
    }

    fun signUp(name: String, email: String, password: String) = online {
        Cloud.signUp(name.trim(), email.trim(), password)
        if (Store.name.isBlank() && Names.isAllowed(name)) Store.name = name.trim()
        leaveLogin()
        message = "Account created"
        syncLibrary()
        refreshStanding()
    }

    fun resetPassword(email: String) = online {
        Cloud.resetPassword(email.trim())
        message = "If that email is registered, a reset link is on its way"
    }

    /** Gabungkan playlist di HP dengan akun; gagal tidak mengganggu login. */
    fun syncLibrary() {
        if (Cloud.account == null) return
        viewModelScope.launch {
            try {
                Library.sync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                message = "Playlists not synced: ${e.message}"
            } catch (e: Exception) {
                message = "Playlists not synced"
            }
        }
    }

    /** Unggah dulu supaya tidak ada yang hilang, baru keluar dan kosongkan playlist di HP. */
    fun signOut() = online {
        try {
            Library.push()
        } catch (e: CloudException) {
            message = "Couldn't save your playlists (${e.message}). Connect and try again."
            return@online
        }
        if (Store.topOptIn) Standing.withdraw()
        Cloud.signOut()
        Library.reset()
        topCards = emptyList()
        Store.clearLibrary()
        publicResults = emptyList()
        message = "Signed out"
    }

    /** Kirim laporan playlist publik ke moderator. */
    fun report(publicId: String, reason: String) = online {
        Cloud.report(publicId, reason)
        message = "Thanks, we'll take a look"
    }

    fun setPublic(id: String, value: Boolean) {
        if (value && Cloud.account == null) {
            message = "Sign in to make playlists public"
            open(Page.Login)
            return
        }
        Store.setPublic(id, value)
        message = if (value) "Playlist is public" else "Playlist is private"
    }

    private fun leaveLogin() {
        pages.remove(Page.Login)
    }

    /** Unggah playlist lalu serahkan kodenya ke [onReady] untuk dibagikan. */
    fun sharePlaylist(id: String, onReady: (name: String, code: String) -> Unit) {
        if (Cloud.account == null) {
            message = "Sign in to share playlists"
            open(Page.Login)
            return
        }
        online {
            val playlist = Store.playlists.firstOrNull { it.id == id } ?: return@online
            // Kode lama dipakai lagi supaya teman melihat versi terbaru.
            val code = playlist.shareCode ?: Cloud.newShareCode()
            Cloud.publish(code, playlist)
            Store.setShareCode(id, code)
            onReady(playlist.name, code)
        }
    }

    fun stopSharing(id: String) = online {
        val code = Store.playlists.firstOrNull { it.id == id }?.shareCode ?: return@online
        Cloud.unpublish(code)
        Store.setShareCode(id, null)
        message = "Sharing turned off"
    }

    /** Playlist yang sedang dibagikan dihapus juga dari server dulu. */
    fun deletePlaylist(id: String) {
        val code = Store.playlists.firstOrNull { it.id == id }?.shareCode
        if (code == null) {
            back()
            Store.deletePlaylist(id)
        } else if (Cloud.account == null) {
            message = "Sign in to delete a shared playlist"
        } else {
            online {
                Cloud.unpublish(code)
                pages.remove(Page.PlaylistPage(id))
                Store.deletePlaylist(id)
            }
        }
    }

    fun openShared(input: String) {
        // Menerima kode saja atau seluruh pesan yang dibagikan.
        val text = input.trim().uppercase()
        val code = Regex("\\b[A-Z0-9]{12}\\b").findAll(text).lastOrNull()?.value
        if (code == null) {
            message = "That code isn't valid"
        } else if (Cloud.account == null) {
            message = "Sign in to open a friend's playlist"
            open(Page.Login)
        } else {
            open(Page.Shared(code))
        }
    }

    fun loadShared(code: String, public: Boolean = false) {
        sharedJob?.cancel()
        shared = SharedState(loading = true)
        sharedJob = viewModelScope.launch {
            shared = try {
                SharedState(playlist = if (public) Cloud.fetchPublic(code) else Cloud.fetch(code))
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                SharedState(error = e.message)
            } catch (e: Exception) {
                SharedState(error = "Couldn't open this playlist")
            }
        }
    }

    var local by mutableStateOf(Loadable())
        private set
    private var localJob: Job? = null

    fun loadLocal() {
        localJob?.cancel()
        local = local.copy(loading = true, error = null)
        localJob = viewModelScope.launch {
            local = try {
                val tracks = LocalMusic.load(getApplication())
                Loadable(tracks, error = if (tracks.isEmpty()) "Put .mp3 or .m4a files in Music/UNIVERSE MUSIC, then tap rescan." else null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Loadable(error = "Couldn't read your music folder")
            }
        }
    }

    fun toggleLike(track: Track) {
        Store.toggleLike(track)
        message = if (Store.isLiked(track.id)) "Saved to Liked Songs" else "Removed from Liked Songs"
    }

    fun submitSearch(text: String = query) {
        val q = text.trim()
        if (q.isEmpty()) return
        query = q
        Store.addSearch(q)
        searchJob?.cancel()
        search = Loadable(loading = true)
        searchJob = viewModelScope.launch { search = fetch(q) }
        searchPublic(q)
    }

    /** Playlist publik milik pengguna lain; hanya untuk yang sudah login. */
    var publicResults by mutableStateOf<List<PublicPlaylist>>(emptyList())
        private set
    private var publicJob: Job? = null

    private fun searchPublic(q: String) {
        publicJob?.cancel()
        publicResults = emptyList()
        if (Cloud.account == null) return
        publicJob = viewModelScope.launch {
            publicResults = try {
                Cloud.searchPublic(q)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            publicResults.take(10).forEach { loadInfo(it.ownerId) }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        publicJob?.cancel()
        publicResults = emptyList()
        query = ""
        search = Loadable()
    }

    fun loadShelf(q: String, retry: Boolean = false) {
        val old = shelves[q]
        if (old != null && !(retry && old.error != null)) return
        shelves[q] = Loadable(loading = true)
        viewModelScope.launch { shelves[q] = fetch(q) }
    }

    private suspend fun fetch(q: String): Loadable = try {
        val tracks = Sources.music.search(q)
        Loadable(tracks, error = if (tracks.isEmpty()) "No results" else null)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Loadable(error = "Couldn't load. Check your connection and try again.")
    }

    fun open(page: Page) {
        pages.add(page)
    }

    fun selectTab(next: Tab) {
        tab = next
        pages.clear()
    }

    fun back() {
        when {
            accountOpen -> accountOpen = false
            lyricsOpen -> lyricsOpen = false
            playerOpen -> playerOpen = false
            pages.isNotEmpty() -> pages.removeAt(pages.lastIndex)
            else -> tab = Tab.HOME
        }
    }

    val canGoBack get() = accountOpen || lyricsOpen || playerOpen || pages.isNotEmpty() || tab != Tab.HOME
}
