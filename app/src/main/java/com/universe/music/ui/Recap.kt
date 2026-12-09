package com.universe.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ButtonDefaults
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectTapGestures
import com.universe.music.R
import com.universe.music.data.Cloud
import com.universe.music.data.RecapCloud
import com.universe.music.data.Listen
import com.universe.music.data.RankedArtist
import com.universe.music.data.RankedTrack
import com.universe.music.data.RecapKind
import com.universe.music.data.RecapReport
import com.universe.music.data.RecapSample
import com.universe.music.data.RecapStats
import com.universe.music.data.RecapText
import java.time.YearMonth
import java.time.ZoneId
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Lavender = Color(0xFFE9DEFF)
private val TitleBrush = Brush.verticalGradient(listOf(Color.White, Color(0xFFC9B6FF), Color(0xFFA06BFF)))
private val NumberBrush = Brush.horizontalGradient(listOf(Teal, Color(0xFFB9A4FF), Pink))
private val GlassFill = Color(0x59231579)
private val GlassLine = Color(0x808B3DFF)

/* ---------- Halaman pilihan: bulanan / tahunan ---------- */

@Composable
private fun RecapLoginRequired(vm: AppViewModel) {
    Box(Modifier.fillMaxSize().background(Night)) {
        Cosmos(seed = 2026)
        Column(
            Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(Icons.AutoMirrored.Filled.Login, null, tint = Lavender, modifier = Modifier.size(52.dp))
            Text("Login diperlukan", fontSize = 25.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(
                "Masuk ke akun UNIVERSE MUSIC untuk membuka Monthly Recap dan Yearly Wrapped.",
                color = Lavender, fontSize = 14.sp, textAlign = TextAlign.Center,
            )
            Button(
                onClick = { vm.open(Page.Login) },
                shape = RoundedCornerShape(18.dp),
            ) {
                Text("Login sekarang")
            }
            TextButton(onClick = vm::back) { Text("Kembali", color = Lavender) }
        }
    }
}

@Composable
fun RecapHubScreen(vm: AppViewModel) {
    if (Cloud.account == null) {
        RecapLoginRequired(vm)
        return
    }
    var listens by remember { mutableStateOf<List<Listen>?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Cloud.account?.uid) {
        loadError = null
        listens = try {
            RecapCloud.readAll()
        } catch (e: Exception) {
            loadError = e.message ?: "Recap belum bisa dimuat. Periksa koneksi atau login ulang."
            emptyList()
        }
    }
    val zone = remember { ZoneId.systemDefault() }

    LazyColumn(Modifier.fillMaxSize()) {
        item { TopBar(vm, "Recap") }
        val data = listens
        if (data == null) {
            item { Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator() } }
            return@LazyColumn
        }
        val months = RecapStats.months(data, zone)
        val years = RecapStats.years(data, zone)
        item {
            val problem = loadError ?: RecapCloud.lastWriteError
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                if (com.universe.music.data.Store.privateSession) {
                    Text("Private session aktif: lagu yang diputar tidak dicatat ke Recap.", color = Pink, fontSize = 13.sp)
                }
                if (problem != null) Text(problem, color = Pink, fontSize = 13.sp)
                Text("Tercatat di akun ini: ${data.size} potongan dengar", color = Dim, fontSize = 12.sp)
                TextButton({
                    scope.launch {
                        testing = true
                        testResult = RecapCloud.selfTest()
                        testing = false
                    }
                }, enabled = !testing, modifier = Modifier.padding(start = 0.dp)) { Text(if (testing) "Menguji…" else "Tes koneksi Recap") }
                testResult?.let {
                    Text(it, fontSize = 13.sp, color = if (it.startsWith("Koneksi Recap OK")) Teal else Pink)
                }
            }
            HubCard(Icons.Filled.CalendarMonth, "Monthly Recap", "Ringkasan musik kamu untuk bulan yang dipilih.")
            PeriodRow(
                empty = "Belum ada lagu tercatat. Putar lagu dulu, nanti ringkasannya muncul di sini.",
                labels = months.map { "${RecapText.months[it.monthValue - 1]} ${it.year}" },
            ) { vm.open(Page.Recap(RecapKind.Monthly, months[it].year, months[it].monthValue)) }
            Spacer(Modifier.height(12.dp))
            HubCard(Icons.Filled.Star, "Yearly Wrapped", "Perjalanan musik kamu sepanjang tahun.")
            PeriodRow(
                empty = "Wrapped tahunan muncul setelah ada lagu yang tercatat.",
                labels = years.map { "$it" },
            ) { vm.open(Page.Recap(RecapKind.Yearly, years[it], 0)) }
        }
        if (data.isNotEmpty()) {
            item {
                TextButton({ confirmClear = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text("Hapus data Recap", color = Pink)
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Hapus data Recap?") },
            text = { Text("Semua riwayat Recap dan Wrapped pada akun cloud ini akan dihapus. Penghapusan perlu mengambil daftar lengkap dari server, jadi perangkat harus terhubung ke internet. Jika koneksi terputus saat penghapusan berlangsung, sinkronisasi mungkin masih tertunda. Ini tidak bisa dibatalkan.") },
            confirmButton = {
                TextButton({
                    scope.launch {
                        try {
                            val confirmed = RecapCloud.clearCurrentAccount()
                            listens = RecapCloud.readAll()
                            vm.message = if (confirmed) {
                                "Data Recap akun cloud berhasil dihapus."
                            } else {
                                "Penghapusan Recap masih menunggu konfirmasi sinkronisasi Firestore."
                            }
                        } catch (e: Exception) {
                            vm.message = "Penghapusan Recap belum terkonfirmasi. Periksa koneksi internet lalu coba lagi."
                        } finally {
                            confirmClear = false
                        }
                    }
                }) { Text("Hapus", color = Pink) }
            },
            dismissButton = { TextButton({ confirmClear = false }) { Text("Batal") } },
        )
    }
}

@Composable
private fun HubCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    val monthly = title.contains("Monthly", ignoreCase = true)
    val accent = if (monthly) Pink else Violet
    val cardShape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(cardShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFF21104F), Color(0xFF100927), Color(0xFF080817))))
            .border(1.dp, Brush.horizontalGradient(listOf(accent, GlassLine, Color(0x3345E6FF))), cardShape)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(15.dp))
                .background(Brush.linearGradient(listOf(accent, Violet, Color(0xFF4020A0)))),
            Alignment.Center,
        ) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.padding(start = 14.dp).weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Color.White)
            Text(subtitle, color = Lavender, fontSize = 13.sp, lineHeight = 17.sp)
        }
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = accent, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PeriodRow(empty: String, labels: List<String>, onPick: (Int) -> Unit) {
    if (labels.isEmpty()) {
        Text(empty, color = Dim, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        return
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i, label ->
            Text(
                label,
                Modifier.clip(CircleShape).background(Panel).border(1.dp, GlassLine, CircleShape)
                    .clickable { onPick(i) }.padding(horizontal = 16.dp, vertical = 9.dp),
                fontSize = 14.sp,
            )
        }
    }
}

/* ---------- Story ---------- */

@Composable
fun RecapScreen(vm: AppViewModel, page: Page.Recap) {
    if (Cloud.account == null) {
        RecapLoginRequired(vm)
        return
    }
    var report by remember(page) { mutableStateOf<RecapReport?>(null) }
    var loaded by remember(page) { mutableStateOf(false) }
    LaunchedEffect(page, Cloud.account?.uid) {
        loaded = false
        report = null
        val zone = ZoneId.systemDefault()
        val all = if (page.sample) {
            RecapSample.listens(System.currentTimeMillis(), zone)
        } else {
            runCatching { RecapCloud.readAll() }.getOrElse {
                vm.message = it.message ?: "Recap belum bisa dimuat. Periksa koneksi atau login ulang."
                emptyList()
            }
        }
        report = withContext(Dispatchers.Default) { RecapStats.compute(all, page.kind, page.year, page.month, zone) }
        loaded = true
    }
    Box(
        Modifier.fillMaxSize().background(Night).pointerInput(Unit) { detectTapGestures { } },
    ) {
        Cosmos(seed = page.year * 13 + page.month)
        val r = report
        when {
            !loaded -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            r == null -> {
                Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Belum ada data untuk periode ini.", textAlign = TextAlign.Center)
                    TextButton(vm::back) { Text("Kembali") }
                }
            }
            else -> Story(vm, r, page.sample)
        }
    }
}

private enum class Slide { Cover, Total, Song, Songs, Artists, Weekday, Month, Summary, Thanks }

@Composable
private fun Story(vm: AppViewModel, r: RecapReport, sample: Boolean) {
    val yearly = r.kind == RecapKind.Yearly
    val order = remember(r) {
        buildList {
            add(Slide.Cover); add(Slide.Total); add(Slide.Song); add(Slide.Songs); add(Slide.Artists); add(Slide.Weekday)
            if (yearly) add(Slide.Month)
            add(Slide.Summary); add(Slide.Thanks)
        }
    }
    val last = order.lastIndex
    val pager = rememberPagerState(pageCount = { order.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val layer = rememberGraphicsLayer()
    var busy by remember { mutableStateOf(false) }
    fun go(to: Int) {
        scope.launch { pager.animateScrollToPage(to) }
    }

    // Kartu ringkasan direkam saat halaman Ringkasan tampil, lalu dipakai tombol Bagikan/Simpan.
    fun capture(then: (Uri?) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val uri = runCatching {
                val bitmap = layer.toImageBitmap().asAndroidBitmap()
                saveToGallery(context, bitmap, "universe-${if (yearly) "wrapped-${r.year}" else "recap-${r.year}-${r.month}"}-${System.currentTimeMillis()}")
            }.getOrNull()
            busy = false
            then(uri)
        }
    }
    val onShare = {
        capture { uri ->
            shareRecap(context, r, uri)
            if (uri == null) vm.message = "Gambar belum bisa dibuat, dibagikan sebagai teks"
        }
    }
    val onSave = {
        capture { uri ->
            vm.message = if (uri != null) "Disimpan ke galeri (Pictures/UNIVERSE MUSIC)" else "Gagal menyimpan. Perlu Android 10 ke atas."
        }
    }

    val plain = order[pager.currentPage] in setOf(Slide.Songs, Slide.Artists, Slide.Weekday, Slide.Month)
    Box(Modifier.fillMaxSize()) {
        // Setiap bab punya palet dan pola bintang sendiri; crossfade saat pengguna berpindah slide.
        Crossfade(pager.currentPage, label = "recap-bg-by-slide", animationSpec = tween(650)) { page ->
            val slide = order.getOrNull(page)
            val isPlain = slide in setOf(Slide.Songs, Slide.Artists, Slide.Weekday, Slide.Month)
            Cosmos(seed = r.year * 13 + r.month + page * 97, plain = isPlain)
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) { index ->
            AnimatedVisibility(
                visible = pager.currentPage == index,
                modifier = Modifier.fillMaxSize(),
                enter = fadeIn(animationSpec = tween(420)) +
                    slideInHorizontally(animationSpec = tween(420)) { it / 14 } +
                    scaleIn(animationSpec = tween(420), initialScale = 0.98f),
            ) {
                when (order[index]) {
                    Slide.Cover -> CoverSlide(r, sample) { go(1) }
                    Slide.Total -> TotalSlide(r)
                    Slide.Song -> TopSongSlide(vm, r, sample)
                    Slide.Songs -> TopSongsSlide(r)
                    Slide.Artists -> TopArtistsSlide(r)
                    Slide.Weekday -> WeekdaySlide(r)
                    Slide.Month -> MonthSlide(r)
                    Slide.Summary -> SummarySlide(r, sample, layer, busy, order.size, pager.currentPage, onShare) { go(order.indexOf(Slide.Songs)) }
                    Slide.Thanks -> ThanksSlide(r, busy, onShare, onSave)
                }
            }
        }
        StoryChrome(vm, r, pager.currentPage, last, sample)
        if (pager.currentPage in 1 until last && order[pager.currentPage] != Slide.Summary) {
            IconButton(
                { go(pager.currentPage + 1) },
                Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp).size(48.dp)
                    .clip(CircleShape).background(Violet),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Berikutnya", tint = Color.White) }
        }
    }
}

@Composable
private fun BoxScope.StoryChrome(vm: AppViewModel, r: RecapReport, page: Int, last: Int, sample: Boolean) {
    Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp)) {
        if (page == 0) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Logo(Modifier.padding(start = 8.dp))
                Spacer(Modifier.weight(1f))
                IconButton(vm::back) { Icon(Icons.Filled.Close, "Tutup", tint = Color.White) }
            }
        } else {
            // Progress ala music-story: satu segmen untuk setiap bab, bukan satu garis tipis.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(last + 1) { segment ->
                    val segmentColor = when {
                        segment < page -> Teal
                        segment == page -> Lavender
                        else -> Color(0x40FFFFFF)
                    }
                    Box(
                        Modifier.weight(1f).height(if (segment == page) 4.dp else 3.dp)
                            .clip(CircleShape).background(segmentColor)
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(vm::back) { Icon(Icons.Filled.KeyboardArrowDown, "Tutup", tint = Color.White) }
                Text("$page / $last", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 14.sp)
                if (sample) {
                    Text("CONTOH", color = Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                } else {
                    val top = r.tracks.map { it.track }
                    IconButton({ if (vm.playing) vm.toggle() else vm.play(top) }) {
                        Icon(
                            if (vm.playing) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            if (vm.playing) "Jeda" else "Putar lagu top-mu",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Cosmos(seed: Int, modifier: Modifier = Modifier, plain: Boolean = false) {
    val stars = remember(seed) {
        val rnd = Random(seed)
        List(90) { Triple(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat()) }
    }
    Canvas(modifier.fillMaxSize()) {
        if (plain) {
            // Halaman daftar: gelap polos dengan pendar ungu tipis di bawah.
            drawRect(Brush.verticalGradient(listOf(Color(0xFF03020C), Color(0xFF070520), Color(0xFF0E0838))))
            val c = Offset(size.width * 0.5f, size.height * 1.02f)
            drawCircle(Brush.radialGradient(listOf(Color(0x66612CFF), Color.Transparent), c, size.width * 0.9f), size.width * 0.9f, c)
            return@Canvas
        }
        drawRect(
            Brush.verticalGradient(listOf(Color(0xFF04010F), Color(0xFF0E0535), Color(0xFF260B66), Color(0xFF4F18B0))),
        )
        val glow = Offset(size.width * 0.9f, size.height * 0.14f)
        drawCircle(Brush.radialGradient(listOf(Color(0x552D7BFF), Color.Transparent), glow, size.width * 0.8f), size.width * 0.8f, glow)
        stars.forEach { (x, y, s) ->
            drawCircle(
                Color.White.copy(alpha = 0.2f + 0.7f * s),
                (0.5f + 1.5f * s) * density,
                Offset(x * size.width, y * size.height * 0.85f),
            )
        }
        // Planet di cakrawala bawah.
        val radius = size.width * 1.2f
        val center = Offset(size.width * 0.5f, size.height - size.height * 0.07f + radius)
        drawCircle(Brush.radialGradient(listOf(Color(0xFF7B3CFF), Color(0xFF1A0A55)), center, radius), radius, center)
        drawCircle(Brush.horizontalGradient(listOf(Teal, Pink, Violet)), radius, center, alpha = 0.25f, style = Stroke(16.dp.toPx()))
        drawCircle(Brush.horizontalGradient(listOf(Teal, Pink, Violet)), radius, center, style = Stroke(2.5f.dp.toPx()))
    }
}

@Composable
private fun SlideBox(content: @Composable ColumnScope.() -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(45)
        entered = true
    }
    val slideAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 420),
        label = "recap-slide-alpha",
    )
    val slideOffset by animateFloatAsState(
        targetValue = if (entered) 0f else 28f,
        animationSpec = tween(durationMillis = 420),
        label = "recap-slide-offset",
    )
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
            .padding(start = 28.dp, end = 28.dp, top = 84.dp, bottom = 84.dp)
            .graphicsLayer { alpha = slideAlpha; translationY = slideOffset * density },
        content = content,
    )
}

@Composable
private fun Glass(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp)).background(GlassFill)
            .border(1.dp, GlassLine, RoundedCornerShape(18.dp)).padding(14.dp),
    ) { content() }
}

@Composable
private fun Heading(text: String, modifier: Modifier = Modifier, center: Boolean = false) {
    Text(
        text, modifier, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp,
        textAlign = if (center) TextAlign.Center else TextAlign.Start,
    )
}

/* ---------- Identitas visual musik kosmik, tanpa karakter/headphone generik ---------- */

@Composable
private fun UniverseMusicArtwork(modifier: Modifier = Modifier, variant: Int) {
    Canvas(modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * if (variant == 0) 0.48f else 0.52f
        val unit = size.minDimension
        val core = unit * 0.22f
        val orbitPaint = Color(0x887C5CFF)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xCC6E36FF), Color(0x6631D9FF), Color.Transparent),
                Offset(cx, cy), unit * 0.48f,
            ),
            unit * 0.48f, Offset(cx, cy),
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFB9F6FF), Color(0xFF8B5CFF), Color(0xFF34106D)),
                Offset(cx - core * 0.16f, cy - core * 0.18f), core * 1.55f,
            ),
            core, Offset(cx, cy),
        )
        drawCircle(Color(0xFFB8F6FF).copy(alpha = 0.8f), core * 0.19f, Offset(cx - core * 0.23f, cy - core * 0.2f))
        drawOval(
            orbitPaint,
            topLeft = Offset(cx - unit * 0.47f, cy - unit * 0.2f),
            size = androidx.compose.ui.geometry.Size(unit * 0.94f, unit * 0.4f),
            style = Stroke(width = unit * 0.012f),
        )
        drawOval(
            Brush.horizontalGradient(listOf(Teal, Violet, Pink)),
            topLeft = Offset(cx - unit * 0.4f, cy - unit * 0.34f),
            size = androidx.compose.ui.geometry.Size(unit * 0.8f, unit * 0.68f),
            style = Stroke(width = unit * 0.016f),
        )
        drawOval(
            Color.White.copy(alpha = 0.35f),
            topLeft = Offset(cx - unit * 0.31f, cy - unit * 0.43f),
            size = androidx.compose.ui.geometry.Size(unit * 0.62f, unit * 0.86f),
            style = Stroke(width = unit * 0.006f),
        )
        val planets = listOf(
            Triple(0.83f, 0.38f, 0.045f),
            Triple(0.19f, 0.57f, 0.033f),
            Triple(0.67f, 0.79f, 0.026f),
            Triple(0.32f, 0.23f, 0.022f),
        )
        planets.forEachIndexed { i, p ->
            val point = Offset(size.width * p.first, size.height * p.second)
            drawCircle(
                Brush.radialGradient(listOf(if (i % 2 == 0) Teal else Pink, Violet)),
                unit * p.third, point,
            )
            drawCircle(Color.White.copy(alpha = 0.6f), unit * p.third * 0.24f, Offset(point.x - unit * p.third * 0.25f, point.y - unit * p.third * 0.25f))
        }
        // A flowing audio waveform crosses the galaxy core.
        val waveY = cy + unit * 0.02f
        val points = (0..32).map { i ->
            val x = cx - unit * 0.3f + unit * 0.6f * i / 32f
            val envelope = kotlin.math.sin(Math.PI * i / 32.0).toFloat()
            Offset(x, waveY + kotlin.math.sin(i * 0.82f).toFloat() * unit * 0.09f * envelope)
        }
        for (i in 0 until points.lastIndex) {
            drawLine(
                Brush.horizontalGradient(listOf(Teal, Color.White, Pink)),
                points[i], points[i + 1], strokeWidth = unit * 0.018f,
            )
        }
        // Tiny starbursts make the artwork read as a music universe rather than a product photo.
        listOf(Offset(size.width * 0.22f, size.height * 0.3f), Offset(size.width * 0.78f, size.height * 0.68f)).forEach { star ->
            drawLine(Color.White.copy(alpha = 0.8f), Offset(star.x - unit * 0.035f, star.y), Offset(star.x + unit * 0.035f, star.y), strokeWidth = unit * 0.008f)
            drawLine(Color.White.copy(alpha = 0.8f), Offset(star.x, star.y - unit * 0.035f), Offset(star.x, star.y + unit * 0.035f), strokeWidth = unit * 0.008f)
            drawCircle(Color.White, unit * 0.012f, star)
        }
    }
}

@Composable
private fun CoverSlide(r: RecapReport, sample: Boolean, onStart: () -> Unit) {
    val yearly = r.kind == RecapKind.Yearly
    var coverEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(90); coverEntered = true }
    val coverAlpha by animateFloatAsState(if (coverEntered) 1f else 0f, tween(900), label = "cover-alpha")
    val coverScale by animateFloatAsState(if (coverEntered) 1f else 0.9f, tween(1000), label = "cover-scale")
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF08051B), Color(0xFF24105D), Color(0xFF09051A))))
            val c = Offset(size.width * 0.74f, size.height * 0.43f)
            val radius = size.minDimension * 0.43f
            drawCircle(Brush.radialGradient(listOf(Color(0xAA8D42FF), Color(0x443E9BFF), Color.Transparent), c, radius), radius, c)
            drawCircle(Brush.horizontalGradient(listOf(Teal, Violet, Pink)), radius * 0.72f, c, alpha = 0.58f, style = Stroke(1.6.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.24f), radius * 0.88f, c, style = Stroke(1.dp.toPx()))
            for (i in 0..24) {
                val x = ((i * 37) % 101) / 100f * size.width
                val y = ((i * 61 + 17) % 97) / 100f * size.height
                drawCircle(Color.White.copy(alpha = 0.25f + (i % 4) * 0.12f), (1 + i % 3).dp.toPx(), Offset(x, y))
            }
        }
        UniverseMusicArtwork(
            Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 116.dp)
                .size(if (yearly) 280.dp else 250.dp)
                .graphicsLayer { alpha = coverAlpha; scaleX = coverScale; scaleY = coverScale; translationY = (1f - coverAlpha) * 32.dp.toPx() },
            variant = 0,
        )
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(start = 26.dp, end = 22.dp, top = 106.dp)
                .graphicsLayer { alpha = coverAlpha; translationY = (1f - coverAlpha) * 28.dp.toPx() },
        ) {
            Logo()
            Spacer(Modifier.height(28.dp))
            Text("YOUR SOUNDTRACK. YOUR UNIVERSE.", color = Teal, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.8.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                if (yearly) "YEAR IN\nSOUND." else "YOUR\nMUSIC\nUNIVERSE.",
                style = TextStyle(brush = TitleBrush, fontSize = if (yearly) 49.sp else 47.sp, lineHeight = 46.sp, fontWeight = FontWeight.Black),
                modifier = Modifier.widthIn(max = 290.dp),
            )
            Box(
                Modifier.padding(top = 15.dp).clip(RoundedCornerShape(50)).background(Color(0x663A2178))
                    .border(1.dp, Color(0xAA8D6BFF), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(RecapText.periodName(r).uppercase(), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Text(
                if (yearly) "365 hari. Satu soundtrack yang cuma milikmu."
                else "Setiap lagu menyimpan potongan ceritamu.",
                color = Lavender, fontSize = 14.sp, lineHeight = 20.sp,
                modifier = Modifier.padding(top = 13.dp).widthIn(max = 230.dp),
            )
            if (sample) Text("DATA CONTOH", color = Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            IconButton(onStart, Modifier.size(64.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Teal, Lavender, Pink)))) {
                Icon(Icons.Filled.PlayArrow, "Mulai recap", tint = Night, modifier = Modifier.size(38.dp))
            }
            Text("GESER KE KIRI / KANAN", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp, color = Lavender, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Teal, modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = 180f })
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Teal, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun TotalSlide(r: RecapReport) = SlideBox {
    val yearly = r.kind == RecapKind.Yearly
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(250.dp)) {
            val center = Offset(size.width / 2f, size.height * 0.53f)
            val radius = size.minDimension * 0.58f
            drawCircle(Brush.radialGradient(listOf(Color(0x885F2BFF), Color(0x3331CFFF), Color.Transparent), center, radius), radius, center)
            drawCircle(Brush.horizontalGradient(listOf(Teal, Violet, Pink)), radius * 0.76f, center, alpha = 0.5f, style = Stroke(1.4.dp.toPx()))
            drawCircle(Color.White.copy(alpha = 0.15f), radius * 0.9f, center, style = Stroke(1.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text("YOUR LISTENING DNA", color = Teal, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
            Spacer(Modifier.height(10.dp))
            Text(
                if (yearly) "A YEAR IN\nYOUR EARS" else "TIME WELL\nSPENT",
                style = TextStyle(brush = TitleBrush, fontSize = 31.sp, lineHeight = 33.sp, fontWeight = FontWeight.Black),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                RecapText.headline(r),
                style = TextStyle(brush = NumberBrush, fontSize = 45.sp, lineHeight = 47.sp, fontWeight = FontWeight.Black),
                textAlign = TextAlign.Center,
            )
            Text(RecapText.equivalent(r.totalMs), fontSize = 14.sp, color = Lavender, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glass(Modifier.weight(1f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.MusicNote, null, tint = Teal, modifier = Modifier.size(22.dp))
                Text(RecapText.grouped(r.songCount.toLong()), fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("LAGU", fontSize = 10.sp, color = Lavender, fontWeight = FontWeight.Bold)
            }
        }
        Glass(Modifier.weight(1f)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.Headphones, null, tint = Pink, modifier = Modifier.size(22.dp))
                Text(RecapText.grouped(r.activeDays.toLong()), fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("HARI AKTIF", fontSize = 10.sp, color = Lavender, fontWeight = FontWeight.Bold)
            }
        }
    }
    Spacer(Modifier.weight(1f))
    UniverseMusicArtwork(
        Modifier.align(Alignment.CenterHorizontally).fillMaxWidth(0.68f).heightIn(max = 175.dp),
        variant = 1,
    )
    val delta = RecapText.delta(r)
    if (delta != null) {
        val up = r.totalMs >= r.previousMs
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (up) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown, null,
                    tint = if (up) Color(0xFF2EE6B8) else Pink, modifier = Modifier.size(30.dp))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(delta.first, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(delta.second, color = Dim, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun TopSongSlide(vm: AppViewModel, r: RecapReport, sample: Boolean) = SlideBox {
    val top = r.tracks.first()
    Heading("Lagu Nomor 1-mu", Modifier.fillMaxWidth())
    Spacer(Modifier.height(20.dp))
    Box(Modifier.fillMaxWidth().height(270.dp), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                Brush.radialGradient(listOf(Color(0x886F35FF), Color(0x3345E6FF), Color.Transparent), center, size.minDimension * 0.52f),
                size.minDimension * 0.52f,
                center,
            )
        }
        Artwork(top.track.thumbnailUrl, 238.dp, Modifier.border(2.dp, Brush.horizontalGradient(listOf(Teal, Violet, Pink)), Chamfer))
    }
    Spacer(Modifier.height(20.dp))
    Text(top.track.title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(top.track.artist, fontSize = 17.sp, color = Lavender, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
        (if (top.plays > 0) "Diputar ${top.plays} kali • " else "") + RecapText.duration(top.ms),
        fontSize = 14.sp, color = Dim, modifier = Modifier.padding(top = 8.dp),
    )
    Spacer(Modifier.weight(1f))
    if (!sample) {
        Button({ vm.play(listOf(top.track)) }, shape = Chamfer) {
            Icon(Icons.Filled.PlayArrow, null)
            Text("Putar lagu ini")
        }
    }
}

@Composable
private fun TopSongsSlide(r: RecapReport) = SlideBox {
    Heading("Top 5 Lagu")
    Spacer(Modifier.height(20.dp))
    r.tracks.forEachIndexed { i, t -> RankRow(i + 1, t.track.thumbnailUrl, t.track.title, t.track.artist, subtitleRight(t), false) }
}

@Composable
private fun TopArtistsSlide(r: RecapReport) = SlideBox {
    Heading("Top 5 Artis")
    Spacer(Modifier.height(20.dp))
    r.artists.forEachIndexed { i, a -> RankRow(i + 1, a.thumb, a.name, RecapText.duration(a.ms), null, true) }
}

private fun subtitleRight(t: RankedTrack): String = if (t.plays > 0) "${t.plays}×" else RecapText.duration(t.ms)

@Composable
private fun RankRow(rank: Int, art: String?, title: String, subtitle: String, right: String?, round: Boolean) {
    var rowEntered by remember(title, rank) { mutableStateOf(false) }
    LaunchedEffect(title, rank) {
        delay(rank * 75L)
        rowEntered = true
    }
    val rowAlpha by animateFloatAsState(
        targetValue = if (rowEntered) 1f else 0f,
        animationSpec = tween(durationMillis = 350),
        label = "recap-rank-alpha-$rank",
    )
    val rowOffset by animateFloatAsState(
        targetValue = if (rowEntered) 0f else 18f,
        animationSpec = tween(durationMillis = 350),
        label = "recap-rank-offset-$rank",
    )
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp)
            .graphicsLayer { alpha = rowAlpha; translationX = rowOffset * density },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$rank", Modifier.width(28.dp), fontSize = 18.sp, fontWeight = FontWeight.Medium)
        if (round) {
            androidx.compose.foundation.layout.Box(Modifier.size(52.dp).clip(CircleShape).border(2.dp, Glow, CircleShape)) {
                Artwork(art, 52.dp, Modifier.clip(CircleShape))
            }
        } else {
            Artwork(art, 52.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (right != null) Text(right, color = Lavender, fontSize = 14.sp)
    }
}

@Composable
private fun WeekdaySlide(r: RecapReport) = SlideBox {
    val peak = r.weekdayMs.indices.maxBy { r.weekdayMs[it] }
    Heading("Hari Paling Aktif")
    Spacer(Modifier.height(16.dp))
    Text(RecapText.days[peak], style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
    Text("Dengan ${RecapText.duration(r.weekdayMs[peak])}\nmendengarkan", fontSize = 16.sp, color = Lavender)
    Spacer(Modifier.weight(1f))
    BarChart(r.weekdayMs, RecapText.daysShort, peak, showValues = true)
    Spacer(Modifier.weight(1f))
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Star, null, tint = Color(0xFFFFC94D), modifier = Modifier.size(32.dp))
            Text(
                if (peak >= 5) "Kamu paling sering mendengarkan musik di akhir pekan!"
                else "${RecapText.days[peak]} jadi hari favoritmu untuk mendengarkan musik!",
                fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun MonthSlide(r: RecapReport) = SlideBox {
    val peak = r.monthMs.indices.maxBy { r.monthMs[it] }
    Heading("Bulan Paling Aktif")
    Spacer(Modifier.height(16.dp))
    Text(RecapText.months[peak], style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
    Text("Dengan ${RecapText.duration(r.monthMs[peak])}\nmendengarkan", fontSize = 16.sp, color = Lavender)
    Spacer(Modifier.weight(1f))
    BarChart(r.monthMs, RecapText.monthsShort.map { it.take(1) }, peak, showValues = false)
    Spacer(Modifier.weight(1f))
    Glass(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Star, null, tint = Color(0xFFFFC94D), modifier = Modifier.size(32.dp))
            Text(
                "Kamu mendengarkan musik di ${r.activeDays} hari sepanjang ${r.year}!",
                fontSize = 14.sp, modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

@Composable
private fun BarChart(values: List<Long>, labels: List<String>, highlight: Int, showValues: Boolean) {
    val max = values.max().coerceAtLeast(1)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (values.size > 8) 5.dp else 10.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (showValues) Text(if (v > 0) RecapText.short(v) else "", fontSize = 11.sp, color = Dim)
                Spacer(Modifier.height(4.dp))
                val targetHeight = (v * 130f / max).coerceAtLeast(if (v > 0) 6f else 2f).dp
                val animatedHeight by animateDpAsState(
                    targetValue = targetHeight,
                    animationSpec = tween(durationMillis = 650, delayMillis = i * 55),
                    label = "recap-bar-$i",
                )
                Box(
                    Modifier.fillMaxWidth().height(animatedHeight)
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(
                            if (i == highlight) Brush.verticalGradient(listOf(Teal, Violet))
                            else Brush.verticalGradient(listOf(Color(0xFF9B5CFF), Color(0xFF4A1FA8))),
                        ),
                )
                Spacer(Modifier.height(6.dp))
                Text(labels[i], fontSize = 12.sp, color = if (i == highlight) Color.White else Dim)
            }
        }
    }
}

/* ---------- Ringkasan + penutup ---------- */

@Composable
private fun SummarySlide(
    r: RecapReport, sample: Boolean, layer: GraphicsLayer, busy: Boolean,
    count: Int, current: Int, onShare: () -> Unit, onSeeAll: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)
    var summaryEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(90)
        summaryEntered = true
    }
    val summaryAlpha by animateFloatAsState(
        targetValue = if (summaryEntered) 1f else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "recap-summary-alpha",
    )
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 64.dp, bottom = 8.dp)
            .verticalScroll(rememberScrollState())
            .graphicsLayer { alpha = summaryAlpha; translationY = (1f - summaryAlpha) * 20.dp.toPx() },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.padding(horizontal = 16.dp).widthIn(max = 380.dp).fillMaxWidth()
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .clip(shape).border(NeonBorder, shape),
        ) {
            Cosmos(seed = r.year * 7 + r.month, modifier = Modifier.matchParentSize())
            SummaryContent(r, sample, onSeeAll)
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(count) {
                Box(Modifier.size(if (it == current) 8.dp else 6.dp).clip(CircleShape).background(if (it == current) Color.White else Color(0x66FFFFFF)))
            }
        }
        Button(
            onShare,
            enabled = !busy,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = Night),
            modifier = Modifier.padding(top = 12.dp).fillMaxWidth(0.7f).height(48.dp),
        ) {
            Icon(Icons.Filled.Share, null)
            Text("  Bagikan Recap", fontWeight = FontWeight.Bold)
        }
        Text("Geser ke kiri / kanan untuk melihat detail lainnya", fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Teal, modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 180f })
            Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = Teal, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SummaryContent(r: RecapReport, sample: Boolean, onSeeAll: () -> Unit) {
    val yearly = r.kind == RecapKind.Yearly
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(172.dp)) {
            Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.64f)) {
                Logo(Modifier.padding(bottom = 8.dp))
                Text("Your", fontSize = 27.sp, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, color = Lavender)
                Text(
                    if (yearly) "Yearly\nWrapped" else "Monthly\nRecap",
                    style = TextStyle(brush = TitleBrush, fontSize = 35.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic),
                )
                Text(RecapText.periodName(r), fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Teal, modifier = Modifier.padding(top = 3.dp))
                if (sample) Text("DATA CONTOH", fontSize = 10.sp, color = Teal, fontWeight = FontWeight.Bold)
            }
            UniverseMusicArtwork(
                Modifier.align(Alignment.CenterEnd).size(174.dp),
                variant = 1,
            )
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                .background(Brush.verticalGradient(listOf(Color(0xD91B0D5A), Color(0xF507041D))))
                .border(1.5.dp, Brush.horizontalGradient(listOf(Teal, Violet, Pink)), RoundedCornerShape(22.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Kau telah memutar lagu lebih dari", fontSize = 13.sp, color = Lavender, textAlign = TextAlign.Center)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Filled.Timer, null, tint = Teal, modifier = Modifier.size(30.dp))
                    Text(
                        RecapText.grouped(RecapText.bigCount(r)),
                        style = TextStyle(brush = NumberBrush, fontSize = 37.sp, fontWeight = FontWeight.ExtraBold, fontStyle = FontStyle.Italic),
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                Text(if (yearly) "menit dalam setahun!" else "detik dalam sebulan!", fontSize = 14.sp, color = Color.White)
            }
        }
        Glass(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, null, tint = Color(0xFFFFC94D), modifier = Modifier.size(28.dp))
                Text(
                    RecapText.scale(r),
                    fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(start = 9.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glass(Modifier.weight(1f).fillMaxHeight()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Headphones, null, tint = Violet, modifier = Modifier.size(25.dp))
                        Text("Total Waktu\nMendengarkan", fontSize = 11.sp, lineHeight = 13.sp, modifier = Modifier.padding(start = 5.dp))
                    }
                    Text(RecapText.duration(r.totalMs, lines = true), fontSize = 21.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 7.dp))
                    Spacer(Modifier.weight(1f))
                    val max = r.weekdayMs.max().coerceAtLeast(1)
                    Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                        r.weekdayMs.forEach {
                            Box(
                                Modifier.weight(1f).height((5 + 27f * it / max).dp).clip(RoundedCornerShape(3.dp))
                                    .background(Brush.verticalGradient(listOf(Teal, Violet, Pink))),
                            )
                        }
                    }
                }
            }
            Glass(Modifier.weight(1.2f).fillMaxHeight()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.MusicNote, null, tint = Pink, modifier = Modifier.size(24.dp))
                        Text("Top 5 Lagu", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 5.dp))
                    }
                    r.tracks.take(3).forEachIndexed { i, t ->
                        Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}", fontSize = 12.sp, modifier = Modifier.width(14.dp))
                            Artwork(t.track.thumbnailUrl, 27.dp)
                            Column(Modifier.weight(1f).padding(start = 5.dp)) {
                                Text(t.track.title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.track.artist, fontSize = 9.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Text("Lihat Semua  →", fontSize = 10.sp, color = Lavender, modifier = Modifier.padding(top = 6.dp).clickable(onClick = onSeeAll))
                }
            }
        }
    }
}

@Composable
private fun ThanksSlide(r: RecapReport, busy: Boolean, onShare: () -> Unit, onSave: () -> Unit) {
    val yearly = r.kind == RecapKind.Yearly
    var finaleEntered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(120)
        finaleEntered = true
    }
    val finaleAlpha by animateFloatAsState(
        targetValue = if (finaleEntered) 1f else 0f,
        animationSpec = tween(durationMillis = 900),
        label = "recap-finale-alpha",
    )
    val finaleScale by animateFloatAsState(
        targetValue = if (finaleEntered) 1f else 0.96f,
        animationSpec = tween(durationMillis = 900),
        label = "recap-finale-scale",
    )
    Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 90.dp, bottom = 16.dp)
            .graphicsLayer { alpha = finaleAlpha; scaleX = finaleScale; scaleY = finaleScale },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Logo()
        Spacer(Modifier.height(18.dp))
        Text(
            "Terima kasih\nsudah menjadi bagian\ndari perjalanan musik ini.",
            textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (yearly) "See you\nnext year!" else "See you\nnext month!",
            textAlign = TextAlign.Center,
            style = TextStyle(fontFamily = FontFamily.Cursive, fontStyle = FontStyle.Italic, fontSize = 42.sp, lineHeight = 44.sp, color = Lavender),
        )
        Spacer(Modifier.weight(1f))
        Button(
            onShare,
            enabled = !busy,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = Lavender, contentColor = Night),
            modifier = Modifier.fillMaxWidth(0.8f).height(52.dp),
        ) {
            Icon(Icons.Filled.Share, null)
            Text("  Bagikan Recap", fontWeight = FontWeight.Bold)
        }
        TextButton(onSave, enabled = !busy) { Text("Simpan ke Galeri", color = Color.White) }
    }
}

private fun saveToGallery(context: Context, bitmap: Bitmap, name: String): Uri? {
    // Android 9 ke bawah butuh izin tulis penyimpanan, jadi di sana hanya berbagi teks.
    if (Build.VERSION.SDK_INT < 29) return null
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/UNIVERSE MUSIC")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    return try {
        resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        null
    }
}

private fun shareRecap(context: Context, r: RecapReport, image: Uri?) {
    val top = r.tracks.firstOrNull()?.track
    val text = "Recap ${RecapText.periodName(r)} aku di Universe Music: ${RecapText.duration(r.totalMs)} mendengarkan" +
        (if (top != null) ", lagu favorit ${top.title} - ${top.artist}." else ".")
    val intent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_TEXT, text)
        if (image != null) {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, image)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } else {
            type = "text/plain"
        }
    }
    context.startActivity(Intent.createChooser(intent, "Bagikan Recap"))
}
