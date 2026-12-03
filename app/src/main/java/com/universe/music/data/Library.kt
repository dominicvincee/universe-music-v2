package com.universe.music.data

import com.universe.music.source.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/** Menyamakan playlist dan folder di HP dengan akun. Dipanggil dari main thread. */
object Library {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()
    private var pending: Job? = null

    /** Baru boleh mengunggah setelah digabung dengan akun, supaya salinan di akun tidak tertimpa. */
    @Volatile private var ready = false

    fun reset() { ready = false; pending?.cancel() }

    /** Dipanggil Store setiap ada perubahan; unggah ditunda sebentar supaya tidak berulang. */
    fun changed() {
        if (Cloud.account == null || !ready) return
        pending?.cancel()
        pending = scope.launch {
            delay(2_000)
            runCatching { push() }
        }
    }

    /** Setelah login atau saat aplikasi dibuka: gabungkan, lalu unggah hasilnya. */
    suspend fun sync() {
        if (Cloud.account == null) return
        lock.withLock {
            val remote = Cloud.getLibrary()
            if (remote != null) merge(remote)
            upload()
            ready = true
            syncPublic()
        }
    }

    /** Unggah sekarang juga (dipakai sebelum logout). */
    suspend fun push() {
        if (Cloud.account == null) return
        if (!ready) return sync()
        pending?.cancel()
        lock.withLock {
            upload()
            syncPublic()
        }
    }

    private suspend fun upload() {
        Cloud.putLibrary(
            CloudLibrary(
                playlists = encode(Store.playlists.toList()).toString(),
                folders = JSONArray(Store.folders.map { JSONObject().put("id", it.id).put("name", it.name) }).toString(),
                deleted = JSONObject(Store.deleted.toMap()).toString(),
            ),
        )
    }

    private suspend fun syncPublic() {
        val owner = Store.name.ifBlank { Cloud.account?.name.orEmpty() }
        for (id in Store.publicRemove.toList()) {
            Cloud.unpublishPublic(id)
            Store.markPublicRemove(id, false)
        }
        for (p in Store.playlists.toList()) {
            if (p.isPublic && p.updatedAt > (Store.publicSynced[p.id] ?: 0L)) {
                Cloud.publishPublic(p, owner)
                Store.markPublicSynced(p.id, p.updatedAt)
            }
        }
    }

    private fun merge(remote: CloudLibrary) {
        val tombstones = HashMap<String, Long>(Store.deleted)
        runCatching { JSONObject(remote.deleted) }.getOrNull()?.let { o ->
            o.keys().forEach { k -> tombstones[k] = maxOf(tombstones[k] ?: 0L, o.optLong(k)) }
        }
        val local = Store.playlists.associateBy { it.id }
        val incoming = decode(remote.playlists).associateBy { it.id }
        val merged = LinkedHashMap<String, Playlist>()
        for (id in (local.keys + incoming.keys)) {
            val a = local[id]
            val b = incoming[id]
            val winner = when {
                a == null -> b!!
                b == null -> a
                b.updatedAt > a.updatedAt -> b
                else -> a
            }
            val stone = tombstones[id]
            if (stone != null && stone >= winner.updatedAt) continue
            // Lagu lokal tidak pernah ikut ke akun; pertahankan yang ada di HP ini.
            val localOnly = a?.tracks?.filter { LocalMusic.isLocal(it.id) }.orEmpty()
            merged[id] = if (winner === a) winner else winner.copy(tracks = winner.tracks + localOnly)
        }
        val folderMap = LinkedHashMap<String, Folder>()
        Store.folders.forEach { folderMap[it.id] = it }
        runCatching { JSONArray(remote.folders) }.getOrNull()?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                folderMap.putIfAbsent(o.getString("id"), Folder(o.getString("id"), o.getString("name")))
            }
        }
        tombstones.keys.forEach { folderMap.remove(it) }
        val folders = folderMap.values.toList()
        val ids = folders.map { it.id }.toSet()
        val playlists = merged.values
            .map { if (it.folderId != null && it.folderId !in ids) it.copy(folderId = null) else it }
            .sortedByDescending { it.updatedAt }
        Store.replaceLibrary(playlists, folders, tombstones)
    }

    private fun encode(list: List<Playlist>) = JSONArray(
        list.map { p ->
            JSONObject()
                .put("id", p.id).put("name", p.name).put("folderId", p.folderId.orEmpty())
                .put("updatedAt", p.updatedAt).put("isPublic", p.isPublic)
                .put("shareCode", p.shareCode.orEmpty())
                .put(
                    "tracks",
                    JSONArray(
                        p.tracks.filterNot { LocalMusic.isLocal(it.id) }.map {
                            JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist)
                                .put("thumb", it.thumbnailUrl.orEmpty())
                        },
                    ),
                )
        },
    )

    private fun decode(text: String): List<Playlist> {
        val arr = runCatching { JSONArray(text) }.getOrDefault(JSONArray())
        return List(arr.length()) { arr.getJSONObject(it) }.mapNotNull { o ->
            runCatching {
                val t = o.getJSONArray("tracks")
                Playlist(
                    o.getString("id"),
                    o.getString("name"),
                    o.optString("folderId").ifEmpty { null },
                    List(t.length()) {
                        val x = t.getJSONObject(it)
                        Track(x.getString("id"), x.getString("title"), x.getString("artist"), x.optString("thumb").ifEmpty { null })
                    },
                    o.optString("shareCode").ifEmpty { null },
                    o.optLong("updatedAt"),
                    o.optBoolean("isPublic"),
                )
            }.getOrNull()
        }
    }
}
