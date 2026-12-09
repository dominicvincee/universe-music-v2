package com.universe.music.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.universe.music.source.AudioPrefs
import com.universe.music.source.Quality
import com.universe.music.source.Track
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class Playlist(
    val id: String,
    val name: String,
    val folderId: String?,
    val tracks: List<Track>,
    /** Kode salinan online; null kalau belum pernah dibagikan. */
    val shareCode: String? = null,
    /** Waktu perubahan terakhir (ms); dipakai saat menggabungkan dengan salinan di akun. */
    val updatedAt: Long = 0,
    /** Bisa ditemukan lewat pencarian oleh pengguna lain yang sudah login. */
    val isPublic: Boolean = false,
)

data class Folder(val id: String, val name: String)

/** Data pengguna, disimpan di HP. Hanya diakses dari main thread. */
object Store {
    private lateinit var prefs: SharedPreferences

    val liked = mutableStateListOf<Track>()
    val recent = mutableStateListOf<Track>()
    val searches = mutableStateListOf<String>()
    val playlists = mutableStateListOf<Playlist>()
    val folders = mutableStateListOf<Folder>()

    private var autoplayState by mutableStateOf(true)
    var autoplay: Boolean
        get() = autoplayState
        set(value) {
            autoplayState = value
            prefs.edit().putBoolean("autoplay", value).apply()
        }

    /** Nama bawaan sebelum pengguna memilih namanya sendiri. */
    const val DEFAULT_NAME = "USER"

    private var nameState by mutableStateOf("")
    private var nameAt = 0L
    val nameStamp: Long get() = nameAt

    /** Nama profil; langsung disimpan di HP dan diunggah ke akun, jadi ikut muncul saat login lagi. */
    var name: String
        get() = nameState
        set(value) {
            nameState = value
            nameAt = now()
            prefs.edit().putString("name", value).putLong("nameAt", nameAt).apply()
            if (!quiet) Library.changed()
        }

    /** Nama dari akun hasil penggabungan; tidak memicu unggahan baru. */
    fun replaceName(value: String, at: Long) {
        nameState = value
        nameAt = at
        prefs.edit().putString("name", value).putLong("nameAt", at).apply()
    }

    private var photoState by mutableStateOf<String?>(null)
    var photo: String?
        get() = photoState
        set(value) {
            photoState = value
            prefs.edit().putString("photo", value).apply()
        }

    private var skipSilenceState by mutableStateOf(false)
    var skipSilence: Boolean
        get() = skipSilenceState
        set(value) {
            skipSilenceState = value
            prefs.edit().putBoolean("skipSilence", value).apply()
        }

    private var privateState by mutableStateOf(false)
    var privateSession: Boolean
        get() = privateState
        set(value) {
            privateState = value
            prefs.edit().putBoolean("private", value).apply()
        }

    private var qualityState by mutableStateOf(Quality.HIGH)
    var quality: Quality
        get() = qualityState
        set(value) {
            qualityState = value
            AudioPrefs.quality = value
            prefs.edit().putString("quality", value.name).apply()
        }

    fun clearRecent() {
        recent.clear()
        save("recent", JSONArray())
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences("universe", Context.MODE_PRIVATE)
        nameState = prefs.getString("name", "").orEmpty()
        // Nama dari versi lama belum punya stempel waktu; dianggap lebih tua dari nama mana pun di akun.
        nameAt = prefs.getLong("nameAt", if (nameState.isNotBlank()) 1L else 0L)
        photoState = prefs.getString("photo", null)
        skipSilenceState = prefs.getBoolean("skipSilence", false)
        privateState = prefs.getBoolean("private", false)
        qualityState = Quality.entries.firstOrNull { it.name == prefs.getString("quality", null) } ?: Quality.HIGH
        AudioPrefs.quality = qualityState
        autoplayState = prefs.getBoolean("autoplay", true)
        liked.addAll(readArray("liked").toTracks())
        recent.addAll(readArray("recent").toTracks())
        val s = readArray("searches")
        searches.addAll(List(s.length()) { s.getString(it) })
        folders.addAll(readArray("folders").objects().map { Folder(it.getString("id"), it.getString("name")) })
        playlists.addAll(
            readArray("playlists").objects().map {
                Playlist(
                    it.getString("id"),
                    it.getString("name"),
                    it.optString("folderId").ifEmpty { null },
                    it.getJSONArray("tracks").toTracks(),
                    it.optString("shareCode").ifEmpty { null },
                    it.optLong("updatedAt"),
                    it.optBoolean("isPublic"),
                )
            },
        )
        creatorState = prefs.getString("creatorName", "").orEmpty()
        topOptInState = prefs.getBoolean("topOptIn", false)
        readArray("earned").let { a -> earned.addAll(List(a.length()) { a.getString(it) }) }
        readArray("equipped").let { a -> equipped.addAll(List(a.length()) { a.getString(it) }.take(3)) }
        readObject("likedAt")?.let { o -> o.keys().forEach { k -> likedAt[k] = o.optLong(k) } }
        readObject("likedGone")?.let { o -> o.keys().forEach { k -> likedGone[k] = o.optLong(k) } }
        // Like lama dari versi sebelumnya belum punya waktu; dianggap baru saja, supaya tidak hilang saat digabung.
        liked.filter { it.id !in likedAt }.forEach { likedAt[it.id] = now() }
        readObject("deleted")?.let { o -> o.keys().forEach { k -> deleted[k] = o.optLong(k) } }
        readObject("publicSynced")?.let { o -> o.keys().forEach { k -> publicSynced[k] = o.optLong(k) } }
        val r = readArray("publicRemove")
        publicRemove.addAll(List(r.length()) { r.getString(it) })
    }

    fun isLiked(id: String) = liked.any { it.id == id }

    fun toggleLike(track: Track) {
        if (liked.removeAll { it.id == track.id }) {
            likedGone[track.id] = now()
            likedAt.remove(track.id)
        } else {
            liked.add(0, track)
            likedAt[track.id] = now()
            likedGone.remove(track.id)
        }
        saveLiked()
        if (!quiet) Library.changed()
    }

    /** Kapan tiap lagu di-like / di-unlike, supaya penggabungan dengan akun tahu mana yang terbaru. */
    val likedAt = mutableMapOf<String, Long>()
    val likedGone = mutableMapOf<String, Long>()

    private fun saveLiked() {
        save("liked", liked.toJson())
        prefs.edit()
            .putString("likedAt", JSONObject(likedAt.toMap()).toString())
            .putString("likedGone", JSONObject(likedGone.toMap()).toString())
            .apply()
    }

    fun replaceLiked(tracks: List<Track>, at: Map<String, Long>, gone: Map<String, Long>) {
        quiet = true
        try {
            liked.clear(); liked.addAll(tracks)
            likedAt.clear(); likedAt.putAll(at)
            likedGone.clear(); likedGone.putAll(gone)
            saveLiked()
        } finally {
            quiet = false
        }
    }

    /** Ikut papan Top Listener (nama dan total dengar terlihat oleh pengguna lain). Bawaan: mati. */
    private var topOptInState by mutableStateOf(false)
    var topOptIn: Boolean
        get() = topOptInState
        set(value) {
            topOptInState = value
            prefs.edit().putBoolean("topOptIn", value).apply()
        }

    /** Badge yang pernah terbuka (permanen) dan yang dipasang (maksimal 3). */
    val earned = mutableStateListOf<String>()
    val equipped = mutableStateListOf<String>()

    fun addEarned(ids: Collection<String>) {
        val fresh = ids.filter { it !in earned }
        if (fresh.isEmpty()) return
        earned.addAll(fresh)
        prefs.edit().putString("earned", JSONArray(earned.toList()).toString()).apply()
    }

    fun setEquipped(ids: List<String>) {
        equipped.clear(); equipped.addAll(ids.distinct().take(3))
        prefs.edit().putString("equipped", JSONArray(equipped.toList()).toString()).apply()
    }

    /** Nama pembuat di playlist publik; kosong berarti memakai nama profil. */
    private var creatorState by mutableStateOf("")
    var creatorName: String
        get() = creatorState
        set(value) {
            creatorState = value.trim().take(40)
            prefs.edit().putString("creatorName", creatorState).apply()
            // Semua playlist publik diunggah ulang dengan nama baru.
            publicSynced.clear()
            prefs.edit().remove("publicSynced").apply()
            Library.changed()
        }

    fun addRecent(track: Track) {
        if (privateSession) return
        recent.removeAll { it.id == track.id }
        recent.add(0, track)
        while (recent.size > 50) recent.removeAt(recent.lastIndex)
        save("recent", recent.toJson())
    }

    fun addSearch(query: String) {
        if (privateSession) return
        searches.removeAll { it.equals(query, ignoreCase = true) }
        searches.add(0, query)
        while (searches.size > 10) searches.removeAt(searches.lastIndex)
        save("searches", JSONArray(searches.toList()))
    }

    fun clearSearches() {
        searches.clear()
        save("searches", JSONArray())
    }

    fun createFolder(name: String): Folder {
        val folder = Folder(UUID.randomUUID().toString(), name)
        folders.add(folder)
        saveFolders()
        return folder
    }

    /** Playlist di dalam folder tidak ikut terhapus, hanya dikeluarkan. */
    fun deleteFolder(id: String) {
        folders.removeAll { it.id == id }
        forget(id)
        playlists.indices.forEach { i ->
            if (playlists[i].folderId == id) playlists[i] = playlists[i].copy(folderId = null, updatedAt = now())
        }
        saveFolders()
        savePlaylists()
    }

    fun createPlaylist(name: String, folderId: String? = null, first: Track? = null): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name, folderId, listOfNotNull(first), updatedAt = now())
        playlists.add(0, playlist)
        savePlaylists()
        return playlist
    }

    fun deletePlaylist(id: String) {
        val wasPublic = playlists.firstOrNull { it.id == id }?.isPublic == true
        playlists.removeAll { it.id == id }
        forget(id)
        if (wasPublic) markPublicRemove(id, true)
        savePlaylists()
    }

    fun setShareCode(id: String, code: String?) = edit(id) { it.copy(shareCode = code) }

    /** Menyalin playlist teman ke koleksi sendiri. */
    fun importPlaylist(name: String, tracks: List<Track>): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name, null, tracks, updatedAt = now())
        playlists.add(0, playlist)
        savePlaylists()
        return playlist
    }

    fun renamePlaylist(id: String, name: String) = edit(id) { it.copy(name = name) }

    fun movePlaylist(id: String, folderId: String?) = edit(id) { it.copy(folderId = folderId) }

    /** False kalau lagu sudah ada di playlist. */
    fun addToPlaylist(id: String, track: Track): Boolean {
        if (playlists.firstOrNull { it.id == id }?.tracks?.any { it.id == track.id } == true) return false
        edit(id) { it.copy(tracks = it.tracks + track) }
        return true
    }

    fun removeFromPlaylist(id: String, trackId: String) =
        edit(id) { p -> p.copy(tracks = p.tracks.filterNot { it.id == trackId }) }

    private fun edit(id: String, change: (Playlist) -> Playlist) {
        val i = playlists.indexOfFirst { it.id == id }
        if (i < 0) return
        playlists[i] = change(playlists[i]).copy(updatedAt = now())
        savePlaylists()
    }

    private fun saveFolders() {
        save("folders", JSONArray(folders.map { JSONObject().put("id", it.id).put("name", it.name) }))
        if (!quiet) Library.changed()
    }

    private fun savePlaylists() {
        save(
            "playlists",
            JSONArray(
                playlists.map {
                    JSONObject()
                        .put("id", it.id)
                        .put("name", it.name)
                        .put("folderId", it.folderId.orEmpty())
                        .put("tracks", it.tracks.toJson())
                        .put("shareCode", it.shareCode.orEmpty())
                        .put("updatedAt", it.updatedAt)
                        .put("isPublic", it.isPublic)
                },
            ),
        )
        if (!quiet) Library.changed()
    }

    // ---- Sinkron dengan akun ----

    /** Id playlist/folder yang sudah dihapus, supaya tidak muncul lagi dari perangkat lain. */
    val deleted = mutableMapOf<String, Long>()
    val publicSynced = mutableMapOf<String, Long>()
    val publicRemove = mutableSetOf<String>()
    private var quiet = false

    private fun now() = System.currentTimeMillis()

    private fun forget(id: String) {
        deleted[id] = now()
        prefs.edit().putString("deleted", JSONObject(deleted.toMap()).toString()).apply()
    }

    private fun readObject(key: String): JSONObject? =
        runCatching { JSONObject(prefs.getString(key, null) ?: return null) }.getOrNull()

    fun setPublic(id: String, value: Boolean) {
        edit(id) { it.copy(isPublic = value) }
        markPublicRemove(id, !value)
    }

    fun markPublicRemove(id: String, remove: Boolean) {
        if (remove) publicRemove.add(id) else publicRemove.remove(id)
        prefs.edit().putString("publicRemove", JSONArray(publicRemove.toList()).toString()).apply()
    }

    fun markPublicSynced(id: String, at: Long) {
        publicSynced[id] = at
        prefs.edit().putString("publicSynced", JSONObject(publicSynced.toMap()).toString()).apply()
    }

    /** Hasil penggabungan dengan akun; tidak memicu unggahan baru. */
    fun replaceLibrary(newPlaylists: List<Playlist>, newFolders: List<Folder>, newDeleted: Map<String, Long>) {
        quiet = true
        try {
            deleted.clear(); deleted.putAll(newDeleted)
            prefs.edit().putString("deleted", JSONObject(deleted.toMap()).toString()).apply()
            folders.clear(); folders.addAll(newFolders); saveFolders()
            playlists.clear(); playlists.addAll(newPlaylists); savePlaylists()
        } finally {
            quiet = false
        }
    }

    /** Dipanggil saat logout: HP tidak menyimpan playlist akun sebelumnya. */
    fun clearLibrary() {
        quiet = true
        try {
            playlists.clear(); folders.clear()
            deleted.clear(); publicSynced.clear(); publicRemove.clear()
            liked.clear(); likedAt.clear(); likedGone.clear()
            savePlaylists(); saveFolders(); saveLiked()
            creatorState = ""
            nameState = ""
            nameAt = 0L
            prefs.edit().remove("name").remove("nameAt").apply()
            topOptInState = false
            equipped.clear()
            prefs.edit().remove("creatorName").putBoolean("topOptIn", false).remove("equipped").apply()
            prefs.edit().remove("deleted").remove("publicSynced").remove("publicRemove").apply()
        } finally {
            quiet = false
        }
    }

    private fun save(key: String, value: JSONArray) = prefs.edit().putString(key, value.toString()).apply()

    private fun readArray(key: String): JSONArray =
        runCatching { JSONArray(prefs.getString(key, "[]")) }.getOrDefault(JSONArray())

    private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

    private fun JSONArray.toTracks() = objects().map {
        Track(it.getString("id"), it.getString("title"), it.getString("artist"), it.optString("thumb").ifEmpty { null })
    }

    private fun List<Track>.toJson() = JSONArray(
        map {
            JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist)
                .put("thumb", it.thumbnailUrl.orEmpty())
        },
    )
}
