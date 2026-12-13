package com.au12.fond.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import com.au12.fond.FondApp
import com.au12.fond.R

val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }

/** The food glyph for a recipe with no photo, from the web app's rules (via the shared core). */
fun foodIcon(title: String, tags: List<String>): Int {
    val hay = (title + " " + tags.joinToString(" ")).lowercase()
    val name = FondApp.instance.store.icons.firstOrNull { it.first.containsMatchIn(hay) }?.second ?: "utensils"
    return when (name) {
        "pizza" -> R.drawable.food_pizza; "cookie" -> R.drawable.food_cookie; "donut" -> R.drawable.food_donut
        "croissant" -> R.drawable.food_croissant; "wheat" -> R.drawable.food_wheat; "ice-cream-cone" -> R.drawable.food_ice_cream_cone
        "cake-slice" -> R.drawable.food_cake_slice; "dessert" -> R.drawable.food_dessert; "martini" -> R.drawable.food_martini
        "beer" -> R.drawable.food_beer; "coffee" -> R.drawable.food_coffee; "citrus" -> R.drawable.food_citrus
        "soup" -> R.drawable.food_soup; "salad" -> R.drawable.food_salad; "sandwich" -> R.drawable.food_sandwich
        "shrimp" -> R.drawable.food_shrimp; "fish" -> R.drawable.food_fish; "drumstick" -> R.drawable.food_drumstick
        "beef" -> R.drawable.food_beef; "ham" -> R.drawable.food_ham; "egg-fried" -> R.drawable.food_egg_fried
        "bean" -> R.drawable.food_bean; "apple" -> R.drawable.food_apple; "carrot" -> R.drawable.food_carrot
        "leafy-green" -> R.drawable.food_leafy_green
        else -> R.drawable.food_utensils
    }
}

private val TINTS = listOf(0xFFE7EEE6, 0xFFFBF2CB, 0xFFF6E3D7, 0xFFE3ECF1, 0xFFEFE6F0, 0xFFE9EEDB, 0xFFF8E9C9, 0xFFE0EFE9)
private val TINTS_DARK = listOf(0xFF1F2C25, 0xFF3A3418, 0xFF3A2A20, 0xFF1F2B33, 0xFF2E2433, 0xFF2A2F1C, 0xFF3A2F17, 0xFF1B302A)

/** The same soft background the web app gives a recipe without a photo. */
fun tint(seed: String, dark: Boolean): Color {
    var h = 0L
    for (ch in seed) h = (h * 31 + ch.code) and 0xFFFFFFFFL
    return Color((if (dark) TINTS_DARK else TINTS)[(h % TINTS.size).toInt()])
}

fun parseColor(hex: String): Color? = runCatching {
    val s = hex.removePrefix("#")
    if (s.length == 6) Color(("FF$s").toLong(16)) else null
}.getOrNull()

fun imageUrl(key: String, thumb: Boolean) = "${FondApp.instance.store.api.base}/img/${key}${if (thumb) "_t" else ""}.jpg"

/** A recipe's photo, or its food glyph on a soft tint when it has none. */
@Composable
fun Photo(image: String, color: String, title: String, tags: List<String>, modifier: Modifier = Modifier, thumb: Boolean = true, iconSize: Dp = 34.dp) {
    val c = LocalFond.current
    if (image.isNotEmpty()) {
        Box(modifier.background(parseColor(color) ?: c.sunk)) {
            AsyncImage(model = imageUrl(image, thumb), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    } else {
        Box(modifier.background(tint(title, c.dark)), contentAlignment = Alignment.Center) {
            Icon(painterResource(foodIcon(title, tags)), null, tint = c.ink2.copy(alpha = 0.75f), modifier = Modifier.size(iconSize))
        }
    }
}

/** A round tick box, as on the web: empty ring, or filled with a check that springs in. */
@Composable
fun TickCircle(on: Boolean, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val c = LocalFond.current
    val bg by animateColorAsState(if (on) c.bay else Color.Transparent, label = "tick")
    val s by animateFloatAsState(if (on) 1.06f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "tickScale")
    Box(
        modifier.size(size).scale(s).clip(CircleShape).background(bg)
            .then(if (on) Modifier else Modifier.border(1.5.dp, c.line2, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Rounded.Check, null, tint = c.onBay, modifier = Modifier.size(size * 0.62f))
    }
}

/** The web app's segmented control: a sunk pill with the chosen option raised. */
@Composable
fun Segmented(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val c = LocalFond.current
    Row(modifier.clip(RoundedCornerShape(999.dp)).background(c.sunk).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for ((key, label) in options) {
            val on = key == selected
            val bg by animateColorAsState(if (on) c.surface else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(999.dp)).background(bg)
                    .clickable(role = Role.Tab) { onSelect(key) }.heightIn(min = 34.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = Type.label, color = if (on) c.ink else c.ink2, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** A pill that toggles, like "Weigh" and "Baker's %". */
@Composable
fun ToggleChip(label: String, on: Boolean, icon: ImageVector? = null, iconRes: Int? = null, onClick: () -> Unit) {
    val c = LocalFond.current
    val bg by animateColorAsState(if (on) c.bay else c.surface, label = "chip")
    val fg = if (on) c.onBay else c.ink
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(999.dp)).background(bg)
            .then(if (on) Modifier else Modifier.border(1.dp, c.line2, RoundedCornerShape(999.dp)))
            .clickable(onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(17.dp).padding(end = 0.dp))
        if (iconRes != null) Icon(painterResource(iconRes), null, tint = fg, modifier = Modifier.size(17.dp))
        if (icon != null || iconRes != null) Spacer(Modifier.width(6.dp))
        Text(label, style = Type.label, color = fg, maxLines = 1)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, enabled: Boolean = true, busy: Boolean = false, onClick: () -> Unit) {
    val c = LocalFond.current
    Surface(
        onClick = onClick, enabled = enabled && !busy, shape = RoundedCornerShape(999.dp),
        color = if (enabled) c.bay else c.line2, contentColor = c.onBay, modifier = modifier.heightIn(min = 48.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (busy) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = c.onBay, strokeWidth = 2.dp)
            else if (icon != null) Icon(icon, null, Modifier.size(20.dp))
            if (busy || icon != null) Spacer(Modifier.width(8.dp))
            Text(text, style = Type.bodyBold.copy(color = c.onBay))
        }
    }
}

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color? = null, onClick: () -> Unit) {
    val c = LocalFond.current
    val fg = color ?: c.bay
    Row(
        modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick).heightIn(min = 40.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = Type.label.copy(fontSize = Type.small.fontSize), color = fg)
    }
}

@Composable
fun OutlineButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val c = LocalFond.current
    Surface(onClick = onClick, shape = RoundedCornerShape(999.dp), color = c.surface, border = BorderStroke(1.dp, c.line2), modifier = modifier.heightIn(min = 44.dp)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (icon != null) {
                Icon(icon, null, tint = c.ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = Type.label.copy(fontSize = Type.small.fontSize), color = c.ink)
        }
    }
}

@Composable
fun IconBtn(icon: ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, label, tint = tint ?: LocalFond.current.ink) }
}

@Composable
fun Stars(rating: Double, modifier: Modifier = Modifier, size: Dp = 28.dp, onRate: (Int) -> Unit) {
    val c = LocalFond.current
    Row(modifier) {
        for (n in 1..5) {
            val on = rating >= n
            Icon(
                if (on) Icons.Rounded.Star else Icons.Rounded.StarOutline, "$n stars",
                tint = if (on) c.butter else c.line2,
                modifier = Modifier.size(size + 8.dp).clip(CircleShape).clickable { onRate(n) }.padding(4.dp),
            )
        }
    }
}

@Composable
fun Chip(text: String, modifier: Modifier = Modifier) {
    val c = LocalFond.current
    Box(modifier.clip(RoundedCornerShape(999.dp)).background(c.wash).padding(horizontal = 11.dp, vertical = 5.dp)) {
        Text(text, style = Type.tiny, color = c.ink2)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = Type.tiny.copy(letterSpacing = 0.06.em), color = LocalFond.current.ink3, modifier = modifier)
}

/** A row in a list that can be tapped: a settings row, a cookbook in a list. */
@Composable
fun RowItem(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalFond.current.line))
}

/** Notes and descriptions: paragraphs, **bold** and links, like the web app's Rich. */
@Composable
fun richText(text: String, link: Color): AnnotatedString = remember(text, link) {
    val re = Regex("""\*\*(.+?)\*\*|(https?://[^\s<>()]+[^\s<>().,;:!?])""")
    buildAnnotatedString {
        var pos = 0
        for (m in re.findAll(text)) {
            append(text.substring(pos, m.range.first))
            val bold = m.groups[1]?.value
            if (bold != null) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(bold) }
            else {
                val url = m.groups[2]!!.value
                withLink(LinkAnnotation.Url(url, TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)))) {
                    append(url.replace(Regex("^https?://(www\\.)?"), "").take(48))
                }
            }
            pos = m.range.last + 1
        }
        append(text.substring(pos))
    }
}

fun timeAgo(seconds: Long): String {
    if (seconds <= 0) return ""
    val d = System.currentTimeMillis() / 1000 - seconds
    return when {
        d < 60 -> "just now"
        d < 3600 -> "${d / 60} min ago"
        d < 86400 -> "${d / 3600} hr ago"
        d < 86400 * 2 -> "yesterday"
        d < 86400 * 30 -> "${d / 86400} days ago"
        d < 86400 * 365 -> "${d / (86400 * 30)} months ago"
        else -> "${d / (86400 * 365)} years ago"
    }
}

fun minutes(m: Int): String = when {
    m <= 0 -> ""
    m < 60 -> "$m min"
    m % 60 == 0 -> "${m / 60} hr"
    else -> "${m / 60} hr ${m % 60} min"
}

fun clock(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun Modifier.plainClick(onClick: () -> Unit) = this.then(
    Modifier.clickable(interactionSource = null, indication = null, onClick = onClick),
)

