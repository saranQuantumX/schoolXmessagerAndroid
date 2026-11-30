package com.schoolx.schoolxmessenger.feature.feed

// [2026-11-21] SchoolX design system for the new Compose screens (SchoolX.pdf): indigo -> violet gradient,
// soft canvas, white rounded cards, pill chips, initials avatars. Same tokens as iOS SXDesign.swift, so both
// apps look identical.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object SX {
    val indigo get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFF4F46E5)
    val violet get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFF7C3AED)
    val canvas = Color(0xFFF4F5FA)
    val ink = Color(0xFF111827)
    val muted = Color(0xFF6B7280)
    val hairline = Color(0xFFE5E7EB)
    val tint get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFFEEF0FF)
    val green = Color(0xFF178C54)
    val greenBg = Color(0xFFDCF7E5)
    val amber = Color(0xFFD97706)
    val amberBg = Color(0xFFFFF2D9)
    val red = Color(0xFFBA1C1C)
    val redBg = Color(0xFFFDE3E3)
    val gradient get() = Brush.horizontalGradient(listOf(indigo, violet))
    /** [2026-11-21] Top bar of every tab: same colours as the Modules dashboard header (bg_rounded_header.xml). */
    // [2026-11-25] Header = the logo's background: the brand (or school) main colour, deepening a little to its
    // second colour at the bottom. Blue shades only when the colours are the drawn defaults.
    val headerBrush get() = com.schoolx.schoolxmessenger.core.theme.BrandTheme.let { bt ->
        if (bt.isDefault) Brush.verticalGradient(listOf(Color(0xFF2A6BFF), Color(0xFF1E52E6), Color(0xFF153EBC)))
        else Brush.verticalGradient(listOf(Color(bt.primary), Color(bt.primary), Color(bt.secondary)))
    }
    val headerShape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)

    fun title(size: Int = 22) = TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold, color = ink)
    val headline = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = ink)
    val body = TextStyle(fontSize = 15.sp, color = ink)
    val caption = TextStyle(fontSize = 12.5.sp, color = muted)
    val captionBold = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = ink)
}

/** Height of the status bar: the host activities draw edge-to-edge, so the top bar pads itself by this. */
val LocalTopInset = androidx.compose.runtime.compositionLocalOf { 0.dp }

/**
 * Common top bar for tab screens (Messages, From school): brand gradient that runs up behind the status bar
 * (past the safe area), white title, optional trailing content. Same look as the Today and Modules headers.
 */
@Composable
fun SXTopBar(title: String, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(SX.headerBrush, SX.headerShape)
            .padding(start = 20.dp, end = 20.dp, top = LocalTopInset.current + 10.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SX.title(24).copy(color = Color.White))
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = SX.caption.copy(color = Color.White.copy(alpha = 0.85f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

/** Wrap every new screen in this so Material components pick up the SchoolX colours. */
@Composable
fun SXTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = SX.indigo, secondary = SX.violet, background = SX.canvas, surface = Color.White, onSurface = SX.ink),
        content = content
    )
}

enum class SXPostKind(val raw: String, val label: String, val icon: ImageVector, val fg: Color, val bg: Color) {
    MESSAGE("message", "Message", Icons.Filled.ChatBubbleOutline, SX.indigo, SX.tint),
    VOICE("voice", "Voice", Icons.Filled.Mic, SX.violet, com.schoolx.schoolxmessenger.core.theme.BrandTheme.c(0xFFF1E8FF)),
    NOTICE("notice", "Notice", Icons.Filled.Campaign, SX.amber, SX.amberBg),
    HOMEWORK("homework", "Homework", Icons.Filled.MenuBook, SX.green, SX.greenBg),
    FILES("files", "Files", Icons.Filled.AttachFile, SX.red, SX.redBg),
    EVENT("event", "Event", Icons.Filled.CalendarMonth, Color(0xFF0E7490), Color(0xFFDDF4F8));

    companion object {
        fun from(raw: String?) = entries.firstOrNull { it.raw == raw } ?: MESSAGE
    }
}

fun Modifier.sxCard(padding: Dp = 16.dp): Modifier =
    this.clip(RoundedCornerShape(18.dp)).background(Color.White).padding(padding)

@Composable
fun SXPrimaryButton(title: String, modifier: Modifier = Modifier, icon: ImageVector? = null, isLoading: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val active = enabled && !isLoading
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) SX.gradient else Brush.horizontalGradient(listOf(SX.hairline, SX.hairline)))
            .clickable(enabled = active, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        else Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) { Icon(icon, null, tint = if (active) Color.White else SX.muted, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
            Text(title, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (active) Color.White else SX.muted))
        }
    }
}

@Composable
fun SXSecondaryButton(title: String, modifier: Modifier = Modifier, icon: ImageVector? = null, filled: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (filled) SX.tint else Color.White)
            .border(1.dp, if (filled) SX.tint else SX.hairline, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = if (enabled) SX.indigo else SX.muted
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)) }
        Text(title, style = SX.captionBold.copy(color = color, fontSize = 14.sp))
    }
}

@Composable
fun SXChip(title: String, selected: Boolean, count: Int? = null, icon: ImageVector? = null, onClick: () -> Unit) {
    Row(
        Modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(if (selected) SX.gradient else Brush.horizontalGradient(listOf(Color.White, Color.White)))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = if (selected) Color.White else SX.ink
        if (icon != null) { Icon(icon, null, tint = color, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(6.dp)) }
        Text(title, style = SX.captionBold.copy(color = color, fontSize = 13.sp))
        if (count != null) Text(" · $count", style = SX.captionBold.copy(color = color, fontSize = 13.sp))
    }
}

@Composable
fun SXTag(text: String, fg: Color = SX.indigo, bg: Color = SX.tint) {
    Text(
        text,
        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg),
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun SXAvatar(name: String, size: Dp = 40.dp) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(Modifier.size(size).clip(CircleShape).background(SX.gradient), contentAlignment = Alignment.Center) {
        Text(initials, style = TextStyle(fontSize = (size.value * 0.38f).sp, fontWeight = FontWeight.Bold, color = Color.White))
    }
}

@Composable
fun SXProgressBar(value: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(SX.hairline)) {
        Box(Modifier.fillMaxWidth(value.coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(SX.gradient))
    }
}

@Composable
fun SXEmptyState(icon: ImageVector, title: String, message: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(SX.tint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = SX.indigo, modifier = Modifier.size(28.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = SX.headline)
        Spacer(Modifier.height(4.dp))
        Text(message, style = SX.caption, maxLines = 3)
    }
}

@Composable
fun SXHeader(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = SX.ink)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = SX.title(21), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = SX.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
fun SXToast(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = SX.captionBold.copy(color = Color.White, fontSize = 14.sp),
        modifier = modifier.clip(CircleShape).background(SX.ink).padding(horizontal = 18.dp, vertical = 12.dp)
    )
}

/** Server timestamps are ISO-8601 UTC; dates are yyyy-MM-dd. */
object SXDate {
    private fun iso(pattern: String) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

    fun parse(s: String?): Date? {
        if (s.isNullOrEmpty()) return null
        for (p in listOf("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'", "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", "yyyy-MM-dd'T'HH:mm:ssXXX")) {
            try { return iso(p).parse(s) } catch (_: Exception) {}
        }
        return null
    }

    /** "10:24 AM" today, "Yesterday", else "21 Nov". */
    fun short(s: String?): String {
        val d = parse(s) ?: return ""
        val now = Calendar.getInstance()
        val c = Calendar.getInstance().apply { time = d }
        val sameDay = now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return SimpleDateFormat("h:mm a", Locale.getDefault()).format(d)
        now.add(Calendar.DAY_OF_YEAR, -1)
        if (now.get(Calendar.YEAR) == c.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) return "Yesterday"
        return SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(d)
    }

    fun day(ymd: String?): String {
        if (ymd.isNullOrEmpty()) return ""
        return try {
            val d = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(ymd.take(10)) ?: return ymd
            SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(d)
        } catch (_: Exception) { ymd }
    }

    fun ymd(d: Date): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(d)
    fun isoUtc(d: Date): String = iso("yyyy-MM-dd'T'HH:mm:ss'Z'").format(d)
}
