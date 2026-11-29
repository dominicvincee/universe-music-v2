package com.universe.music.ui

import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.universe.music.Sources
import com.universe.music.source.Track
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.GetAudio
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Parse
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.VbrMode
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.nio.ByteOrder
import java.util.Locale

private data class SavedMusicDownload(
    val id: Long,
    val title: String,
    val creator: String,
    val fileName: String,
)

private object MusicDownloadStore {
    private const val PREFS = "universe_music_downloads"
    private const val ITEMS = "items"
    private val http by lazy { OkHttpClient.Builder().followRedirects(true).build() }

    fun load(context: Context): List<SavedMusicDownload> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(ITEMS, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val item = array.optJSONObject(i) ?: return@mapNotNull null
                SavedMusicDownload(item.optLong("id"), item.optString("title"), item.optString("creator"), item.optString("fileName"))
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
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(ITEMS, array.toString()).apply()
    }

    suspend fun download(context: Context, track: Track, format: String): String = withContext(Dispatchers.IO) {
        val stream = Sources.music.resolve(track.id)
        val request = Request.Builder().url(stream.url).apply {
            stream.headers.forEach { (name, value) -> header(name, value) }
        }.build()
        val input = File.createTempFile("universe-audio-", ".source", context.cacheDir)
        val converted = File(context.cacheDir, "universe-audio-${System.nanoTime()}.mp3")
        try {
            var mime = ""
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("Audio server returned HTTP ${response.code}")
                mime = response.header("Content-Type").orEmpty().substringBefore(';').lowercase(Locale.ROOT)
                val body = response.body ?: error("Audio stream is empty")
                body.byteStream().use { source ->
                    input.outputStream().buffered().use { target -> source.copyTo(target) }
                }
            }
            val safeBase = safeFileName(track.title.ifBlank { "Universe Music" })
            val outputFile: File
            val outputMime: String
            val extension: String
            when (format) {
                "m4a" -> {
                    if (mime != "audio/mp4" && mime != "audio/x-m4a") {
                        error("M4A stream is not available for this song. Try MP3 instead.")
                    }
                    outputFile = input
                    outputMime = "audio/mp4"
                    extension = "m4a"
                }
                else -> {
                    if (Mp3Encoder.isMp3(input)) {
                        outputFile = input
                    } else {
                        Mp3Encoder.encode(input, converted, 192)
                        outputFile = converted
                    }
                    outputMime = "audio/mpeg"
                    extension = "mp3"
                }
            }
            val fileName = "$safeBase.$extension"
            val uri = saveToMusic(context, outputFile, fileName, outputMime)
            uri.toString()
        } finally {
            input.delete()
            converted.delete()
        }
    }

    private fun saveToMusic(context: Context, file: File, fileName: String, mime: String): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/UNIVERSE MUSIC")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Android could not create the music file")
        try {
            resolver.openOutputStream(uri, "w")?.use { output ->
                file.inputStream().buffered().use { it.copyTo(output) }
            } ?: error("Android could not open the music file")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            return uri
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private fun safeFileName(value: String): String = value
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim().trim('.').take(100).ifBlank { "Universe Music" }
}

@Composable
fun DownloadScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedFormat by rememberSaveable { mutableStateOf("mp3") }
    val downloads = remember { mutableStateListOf<SavedMusicDownload>().apply { addAll(MusicDownloadStore.load(context)) } }

    fun searchMusic() {
        val term = query.trim()
        if (term.isBlank() || searching) return
        searching = true
        error = null
        results = emptyList()
        focus.clearFocus()
        scope.launch {
            try {
                results = Sources.music.search(term)
                if (results.isEmpty()) error = "No results found. Try another title or artist."
            } catch (e: Exception) {
                error = e.message ?: "Search failed. Check your internet connection and try again."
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
                "Search by song title or artist, then save the audio to your Music folder.",
                color = Dim,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            TextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search music to download", color = Dim) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, "Clear")
                        }
                        IconButton(
                            onClick = { searchMusic() },
                            enabled = query.isNotBlank() && !searching,
                        ) {
                            if (searching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(18.dp),
                                    color = Teal,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Filled.Search, "Search music", tint = Teal)
                            }
                        }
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { selectedFormat = "mp3" }, modifier = Modifier.weight(1f)) {
                    Text(if (selectedFormat == "mp3") "✓ MP3" else "MP3")
                }
                OutlinedButton(onClick = { selectedFormat = "m4a" }, modifier = Modifier.weight(1f)) {
                    Text(if (selectedFormat == "m4a") "✓ M4A" else "M4A")
                }
            }
            if (error != null) Text(error!!, color = Pink, modifier = Modifier.padding(horizontal = 16.dp))
            results.forEach { track ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    border = BorderStroke(1.dp, Teal),
                    shape = Chamfer,
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(track.title, color = Color.White)
                        Text(track.artist.ifBlank { "Unknown artist" }, color = Dim)
                        Button(
                            onClick = {
                                if (downloadingId != null) return@Button
                                downloadingId = track.id
                                error = null
                                scope.launch {
                                    try {
                                        MusicDownloadStore.download(context, track, selectedFormat)
                                        val fileName = "${safeDisplayName(track.title)}.$selectedFormat"
                                        val saved = SavedMusicDownload(System.currentTimeMillis(), track.title, track.artist, fileName)
                                        downloads.add(0, saved)
                                        MusicDownloadStore.save(context, downloads)
                                        vm.message = "Saved to Music/UNIVERSE MUSIC"
                                    } catch (e: Exception) {
                                        error = e.message ?: "Could not download this audio"
                                    } finally {
                                        downloadingId = null
                                    }
                                }
                            },
                            enabled = downloadingId == null,
                            colors = ButtonDefaults.buttonColors(containerColor = Violet),
                        ) {
                            Text(if (downloadingId == track.id) "Downloading / converting…" else "Download ${selectedFormat.uppercase()}")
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
                            Text("Downloaded • Music/UNIVERSE MUSIC", color = Teal)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    downloads.remove(item)
                                    MusicDownloadStore.save(context, downloads)
                                }) { Text("Remove from list", color = Dim) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun safeDisplayName(value: String): String = value
    .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
    .trim().trim('.').take(100).ifBlank { "Universe Music" }

/** Converts a downloaded, Android-decodable audio stream to real MP3 using MediaCodec + pure-Java LAME. */
private object Mp3Encoder {
    fun isMp3(file: File): Boolean = runCatching {
        val h = ByteArray(3)
        if (file.inputStream().use { it.read(h) } < 3) return false
        (h[0] == 'I'.code.toByte() && h[1] == 'D'.code.toByte() && h[2] == '3'.code.toByte()) ||
            (h[0].toInt() and 0xFF == 0xFF && h[1].toInt() and 0xE0 == 0xE0 && h[1].toInt() and 0x06 != 0)
    }.getOrDefault(false)

    fun encode(input: File, output: File, kbps: Int = 192) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var lame: LameSession? = null
        try {
            extractor.setDataSource(input.path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
            } ?: throw IOException("No audio track found in source")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!).apply {
                configure(format, null, null, 0)
                start()
            }
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var float = false
            output.outputStream().buffered(1 shl 16).use { out ->
                val info = MediaCodec.BufferInfo()
                var inputDone = false
                while (true) {
                    if (!inputDone) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buffer = codec.getInputBuffer(i) ?: throw IOException("Audio decoder input buffer unavailable")
                            val n = extractor.readSampleData(buffer, 0)
                            if (n < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> codec.outputFormat.let {
                            channels = it.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            rate = it.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            float = it.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                                it.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        }
                        o >= 0 -> {
                            if (info.size > 0) {
                                val session = lame ?: LameSession(channels, rate, kbps).also { lame = it }
                                val pcm = codec.getOutputBuffer(o)!!.apply {
                                    position(info.offset)
                                    limit(info.offset + info.size)
                                }.order(ByteOrder.nativeOrder())
                                out.write(session.encode(pcm, channels, float))
                            }
                            codec.releaseOutputBuffer(o, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                        }
                    }
                }
                out.write(lame?.finish() ?: throw IOException("No audio could be decoded"))
            }
        } catch (e: Throwable) {
            output.delete()
            throw e
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private class LameSession(channels: Int, sampleRate: Int, kbps: Int) {
        private val lame = Lame()
        private val gfp: LameGlobalFlags
        private val outChannels = channels.coerceIn(1, 2)
        private var left = IntArray(0)
        private var right = IntArray(0)
        private var buffer = ByteArray(0)

        init {
            val ga = GainAnalysis(); val bs = BitStream(); val p = Presets(); val qupvt = QuantizePVT()
            val qu = Quantize(); val vbr = VBRTag(); val ver = Version(); val id3 = ID3Tag()
            val rv = Reservoir(); val tak = Takehiro(); val parse = Parse(); val mpg = MPGLib()
            val intf = Interface(); val common = Common(); val gaud = GetAudio()
            lame.setModules(ga, bs, p, qupvt, qu, vbr, ver, id3, mpg)
            bs.setModules(ga, mpg, ver, vbr)
            id3.setModules(bs, ver)
            p.setModules(lame)
            qu.setModules(bs, rv, qupvt, tak)
            qupvt.setModules(tak, rv, lame.enc.psy)
            rv.setModules(bs)
            tak.setModules(qupvt)
            vbr.setModules(lame, bs, ver)
            gaud.setModules(parse, mpg)
            parse.setModules(ver, id3, p)
            mpg.setModules(intf, common)
            intf.setModules(vbr, common)
            gfp = lame.lame_init()
            gfp.num_channels = outChannels
            gfp.in_samplerate = sampleRate
            gfp.mode = if (outChannels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
            gfp.VBR = VbrMode.vbr_off
            gfp.brate = kbps
            gfp.quality = 5
            id3.id3tag_init(gfp)
            gfp.write_id3tag_automatic = false
            gfp.bWriteVbrTag = false
            if (lame.lame_init_params(gfp) < 0) throw IOException("MP3 encoder does not support this audio format")
        }

        fun encode(pcm: java.nio.ByteBuffer, channels: Int, float: Boolean): ByteArray {
            val shorts = if (float) null else pcm.asShortBuffer()
            val floats = if (float) pcm.asFloatBuffer() else null
            fun sample(i: Int): Int =
                if (floats != null) (floats.get(i).coerceIn(-1f, 1f) * Int.MAX_VALUE).toInt()
                else shorts!!.get(i).toInt() shl 16
            val frames = (shorts?.remaining() ?: floats!!.remaining()) / channels
            if (left.size < frames) { left = IntArray(frames); right = IntArray(frames) }
            for (f in 0 until frames) {
                val l = sample(f * channels)
                left[f] = l
                right[f] = if (channels > 1) sample(f * channels + 1) else l
            }
            val need = (frames * 5) / 4 + 7200
            if (buffer.size < need) buffer = ByteArray(need)
            val n = lame.lame_encode_buffer_int(gfp, left, right, frames, buffer, 0, buffer.size)
            if (n < 0) throw IOException("MP3 encoder error $n")
            return buffer.copyOf(n)
        }

        fun finish(): ByteArray {
            val tail = ByteArray(7200)
            val n = lame.lame_encode_flush(gfp, tail, 0, tail.size)
            lame.lame_close(gfp)
            return tail.copyOf(n.coerceAtLeast(0))
        }
    }
}
