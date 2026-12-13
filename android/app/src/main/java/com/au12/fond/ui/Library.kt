package com.au12.fond.ui

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.au12.fond.FondApp
import com.au12.fond.data.ApiException
import com.au12.fond.data.Card
import com.au12.fond.data.Recipe
import com.au12.fond.data.ids
import com.au12.fond.data.obj
import com.au12.fond.data.objOrNull
import com.au12.fond.data.str
import com.au12.fond.data.arrOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

private val SORTS = listOf("new" to "Newest", "az" to "A to Z", "cooked" to "Recently made", "quick" to "Quickest")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen() {
    val app = FondApp.instance
    val store = app.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val cards by store.cards.collectAsState()
    val loading by store.loading.collectAsState()
    val update by app.updater.available.collectAsState()
    val scope = rememberCoroutineScope()
    val prefsStore = remember { app.getSharedPreferences("library", Context.MODE_PRIVATE) }
    var q by rememberSaveable { mutableStateOf("") }
    var fav by rememberSaveable { mutableStateOf(false) }
    var quick by rememberSaveable { mutableStateOf(false) }
    var tag by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(prefsStore.getString("sort", "new") ?: "new") }
    var sortOpen by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<Long>?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val grid = rememberLazyGridState()

    // Titles and tags match at once; the server's full-text index then adds matches from ingredients, steps and notes.
    LaunchedEffect(q) {
        hits = null
        val term = q.trim()
        if (term.length < 2) return@LaunchedEffect
        delay(160)
        hits = runCatching { store.api.call("GET", "/search?q=" + Uri.encode(term)).arrOrNull()?.ids() }.getOrNull()
    }

    val tags = remember(cards) {
        cards.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedWith(compareBy({ -it.value }, { it.key })).take(14).map { it.key }
    }
    val shown by remember(cards, q, fav, quick, tag, sort, hits) {
        derivedStateOf {
            var list = cards
            if (fav) list = list.filter { it.fav }
            if (quick) list = list.filter { it.total in 1..30 }
            if (tag.isNotEmpty()) list = list.filter { tag in it.tags }
            val term = q.trim().lowercase()
            if (term.isNotEmpty()) {
                val words = term.split(Regex("\\s+"))
                fun local(r: Card) = words.all { w -> r.title.lowercase().contains(w) || r.tags.any { it.lowercase().contains(w) } }
                val rank = (hits ?: emptyList()).withIndex().associate { it.value to it.index }
                list.filter { local(it) || it.id in rank }.sortedWith(compareBy({ if (local(it)) 0 else 1 }, { rank[it.id] ?: 1_000_000 }))
            } else when (sort) {
                "az" -> list.sortedBy { it.title.lowercase() }
                "cooked" -> list.sortedWith(compareBy({ -it.lastCooked }, { -it.created }))
                "quick" -> list.sortedBy { if (it.total > 0) it.total else 1_000_000 }
                else -> list.sortedWith(compareBy({ -it.created }, { -it.id }))
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        PullToRefreshBox(isRefreshing = loading, onRefresh = { scope.launch { store.refresh() } }, modifier = Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                state = grid,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Recipes", style = Type.display, color = c.ink, modifier = Modifier.weight(1f))
                            if (update != null) IconBtn(Icons.Rounded.SystemUpdate, "Update available", tint = c.bay) { nav.go(Screen.Settings) }
                            IconBtn(Icons.Rounded.Casino, "Surprise me") {
                                val pool = shown.ifEmpty { cards }
                                if (pool.isNotEmpty()) nav.go(Screen.RecipePage(pool.random().id))
                            }
                            IconBtn(Icons.Rounded.Settings, "Settings") { nav.go(Screen.Settings) }
                        }
                        SearchField(q, { q = it }, "Search ${if (cards.isEmpty()) "" else "${cards.size} "}recipes")
                        LazyRow(
                            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item { ToggleChip("Favorites", fav, icon = Icons.Rounded.Favorite) { fav = !fav } }
                            item { ToggleChip("Quick", quick, icon = Icons.Rounded.Schedule) { quick = !quick } }
                            items(tags) { t -> ToggleChip(t, tag == t) { tag = if (tag == t) "" else t } }
                            item {
                                Box {
                                    ToggleChip(SORTS.first { it.first == sort }.second, false, icon = Icons.AutoMirrored.Rounded.Sort) { sortOpen = true }
                                    DropdownMenu(sortOpen, { sortOpen = false }) {
                                        for ((k, label) in SORTS) DropdownMenuItem(text = { Text(label) }, onClick = {
                                            sort = k
                                            prefsStore.edit().putString("sort", k).apply()
                                            sortOpen = false
                                        })
                                    }
                                }
                            }
                        }
                    }
                }
                if (shown.isEmpty() && !loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (cards.isEmpty()) "No recipes yet" else "Nothing matches", style = Type.title, color = c.ink)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (cards.isEmpty()) "Save one from any recipe site with the + button, or share a page to Fond from your browser." else "Try fewer words, or clear the filters.",
                                style = Type.body, color = c.ink2, modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }
                }
                items(shown, key = { it.id }) { card -> RecipeTile(card) { nav.go(Screen.RecipePage(card.id)) } }
            }
        }
        FloatingActionButton(
            onClick = { adding = true }, containerColor = c.bay, contentColor = c.onBay, shape = CircleShape,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
        ) { Icon(Icons.Rounded.Add, "Add a recipe") }
    }
    if (adding) AddSheet { adding = false }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val c = LocalFond.current
    Row(
        modifier.fillMaxWidth().padding(top = 10.dp).height(46.dp).clip(RoundedCornerShape(999.dp)).background(c.sunk).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = c.ink3, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = Type.body, color = c.ink3, maxLines = 1)
            BasicTextField(
                value, onChange, singleLine = true, textStyle = Type.body.copy(color = c.ink), cursorBrush = SolidColor(c.bay),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) Icon(Icons.Rounded.Close, "Clear", tint = c.ink3, modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onChange("") })
    }
}

@Composable
fun RecipeTile(card: Card, onClick: () -> Unit) {
    val c = LocalFond.current
    Column(Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Box {
            Photo(card.image, card.color, card.title, card.tags, Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(16.dp)))
            if (card.fav) Icon(
                Icons.Rounded.Favorite, "Favorite", tint = c.tomato,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(28.dp).clip(CircleShape).background(c.surface.copy(alpha = 0.92f)).padding(6.dp),
            )
        }
        Text(card.title, style = Type.heading.copy(fontSize = Type.body.fontSize, lineHeight = Type.body.lineHeight), color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 2.dp, end = 2.dp))
        val meta = listOfNotNull(minutes(card.total).ifEmpty { null }, card.source.ifEmpty { null }).joinToString(" · ")
        if (meta.isNotEmpty()) Text(meta, style = Type.tiny, color = c.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp, start = 2.dp, end = 2.dp))
    }
}

/** Add a recipe: from a link (the clipboard's, if it holds one), from pasted text, a photo, or by hand. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(onClose: () -> Unit) {
    val app = FondApp.instance
    val store = app.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val me by store.me.collectAsState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var url by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("link") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var duplicate by remember { mutableStateOf<JsonObject?>(null) }
    var draft by remember { mutableStateOf<JsonObject?>(null) }

    LaunchedEffect(Unit) {
        val clip = (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
        val t = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        Regex("""https?://\S+""").find(t)?.let { url = it.value }
    }

    fun opened(recipe: JsonObject) {
        scope.launch { runCatching { store.loadCards() } }
        onClose()
        nav.go(Screen.RecipePage(recipe.long("id")))
    }

    fun save(force: Boolean = false) {
        if (busy) return
        busy = true; error = ""; duplicate = null; draft = null
        scope.launch {
            try {
                val out = store.api.call("POST", "/import/url", buildJsonObject {
                    put("url", JsonPrimitive(url.trim())); put("force", JsonPrimitive(force))
                }).objOrNull()!!
                if (out["duplicate"] != null) duplicate = out.obj("recipe")
                else {
                    val r = out.obj("recipe")!!
                    store.toast("Saved “${r.str("title")}”")
                    opened(r)
                }
            } catch (e: ApiException) {
                error = e.message ?: ""
                draft = e.data?.obj("draft")
            } finally {
                busy = false
            }
        }
    }

    fun saveText() {
        if (busy) return
        busy = true; error = ""
        scope.launch {
            try {
                val out = store.api.call("POST", "/import/text", buildJsonObject { put("text", JsonPrimitive(text)) }).objOrNull()!!
                opened(out.obj("recipe")!!)
            } catch (e: ApiException) {
                error = e.message ?: ""
            } finally {
                busy = false
            }
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true; error = ""
        scope.launch {
            try {
                val bytes = store.io { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                val out = store.api.upload("/import/photo", bytes, context.contentResolver.getType(uri) ?: "image/jpeg").objOrNull()!!
                opened(out.obj("recipe")!!)
            } catch (e: Exception) {
                error = e.message ?: "That photo couldn’t be read"
            } finally {
                busy = false
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = c.paper) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding().imePadding().animateContentSize()) {
            Text("Add a recipe", style = Type.title, color = c.ink)
            Spacer(Modifier.height(14.dp))
            Segmented(listOf("link" to "From a link", "text" to "Paste text"), mode, Modifier.fillMaxWidth()) { mode = it; error = "" }
            Spacer(Modifier.height(14.dp))
            if (mode == "link") {
                Field(url, { url = it }, "Recipe link", "https://…", KeyboardType.Uri, ImeAction.Go) { if (url.isNotBlank()) save() }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Save to Fond", Modifier.fillMaxWidth(), icon = Icons.Rounded.Link, busy = busy, enabled = url.isNotBlank()) { save() }
            } else {
                Field(text, { text = it }, "The recipe", "Paste the title, ingredients and steps", singleLine = false, minLines = 6)
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Read it", Modifier.fillMaxWidth(), icon = Icons.Rounded.ContentPaste, busy = busy, enabled = text.isNotBlank()) { saveText() }
            }
            if (error.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(error, style = Type.small, color = c.tomato)
                draft?.let { d ->
                    QuietButton("Fill it in yourself", icon = Icons.Rounded.Edit) {
                        onClose()
                        nav.go(Screen.Edit(0, Recipe.blank().with("title" to JsonPrimitive(d.str("title"))).with("description" to JsonPrimitive(d.str("description"))).with("sourceUrl" to JsonPrimitive(d.str("sourceUrl")))))
                    }
                }
            }
            duplicate?.let { d ->
                Spacer(Modifier.height(12.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.butterSoft).padding(14.dp)) {
                    Text("“${d.str("title")}” is already in Fond.", style = Type.body, color = c.ink)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        QuietButton("Open it") { opened(d) }
                        QuietButton("Save another copy") { save(force = true) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Divider()
            Spacer(Modifier.height(6.dp))
            if (me?.features?.ai == true) RowItem(Modifier.padding(horizontal = 0.dp), onClick = {
                pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) {
                Icon(Icons.Rounded.PhotoCamera, null, tint = c.bay)
                Spacer(Modifier.width(14.dp))
                Column { Text("From a photo", style = Type.bodyBold, color = c.ink); Text("A cookbook page or a recipe card", style = Type.small, color = c.ink2) }
            }
            RowItem(onClick = { onClose(); nav.go(Screen.Edit(0)) }) {
                Icon(Icons.Rounded.Edit, null, tint = c.bay)
                Spacer(Modifier.width(14.dp))
                Column { Text("Write one", style = Type.bodyBold, color = c.ink); Text("Start from a blank recipe", style = Type.small, color = c.ink2) }
            }
        }
    }
}

private fun JsonObject.long(key: String) = (this[key] as? JsonPrimitive)?.content?.toLongOrNull() ?: 0L
