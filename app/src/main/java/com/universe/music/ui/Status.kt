package com.universe.music.ui

import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universe.music.R
import com.universe.music.data.Badges
import com.universe.music.data.Fraktur
import com.universe.music.data.LeaderEntry
import com.universe.music.data.MonthTier
import com.universe.music.data.Role
import com.universe.music.data.TopCard
import com.universe.music.data.YearTier

private val RoleColors = mapOf(
    Role.Owner to listOf(Color(0xFFFFE9A8), Color(0xFFFFC933), Color(0xFFFF9F1C)),
    Role.Developer to listOf(Color(0xFF9CFFC8), Color(0xFF22E07A)),
    Role.Moderator to listOf(Color(0xFF9AD0FF), Color(0xFF3D8BFF)),
    Role.UiDesigner to listOf(Color(0xFFFFA6EA), Color(0xFFB16CFF)),
    Role.Tester to listOf(Color(0xFFA5F6FF), Color(0xFF22C7D6)),
)

/** Gambar tier; [tier] berupa [MonthTier] atau [YearTier]. */
@Composable
fun TierIcon(tier: Any?, size: Dp) {
    val res = when (tier) {
        MonthTier.Bronze -> R.drawable.ic_tier_bronze
        MonthTier.Silver -> R.drawable.ic_tier_silver
        MonthTier.Diamond -> R.drawable.ic_tier_diamond
        MonthTier.Legends -> R.drawable.ic_tier_legends
        YearTier.EclipseVanguard -> R.drawable.ic_tier_eclipse
        YearTier.NebulaSovereign -> R.drawable.ic_tier_nebula
        YearTier.VoidFrequency -> R.drawable.ic_tier_void
        else -> return
    }
    val label = when (tier) {
        is MonthTier -> tier.label
        is YearTier -> tier.label
        else -> ""
    }
    Image(painterResource(res), label, Modifier.size(size), contentScale = ContentScale.Fit)
}

/** Fraktur hanya dipakai kalau font HP punya glyph-nya; kalau tidak, teks biasa. */
@Composable
private fun rememberFrakturOk(): Boolean = remember { runCatching { Paint().hasGlyph("𝔇") }.getOrDefault(false) }

fun tierLabel(tier: Any?): String = when (tier) {
    is MonthTier -> tier.label
    is YearTier -> tier.label
    else -> ""
}

/** `[ikon tier] nama ~ as peran`. Akun biasa hanya nama (ikon tier tetap tampil kalau ada). */
@Composable
fun NameTag(
    name: String,
    role: Role?,
    tier: Any?,
    fontSize: TextUnit = 16.sp,
    iconSize: Dp = 32.dp,
    modifier: Modifier = Modifier,
) {
    val fancy = role != null && rememberFrakturOk()
    val colors = role?.let { RoleColors[it] }
    val text = when {
        role == null -> name
        fancy -> Fraktur.convert(name) + " ~ " + Fraktur.convert("as") + " " + Fraktur.convert(role.label)
        else -> "$name ~ as ${role.label}"
    }
    val style = if (colors != null) {
        TextStyle(
            brush = Brush.horizontalGradient(colors),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            shadow = Shadow(colors.last().copy(alpha = 0.65f), blurRadius = 14f),
        )
    } else {
        TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold)
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (tier != null) {
            TierIcon(tier, iconSize)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { contentDescription = if (role == null) name else "$name, ${role.label}" },
        )
    }
}

/** Versi teks biasa untuk baris menu (tanpa ikon). */
fun nameLabel(name: String, role: Role?): String = if (role == null) name else "$name ~ as ${role.label}"

@Composable
fun BadgeChip(id: String) {
    val badge = Badges.byId(id) ?: return
    Text(
        badge.name,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = Teal,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Violet, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun BadgeRow(ids: List<String>, modifier: Modifier = Modifier) {
    if (ids.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) { ids.take(3).forEach { BadgeChip(it) } }
}

/** Kartu persegi di Home: pemenang Top Listener periode yang baru selesai. */
@Composable
fun TopListenerCard(card: TopCard, vm: AppViewModel) {
    val winner = card.entries.first()
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().aspectRatio(1f)
            .clip(RoundedCornerShape(22.dp))
            .border(1.5.dp, Brush.horizontalGradient(listOf(Teal, Violet, Pink)), RoundedCornerShape(22.dp))
            .background(Panel),
    ) {
        coil3.compose.AsyncImage(
            winner.cover,
            null,
            Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            alpha = 0.55f,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x33000000), Color(0xF007041D)))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Text("TOP LISTENER", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 3.sp)
            Text(
                if (card.yearly) "IN THIS YEAR" else "IN THIS MONTH",
                style = TextStyle(brush = Brush.horizontalGradient(listOf(Teal, Violet, Pink)), fontSize = 28.sp, fontWeight = FontWeight.Black),
            )
            Text(card.label, color = Dim, fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
            card.entries.forEachIndexed { i, e -> LeaderRow(i + 1, e, card.yearly, vm) }
        }
    }
}

@Composable
private fun LeaderRow(rank: Int, e: LeaderEntry, yearly: Boolean, vm: AppViewModel) {
    val info = vm.infoFor(e.uid)
    val tier: Any? = if (yearly) com.universe.music.data.Tiers.year(e.ms) else com.universe.music.data.Tiers.month(e.ms).takeIf { it != MonthTier.Bronze }
    val value = if (yearly) "${e.ms / 60_000L} menit" else "${e.ms / 1000L} detik"
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$rank", fontWeight = FontWeight.Black, fontSize = if (rank == 1) 18.sp else 14.sp, color = if (rank == 1) Color(0xFFFFC933) else Color.White, modifier = Modifier.width(22.dp))
        NameTag(e.name, info?.role, tier, fontSize = if (rank == 1) 16.sp else 13.sp, iconSize = if (rank == 1) 26.dp else 20.dp, modifier = Modifier.weight(1f))
        Text(value, color = Dim, fontSize = 11.sp)
    }
}
