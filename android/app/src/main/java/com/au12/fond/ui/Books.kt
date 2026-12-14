package com.au12.fond.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.au12.fond.FondApp
import com.au12.fond.R
import com.au12.fond.data.Cookbook
import com.au12.fond.data.json
import com.au12.fond.data.objOrNull
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put

private val COVER = mapOf(
    "bay" to 0xFF2A3F30, "tomato" to 0xFF62281F, "chestnut" to 0xFF6A3B1C, "ocean" to 0xFF223A4B,
    "plum" to 0xFF44283B, "charcoal" to 0xFF2A2B2C, "butter" to 0xFFAD8840, "paper" to 0xFFC6B796,
)

/** A cookbook's cover: the leather the server draws for it, with a hinge, a stamped frame and gilt lettering. */
@Composable
fun Cover(book: Cookbook, modifier: Modifier = Modifier, large: Boolean = false) {
    val store = FondApp.instance.store
    val context = LocalContext.current
    val light = book.color == "butter" || book.color == "paper"
    val ink = when (book.color) { "butter" -> Color(0xFF2C2210); "paper" -> Color(0xFF33291A); else -> Color(0xFFD8C592) }
    val shape = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 12.dp, bottomEnd = 12.dp)
    BoxWithConstraints(modifier.aspectRatio(3f / 4f).clip(shape).background(Color(COVER[book.color] ?: 0xFF24362B))) {
        val w = maxWidth
        if (book.leather > 0) {
            val req = remember(book.leather, book.color, large) {
                ImageRequest.Builder(context).data("${store.api.base}/leather/${book.leather}-${book.color}-${if (large) "l" else "s"}.jpg")
                    .httpHeaders(NetworkHeaders.Builder().set("Authorization", "Bearer ${store.session.token}").build()).build()
            }
            AsyncImage(req, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        // The hinge by the spine, and a little shade toward the corners.
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to Color.Black.copy(alpha = 0.3f), 0.034f to Color.White.copy(alpha = 0.05f), 0.066f to Color.Black.copy(alpha = 0.26f),
            0.088f to Color.White.copy(alpha = 0.04f), 0.125f to Color.Transparent,
        )))
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(0.52f to Color.Transparent, 1f to Color(0x33140C04), radius = with(LocalDensity.current) { w.toPx() * 0.95f })))
        // A blind-stamped frame with a faint gilt line inside it.
        Box(Modifier.fillMaxSize().padding(start = w * 0.13f, end = w * 0.06f, top = w * 0.08f, bottom = w * 0.08f).border(1.dp, Color.Black.copy(alpha = 0.34f), RoundedCornerShape(3.dp)).padding(w * 0.012f).border(1.dp, ink.copy(alpha = 0.3f), RoundedCornerShape(2.dp)))
        Column(
            Modifier.fillMaxSize().padding(start = w * 0.18f, end = w * 0.1f, top = w * 0.12f, bottom = w * 0.12f),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val shadow = if (light) Shadow(Color.White.copy(alpha = 0.28f), Offset(0f, 1f), 0f) else Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, -1f), 0f)
            // As big as the cover allows, but never so big that a long word breaks across lines.
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val size = remember(book.title, w) {
                val max = with(density) { (w * 0.15f).toSp() }
                val room = with(density) { (w * 0.70f).toPx() }
                val longest = book.title.split(Regex("\\s+")).maxByOrNull { it.length } ?: ""
                val at = measurer.measure(longest, Type.title.copy(fontSize = max)).size.width
                if (at > room) max * (room / at) else max
            }
            Text(book.title, style = Type.title.copy(fontSize = size, lineHeight = size * 1.06f, shadow = shadow), color = ink.copy(alpha = 0.94f), textAlign = TextAlign.Center, maxLines = 4)
            if (book.subtitle.isNotEmpty()) Text(
                book.subtitle, style = Type.lead.copy(fontStyle = FontStyle.Italic, fontSize = size * 0.46f, lineHeight = size * 0.6f, shadow = shadow),
                color = ink.copy(alpha = 0.8f), textAlign = TextAlign.Center, modifier = Modifier.padding(top = w * 0.03f), maxLines = 3,
            )
            Image(painterResource(R.drawable.ic_launcher_monochrome), null, colorFilter = ColorFilter.tint(ink.copy(alpha = 0.82f)), modifier = Modifier.padding(top = w * 0.03f).size(w * 0.24f))
        }
    }
}

private val COLORS = listOf("bay", "tomato", "chestnut", "butter", "ocean", "plum", "charcoal", "paper")

@Composable
fun BooksScreen() {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val books by store.books.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { store.loadBooks() } }
    PullToRefreshBox(isRefreshing = loading, onRefresh = { scope.launch { loading = true; runCatching { store.loadBooks() }; loading = false } }) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 100.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(22.dp), modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Cookbooks", style = Type.display, color = c.ink, modifier = Modifier.weight(1f))
                    IconBtn(Icons.Rounded.Add, "New cookbook", tint = c.bay) { creating = true }
                }
            }
            if (books.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("A cookbook is a collection you arrange yourself, bound in its own leather. Make one here, then add recipes from a recipe’s menu.", style = Type.body, color = c.ink2, modifier = Modifier.padding(vertical = 30.dp))
            }
            items(books, key = { it.id }) { b ->
                Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { nav.go(Screen.Book(b.id)) }) {
                    Cover(b, Modifier.fillMaxWidth())
                    Text("${b.count} recipe${if (b.count == 1) "" else "s"}", style = Type.tiny, color = c.ink3, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
                }
            }
        }
    }
    if (creating) NewBookDialog { creating = false }
}

@Composable
private fun NewBookDialog(onClose: () -> Unit) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var color by remember { mutableStateOf("bay") }
    AlertDialog(
        onDismissRequest = onClose, containerColor = c.paper,
        title = { Text("New cookbook", style = Type.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(title, { title = it }, "Title")
                Field(subtitle, { subtitle = it }, "Subtitle (optional)")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in COLORS) Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(COVER[k]!!)).then(if (k == color) Modifier.border(2.dp, c.bay, CircleShape).padding(3.dp).border(2.dp, c.paper, CircleShape) else Modifier).clickable { color = k },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                scope.launch {
                    try {
                        store.api.call("POST", "/cookbooks", buildJsonObject {
                            put("title", title.trim()); put("subtitle", subtitle.trim()); put("color", color); put("leather", (1..Int.MAX_VALUE).random().toLong())
                        })
                        store.loadBooks()
                        onClose()
                    } catch (e: Exception) {
                        store.oops(e)
                    }
                }
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
fun BookScreen(id: Long) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val books by store.books.collectAsState()
    val cards by store.cards.collectAsState()
    val scope = rememberCoroutineScope()
    var book by remember { mutableStateOf(books.firstOrNull { it.id == id }) }
    // The book as the server sent it, so a save sends back everything this app doesn't show.
    var raw by remember { mutableStateOf<JsonObject?>(null) }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        runCatching {
            val o = store.api.call("GET", "/cookbooks/$id").objOrNull()!!
            raw = o
            book = json.decodeFromJsonElement<Cookbook>(o)
        }.onFailure { store.oops(it) }
    }
    val b = book
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 60.dp)) {
        item {
            Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { nav.back() }
                Spacer(Modifier.weight(1f))
                if (b != null && raw != null) Box {
                    IconBtn(Icons.Rounded.MoreVert, "More") { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Change cover") }, leadingIcon = { Icon(Icons.Rounded.Palette, null) }, onClick = { menu = false; editing = true })
                        DropdownMenuItem(text = { Text("Delete cookbook", color = c.tomato) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = c.tomato) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        }
        if (b == null) return@LazyColumn
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Cover(b, Modifier.widthIn(max = 240.dp).fillMaxWidth(0.62f), large = true)
                if (b.description.isNotEmpty()) Text(b.description, style = Type.lead, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp))
                Spacer(Modifier.height(10.dp))
            }
        }
        val entries = b.entries ?: emptyList()
        val chapters = listOf("") + b.chapters
        for (ch in chapters) {
            val inside = entries.filter { it.chapter == ch }.mapNotNull { e -> cards.firstOrNull { it.id == e.recipeId } }
            if (inside.isEmpty()) continue
            if (ch.isNotEmpty()) item { Label(ch, Modifier.padding(start = 20.dp, top = 22.dp, bottom = 4.dp)) }
            items(inside, key = { "$ch:${it.id}" }) { card ->
                Row(Modifier.fillMaxWidth().clickable { nav.go(Screen.RecipePage(card.id)) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Photo(card.image, card.color, card.title, card.tags, Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)), iconSize = 24.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(card.title, style = Type.heading.copy(fontSize = Type.body.fontSize), color = c.ink, maxLines = 2)
                        if (card.total > 0) Text(minutes(card.total), style = Type.tiny, color = c.ink3)
                    }
                }
            }
        }
        if (entries.isEmpty()) item { Text("No recipes in this cookbook yet. Add one from a recipe’s menu, under Cookbooks.", style = Type.body, color = c.ink2, modifier = Modifier.padding(20.dp)) }
    }
    val source = raw
    if (editing && b != null && source != null) CoverSheet(b, onClose = { editing = false }) { color, leather ->
        scope.launch {
            try {
                val body = JsonObject(source - "entries" + mapOf("color" to JsonPrimitive(color), "leather" to JsonPrimitive(leather)))
                val out = store.api.call("PUT", "/cookbooks/$id", body).objOrNull()!!
                raw = out
                book = json.decodeFromJsonElement<Cookbook>(out)
                editing = false
                runCatching { store.loadBooks() }
            } catch (e: Exception) {
                store.oops(e)
            }
        }
    }
    if (confirmDelete && b != null) AlertDialog(
        onDismissRequest = { confirmDelete = false }, containerColor = c.paper,
        title = { Text("Delete “${b.title}”?") },
        text = { Text("Its recipes stay in your library.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch {
                    try {
                        store.api.call("DELETE", "/cookbooks/$id")
                        runCatching { store.loadBooks() }
                        nav.back()
                        store.toast("Cookbook deleted")
                    } catch (e: Exception) {
                        store.oops(e)
                    }
                }
            }) { Text("Delete", color = c.tomato) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

/**
 * The cover's colour and leather, as on the web: each New leather deals a different hide, Previous goes
 * back one, and nothing changes until Save.
 */
@Composable
private fun CoverSheet(book: Cookbook, onClose: () -> Unit, onSave: (String, Long) -> Unit) {
    val c = LocalFond.current
    var color by remember { mutableStateOf(book.color) }
    var leather by remember { mutableStateOf(book.leather) }
    var passed by remember { mutableStateOf(listOf<Long>()) }
    FondSheet("Cover", onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(book.copy(color = color, leather = leather), Modifier.width(120.dp))
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in COLORS.chunked(4)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (k in row) Box(
                        Modifier.size(32.dp).clip(CircleShape).background(Color(COVER[k]!!)).then(if (k == color) Modifier.border(2.dp, c.bay, CircleShape).padding(3.dp).border(2.dp, c.paper, CircleShape) else Modifier).clickable { color = k },
                    )
                }
                OutlineButton("New leather", icon = Icons.Rounded.Refresh) {
                    passed = passed + leather
                    leather = (1..Int.MAX_VALUE).random().toLong()
                }
                if (passed.isNotEmpty()) QuietButton("Previous", icon = Icons.AutoMirrored.Rounded.Undo) {
                    leather = passed.last()
                    passed = passed.dropLast(1)
                }
            }
        }
        Text("Each press deals a different hide. The cover only changes when you save.", style = Type.small, color = c.ink3, modifier = Modifier.padding(top = 12.dp))
        PrimaryButton("Save cover", Modifier.padding(top = 16.dp).fillMaxWidth(), enabled = color != book.color || leather != book.leather) { onSave(color, leather) }
    }
}
