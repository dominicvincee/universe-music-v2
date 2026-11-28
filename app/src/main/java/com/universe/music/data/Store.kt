package com.universe.music.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.universe.music.source.Track
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class Playlist(val id: String, val name: String, val folderId: String?, val tracks: List<Track>)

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

    fun init(context: Context) {
        prefs = context.getSharedPreferences("universe", Context.MODE_PRIVATE)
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
                )
            },
        )
    }

    fun isLiked(id: String) = liked.any { it.id == id }

    fun toggleLike(track: Track) {
        if (!liked.removeAll { it.id == track.id }) liked.add(0, track)
        save("liked", liked.toJson())
    }

    fun addRecent(track: Track) {
        recent.removeAll { it.id == track.id }
        recent.add(0, track)
        while (recent.size > 50) recent.removeAt(recent.lastIndex)
        save("recent", recent.toJson())
    }

    fun addSearch(query: String) {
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
        playlists.indices.forEach { i ->
            if (playlists[i].folderId == id) playlists[i] = playlists[i].copy(folderId = null)
        }
        saveFolders()
        savePlaylists()
    }

    fun createPlaylist(name: String, folderId: String? = null, first: Track? = null): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name, folderId, listOfNotNull(first))
        playlists.add(0, playlist)
        savePlaylists()
        return playlist
    }

    fun deletePlaylist(id: String) {
        playlists.removeAll { it.id == id }
        savePlaylists()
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
        playlists[i] = change(playlists[i])
        savePlaylists()
    }

    private fun saveFolders() =
        save("folders", JSONArray(folders.map { JSONObject().put("id", it.id).put("name", it.name) }))

    private fun savePlaylists() = save(
        "playlists",
        JSONArray(
            playlists.map {
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("folderId", it.folderId.orEmpty())
                    .put("tracks", it.tracks.toJson())
            },
        ),
    )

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
