package com.andy.player.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/** Id of the song that is playing now, and whether audio is running; used by rows to highlight. */
data class NowPlaying(val songId: String?, val playing: Boolean)
val LocalNowPlaying = staticCompositionLocalOf { NowPlaying(null, false) }

private val gradients = listOf(
    Color(0xFFFF4F6D) to Color(0xFF7B2FF7), Color(0xFFFF9A44) to Color(0xFFFC4A62), Color(0xFF00C6A7) to Color(0xFF1E4DA1),
    Color(0xFF56CCF2) to Color(0xFF5B4BC4), Color(0xFFF7B733) to Color(0xFFE5254A), Color(0xFF43E97B) to Color(0xFF0F7B8A),
    Color(0xFFB06AB3) to Color(0xFF4568DC), Color(0xFFFF6FD8) to Color(0xFF3813C2),
)

fun gradientFor(seed: String): Pair<Color, Color> = gradients[(seed.hashCode() and 0x7fffffff) % gradients.size]

private fun initialOf(text: String): String =
    text.trim().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "♪"

/** Rounded artwork with a generated gradient + initial when there is no image. */
@Composable
fun Artwork(url: String?, description: String?, modifier: Modifier = Modifier, seed: String = description.orEmpty(), shape: Shape = RoundedCornerShape(10.dp)) {
    val (a, b) = gradientFor(seed)
    BoxWithConstraints(modifier.clip(shape).background(Brush.linearGradient(listOf(a, b), Offset.Zero, Offset.Infinite)), contentAlignment = Alignment.Center) {
        Text(initialOf(seed), color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Bold, fontSize = (maxWidth.value * 0.42f).coerceIn(14f, 72f).sp)
        if (!url.isNullOrBlank()) AsyncImage(url, description, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Compact page header: sits right under the status bar and is the only place that consumes the top inset. */
@Composable
fun ScreenHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(start = if (onBack == null) 20.dp else 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
        Column(Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp)) {
            Text(title, style = if (onBack == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        actions()
    }
}

@Composable
fun PillChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.height(34.dp).clip(CircleShape).background(if (selected) scheme.primary else scheme.surfaceContainerHigh).clickable(onClick = onClick).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) scheme.onPrimary else scheme.onSurfaceVariant, maxLines = 1)
    }
}

/** Underline-free segmented tabs. */
@Composable
fun PillTabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        titles.forEachIndexed { i, t -> PillChip(t, i == selected, { onSelect(i) }) }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** Animated bars shown on the song that is currently playing. */
@Composable
fun EqualizerBars(playing: Boolean, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val t = rememberInfiniteTransition(label = "eq")
    val heights = listOf(420, 560, 360).mapIndexed { i, d ->
        val v by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(d, easing = FastOutSlowInEasing), RepeatMode.Reverse, StartOffset(i * 120)), label = "bar$i")
        if (playing) v else 0.3f
    }
    Row(modifier.size(18.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        heights.forEach { h -> Box(Modifier.weight(1f).fillMaxHeight(h).clip(RoundedCornerShape(2.dp)).background(color)) }
    }
}

/** Grouped settings card. */
@Composable
fun SettingsGroup(title: String, modifier: Modifier = Modifier, hint: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.padding(vertical = 4.dp), content = content) }
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp))
    }
}

@Composable
fun SettingsRow(title: String, modifier: Modifier = Modifier, subtitle: String? = null, icon: ImageVector? = null, enabled: Boolean = true, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
    val m = if (onClick != null) modifier.clickable(enabled = enabled, onClick = onClick) else modifier
    Row(m.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (trailing != null) { Spacer(Modifier.width(8.dp)); trailing() }
    }
}

@Composable
fun SettingsDivider() = HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)

/** Small tag such as 直播 / quality. */
@Composable
fun Badge(text: String, modifier: Modifier = Modifier, filled: Boolean = true, color: Color = MaterialTheme.colorScheme.primary) {
    Box(modifier.clip(RoundedCornerShape(5.dp)).background(if (filled) color else color.copy(alpha = 0.16f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(text, fontSize = 10.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = if (filled) Color.White else color, maxLines = 1)
    }
}
