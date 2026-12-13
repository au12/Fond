package com.au12.fond.ui

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.au12.fond.FondApp
import com.au12.fond.data.ShopItem
import com.au12.fond.data.ShopLine
import com.au12.fond.data.ShopView
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put

/** The shopping list: added up by the shared core, sorted into aisles, shared live with the household. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ShoppingScreen() {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs by store.prefs.collectAsState()
    val cached = remember { store.read("shopping")?.let { runCatching { com.au12.fond.data.json.decodeFromJsonElement(ListSerializer(ShopItem.serializer()), it) }.getOrNull() } }
    var items by remember { mutableStateOf(cached ?: emptyList()) }
    var shop by remember { mutableStateOf(ShopView()) }
    var loading by remember { mutableStateOf(false) }
    var draft by rememberSaveable { mutableStateOf("") }
    var doneOpen by rememberSaveable { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var menu by remember { mutableStateOf(false) }

    fun take(list: kotlinx.serialization.json.JsonElement) {
        items = com.au12.fond.data.json.decodeFromJsonElement(ListSerializer(ShopItem.serializer()), list)
        store.write("shopping", list)
    }
    suspend fun refresh() {
        loading = true
        runCatching { take(store.api.call("GET", "/shopping")) }.onFailure { if ((it as? com.au12.fond.data.ApiException)?.offline != true) store.oops(it) }
        loading = false
    }
    LaunchedEffect(Unit) {
        refresh()
        store.changes.collect { if (it == "shopping") refresh() }
    }
    LaunchedEffect(items, prefs.raw) {
        val input = buildJsonObject { put("items", com.au12.fond.data.json.encodeToJsonElement(ListSerializer(ShopItem.serializer()), items)); put("prefs", prefs.forCore()) }
        runCatching { shop = store.core.typed("shopping", input) }.onFailure { store.oops(it) }
    }

    fun bulk(ids: List<Long>, body: kotlinx.serialization.json.JsonObject) = scope.launch {
        val real = ids.filter { it > 0 }
        if (real.isEmpty()) return@launch
        runCatching { take(store.api.call("POST", "/shopping/bulk", kotlinx.serialization.json.JsonObject(body + ("ids" to JsonArray(real.map { JsonPrimitive(it) }))))) }.onFailure { store.oops(it) }
    }
    fun toggle(l: ShopLine) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        val to = !l.checked
        items = items.map { if (it.id in l.ids) it.copy(checked = to) else it }
        bulk(l.ids, buildJsonObject { put("checked", to) })
    }
    fun remove(lines: List<ShopLine>) {
        val ids = lines.flatMap { it.ids }.toSet()
        val gone = items.filter { it.id in ids }
        items = items.filter { it.id !in ids }
        bulk(ids.toList(), buildJsonObject { put("delete", true) })
        store.toast("${gone.size} line${if (gone.size == 1) "" else "s"} deleted", "Undo") {
            val back = store.api.call("POST", "/shopping", buildJsonObject {
                put("items", buildJsonArray { for (g in gone) add(buildJsonObject { put("text", g.text); g.recipeId?.let { put("recipeId", it) }; put("recipeTitle", g.recipeTitle); put("group", g.group) }) })
            })
            take(back)
            val ticked = items.filter { b -> gone.any { g -> g.checked && g.text == b.text } && !b.checked }.map { it.id }
            if (ticked.isNotEmpty()) take(store.api.call("POST", "/shopping/bulk", buildJsonObject { put("ids", JsonArray(ticked.map { JsonPrimitive(it) })); put("checked", true) }))
        }
    }
    fun group(ids: List<Long>, g: String) = scope.launch {
        runCatching { take(store.api.call("POST", "/shopping/group", buildJsonObject { put("ids", JsonArray(ids.map { JsonPrimitive(it) })); put("group", g) })) }.onFailure { store.oops(it) }
    }
    fun add() {
        val texts = draft.split(Regex("[\\n,]")).map { it.trim() }.filter { it.isNotEmpty() }
        if (texts.isEmpty()) return
        draft = ""
        scope.launch {
            runCatching { take(store.api.call("POST", "/shopping", buildJsonObject { put("items", buildJsonArray { for (t in texts) add(buildJsonObject { put("text", t) }) }) })) }.onFailure { store.oops(it) }
        }
    }
    fun clear(all: Boolean) = scope.launch {
        runCatching { take(store.api.call("POST", "/shopping/clear", buildJsonObject { put("all", all) })) }.onFailure { store.oops(it) }
    }
    val all = shop.aisles.flatMap { it.lines } + shop.done
    val pickedLines = all.filter { it.key in picked }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp).padding(top = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (picked.isEmpty()) {
                    Text("Shopping list", style = Type.display, color = c.ink, modifier = Modifier.weight(1f))
                    Box {
                        IconBtn(Icons.Rounded.MoreVert, "More") { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Share the list") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = {
                                menu = false
                                val text = shop.aisles.joinToString("\n\n") { a -> a.name + "\n" + a.lines.joinToString("\n") { "• " + it.text } }
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
                            })
                            DropdownMenuItem(text = { Text("Clear ticked items") }, onClick = { menu = false; clear(false) })
                            DropdownMenuItem(text = { Text("Clear everything", color = c.tomato) }, onClick = { menu = false; clear(true) })
                        }
                    }
                } else {
                    IconBtn(Icons.Rounded.Close, "Cancel") { picked = emptySet() }
                    Text("${picked.size} selected", style = Type.title, color = c.ink, modifier = Modifier.weight(1f))
                    if (pickedLines.size == 1 && pickedLines[0].count > 1) IconBtn(Icons.Rounded.CallSplit, "Separate") {
                        val l = pickedLines[0]
                        scope.launch { for (id in l.ids) runCatching { take(store.api.call("POST", "/shopping/group", buildJsonObject { put("ids", JsonArray(listOf(JsonPrimitive(id)))); put("group", "solo:$id") })) } }
                        picked = emptySet()
                    }
                    if (pickedLines.size > 1) IconBtn(Icons.Rounded.CallMerge, "Merge") {
                        group(pickedLines.flatMap { it.ids }, "m:" + java.util.UUID.randomUUID().toString().take(8))
                        picked = emptySet()
                        store.toast("Merged into one line")
                    }
                    IconBtn(Icons.Rounded.Delete, "Delete", tint = c.tomato) { remove(pickedLines); picked = emptySet() }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).height(48.dp).clip(RoundedCornerShape(999.dp)).background(c.sunk).padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (draft.isEmpty()) Text("Add items, commas for several", style = Type.body, color = c.ink3)
                    BasicTextField(
                        draft, { draft = it }, singleLine = true, textStyle = Type.body.copy(color = c.ink), cursorBrush = SolidColor(c.bay),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { add() }), modifier = Modifier.fillMaxWidth(),
                    )
                }
                Box(Modifier.size(40.dp).clip(CircleShape).background(if (draft.isBlank()) c.line else c.bay).combinedClickable(onClick = { add() }), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, "Add", tint = if (draft.isBlank()) c.ink3 else c.onBay)
                }
            }
        }
        PullToRefreshBox(isRefreshing = loading, onRefresh = { scope.launch { refresh() } }, modifier = Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 100.dp, top = 6.dp)) {
                if (shop.total == 0 && !loading) item {
                    Column(Modifier.fillMaxWidth().padding(vertical = 60.dp, horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Nothing on the list", style = Type.title, color = c.ink)
                        Text("Add things above, or from a recipe’s ingredients. Lines for the same food add up into one.", style = Type.body, color = c.ink2, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                for (a in shop.aisles) {
                    item(key = "a:${a.name}") { Label(a.name, Modifier.padding(start = 20.dp, top = 18.dp, bottom = 2.dp)) }
                    items(a.lines, key = { it.key }) { l ->
                        SwipeLine(l, l.key in picked, picked.isNotEmpty(), onTap = {
                            if (picked.isNotEmpty()) picked = if (l.key in picked) picked - l.key else picked + l.key else toggle(l)
                        }, onLong = {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            picked = picked + l.key
                        }, onDelete = { remove(listOf(l)) })
                    }
                }
                if (shop.done.isNotEmpty()) {
                    item(key = "done") {
                        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { doneOpen = !doneOpen }).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("In the basket · ${shop.done.size}", style = Type.label, color = c.ink2, modifier = Modifier.weight(1f))
                            Icon(if (doneOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = c.ink3)
                        }
                    }
                    if (doneOpen) items(shop.done, key = { "d:" + it.key }) { l ->
                        SwipeLine(l, l.key in picked, picked.isNotEmpty(), onTap = {
                            if (picked.isNotEmpty()) picked = if (l.key in picked) picked - l.key else picked + l.key else toggle(l)
                        }, onLong = { picked = picked + l.key }, onDelete = { remove(listOf(l)) })
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun SwipeLine(l: ShopLine, selected: Boolean, selecting: Boolean, onTap: () -> Unit, onLong: () -> Unit, onDelete: () -> Unit) {
    val c = LocalFond.current
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) {
            onDelete()
            state.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    val bg by animateColorAsState(if (selected) c.wash else c.paper, label = "sel")
    SwipeToDismissBox(
        state, enableDismissFromStartToEnd = false, gesturesEnabled = !selecting,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(c.tomato).padding(horizontal = 24.dp), contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Rounded.Delete, "Delete", tint = c.onBay)
            }
        },
    ) {
        Row(
            Modifier.fillMaxWidth().background(bg).combinedClickable(onClick = onTap, onLongClick = onLong).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TickCircle(if (selecting) selected else l.checked)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    buildAnnotatedString {
                        if (l.amount.isNotEmpty()) {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(l.amount) }
                            append(" ")
                        }
                        append(l.name.ifEmpty { l.text })
                    },
                    style = Type.body.copy(textDecoration = if (l.checked) TextDecoration.LineThrough else null),
                    color = if (l.checked) c.ink3 else c.ink,
                )
                if (l.from.isNotEmpty() || l.count > 1) Text(
                    listOfNotNull(l.from.joinToString(", ").ifEmpty { null }, if (l.count > 1) "${l.count} lines${if (l.manual) ", merged by hand" else ""}" else null).joinToString(" · "),
                    style = Type.tiny, color = c.ink3, maxLines = 1,
                )
            }
        }
    }
}
