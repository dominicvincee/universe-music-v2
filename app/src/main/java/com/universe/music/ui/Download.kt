package com.universe.music.ui

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.database.Cursor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private data class DownloadSearchResult(
    val identifier: String,
    val title: String,
    val creator: String,
    val license: String,
)

private data class SavedMusicDownload(
    val id: Long,
    val title: String,
    val creator: String,
    val fileName: String,
    val status: Int = DownloadManager.STATUS_PENDING,
    val downloaded: Long = 0L,
    val total: Long = -1L,
    val reason: Int = 0,
)

private object ArchiveDownloadSource {
    private const val PREFS = "universe_music_downloads"
    private const val ITEMS = "items"

    fun load(context: Context): List<SavedMusicDownload> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ITEMS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                SavedMusicDownload(
                    id = item.optLong("id"),
                    title = item.optString("title"),
                    creator = item.optString("creator"),
                    fileName = item.optString("fileName"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, items: List<SavedMusicDownload>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("creator", item.creator)
                put("fileName", item.fileName)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(ITEMS, array.toString()).apply()
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 12000
        connection.readTimeout = 18000
        connection.setRequestProperty("User-Agent", "UNIVERSE-MUSIC/1.0 (Android)")
        return try {
            if (connection.responseCode !in 200..299) error("Server returned HTTP ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        } finally {
            connection.disconnect()
        }
    }

    suspend fun search(query: String): List<DownloadSearchResult> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://archive.org/advancedsearch.php?q=" +
            URLEncoder.encode("mediatype:audio AND title:($query) AND (licenseurl:*creativecommons.org* OR licenseurl:*publicdomain*)", "UTF-8") +
            "&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=licenseurl&rows=20&page=1&output=json"
        val json = getJson(url)
        val docs = json.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()
        (0 until docs.length()).mapNotNull { i ->
            val doc = docs.optJSONObject(i) ?: return@mapNotNull null
            val id = doc.optString("identifier").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val license = doc.optString("licenseurl")
            if (!isOpenLicense(license)) return@mapNotNull null
            DownloadSearchResult(
                identifier = id,
                title = doc.optString("title").ifBlank { id },
                creator = doc.optString("creator").ifBlank { "Unknown artist" },
                license = license,
            )
        }
    }

    private fun isOpenLicense(license: String): Boolean {
        val value = license.lowercase()
        return value.contains("creativecommons.org/licenses/") ||
            value.contains("creativecommons.org/publicdomain/zero/") ||
            value.contains("creativecommons.org/publicdomain/mark/")
    }

    suspend fun findMp3(result: DownloadSearchResult): Pair<String, String> = withContext(Dispatchers.IO) {
        val metadata = getJson("https://archive.org/metadata/${result.identifier}")
        val meta = metadata.optJSONObject("metadata") ?: error("Metadata is unavailable")
        val license = meta.optString("licenseurl", result.license)
        if (!isOpenLicense(license)) error("This item does not show an approved open license")
        val files = metadata.optJSONArray("files") ?: error("No downloadable files found")
        var selected: String? = null
        for (i in 0 until files.length()) {
            val file = files.optJSONObject(i) ?: continue
            val name = file.optString("name")
            val format = file.optString("format")
            val privateFile = file.optString("private") == "true"
            if (!privateFile && name.endsWith(".mp3", ignoreCase = true) &&
                (format.contains("mp3", ignoreCase = true) || format.contains("MPEG", ignoreCase = true))) {
                selected = name
                break
            }
        }
        val fileName = selected ?: error("No MP3 file is available for this item")
        val safePath = fileName.split("/").joinToString("/") { Uri.encode(it) }
        "https://archive.org/download/${result.identifier}/$safePath" to fileName.substringAfterLast("/")
    }

    fun enqueue(context: Context, result: DownloadSearchResult, url: String, fileName: String): Long {
        val request = DownloadManager.Request(Uri.parse(url))
            .setTitle(result.title)
            .setDescription("UNIVERSE MUSIC • ${result.creator}")
            .setMimeType("audio/mpeg")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_MUSIC, "UNIVERSE MUSIC/$fileName")
        return (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
    }
}

@Composable
fun DownloadScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<DownloadSearchResult>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    val downloads = remember { mutableStateListOf<SavedMusicDownload>().apply { addAll(ArchiveDownloadSource.load(context)) } }

    fun refreshDownloads() {
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        downloads.indices.forEach { index ->
            val item = downloads[index]
            var cursor: Cursor? = null
            val updated = try {
                cursor = manager.query(DownloadManager.Query().setFilterById(item.id))
                if (cursor != null && cursor.moveToFirst()) {
                    item.copy(
                        status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                        downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                        total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                        reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
                    )
                } else item.copy(status = DownloadManager.STATUS_FAILED)
            } catch (_: Exception) {
                item.copy(status = DownloadManager.STATUS_FAILED)
            } finally {
                cursor?.close()
            }
            if (updated != item) downloads[index] = updated
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            refreshDownloads()
            delay(1200)
        }
    }

    fun searchMusic() {
        val term = query.trim()
        if (term.isBlank() || searching) return
        searching = true
        error = null
        results = emptyList()
        focus.clearFocus()
        scope.launch {
            try {
                results = ArchiveDownloadSource.search(term)
                if (results.isEmpty()) error = "No openly licensed results found. Try another keyword."
            } catch (e: Exception) {
                error = "Search failed. Check your internet connection and try again."
            } finally {
                searching = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar(vm, "Download Music")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Download MP3s with an explicitly listed Creative Commons or public-domain license.",
                color = Dim,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search music to download", color = Dim) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Close, "Clear")
                    }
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
                keyboardActions = KeyboardActions(onSearch = { searchMusic() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            Button(
                onClick = { searchMusic() },
                enabled = query.isNotBlank() && !searching,
                colors = ButtonDefaults.buttonColors(containerColor = Violet, contentColor = Color.White),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            ) {
                if (searching) CircularProgressIndicator(Modifier.height(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Filled.Search, null)
                Spacer(Modifier.height(0.dp).weight(0.01f))
                Text(if (searching) "Searching…" else "Search downloadable music")
            }
            if (error != null) {
                Text(error!!, color = Pink, modifier = Modifier.padding(horizontal = 16.dp))
            }
            results.forEach { result ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    border = BorderStroke(1.dp, Teal),
                    shape = Chamfer,
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(result.title, color = Color.White)
                        Text(result.creator, color = Dim)
                        Text("License: ${result.license}", color = Teal)
                        Button(
                            onClick = {
                                if (downloadingId != null) return@Button
                                downloadingId = result.identifier
                                error = null
                                scope.launch {
                                    try {
                                        val (url, fileName) = ArchiveDownloadSource.findMp3(result)
                                        val id = ArchiveDownloadSource.enqueue(context, result, url, fileName)
                                        downloads.add(0, SavedMusicDownload(id, result.title, result.creator, fileName))
                                        ArchiveDownloadSource.save(context, downloads)
                                        vm.message = "Download added to Android Download Manager"
                                    } catch (e: Exception) {
                                        error = e.message ?: "Could not start this download"
                                    } finally {
                                        downloadingId = null
                                    }
                                }
                            },
                            enabled = downloadingId == null,
                            colors = ButtonDefaults.buttonColors(containerColor = Violet),
                        ) {
                            Text(if (downloadingId == result.identifier) "Preparing download…" else "Download MP3")
                        }
                    }
                }
            }

            if (downloads.isNotEmpty()) {
                Text("YOUR DOWNLOADS", color = Teal, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
                downloads.toList().forEach { item ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = Panel),
                        shape = Chamfer,
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(item.title, color = Color.White)
                            Text(item.fileName, color = Dim)
                            val statusText = when (item.status) {
                                DownloadManager.STATUS_PENDING -> "Waiting…"
                                DownloadManager.STATUS_RUNNING -> if (item.total > 0) "Downloading • ${(item.downloaded * 100 / item.total).toInt()}%" else "Downloading…"
                                DownloadManager.STATUS_PAUSED -> "Paused"
                                DownloadManager.STATUS_SUCCESSFUL -> "Downloaded • Music/UNIVERSE MUSIC"
                                else -> "Failed or unavailable (code ${item.reason})"
                            }
                            Text(statusText, color = if (item.status == DownloadManager.STATUS_SUCCESSFUL) Teal else Dim)
                            if (item.status == DownloadManager.STATUS_RUNNING && item.total > 0) {
                                Text("${item.downloaded / 1024} KB / ${item.total / 1024} KB", color = Dim)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (item.status != DownloadManager.STATUS_SUCCESSFUL) {
                                    OutlinedButton(onClick = {
                                        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                        manager.remove(item.id)
                                        downloads.remove(item)
                                        ArchiveDownloadSource.save(context, downloads)
                                    }) { Text("Cancel", color = Pink) }
                                }
                                OutlinedButton(onClick = {
                                    val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                                    manager.remove(item.id)
                                    downloads.remove(item)
                                    ArchiveDownloadSource.save(context, downloads)
                                }) { Text("Remove", color = Dim) }
                            }
                        }
                    }
                }
            }
        }
    }
}
