package com.au12.fond.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ShoppingBasket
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
import androidx.compose.ui.unit.dp
import com.au12.fond.FondApp
import com.au12.fond.data.PlanEntry
import com.au12.fond.data.json
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanScreen() {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val cards by store.cards.collectAsState()
    val prefs by store.prefs.collectAsState()
    val today = remember { LocalDate.now() }
    val first = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    var weekOf by rememberSaveable { mutableStateOf(today.with(TemporalAdjusters.previousOrSame(first)).toString()) }
    val start = LocalDate.parse(weekOf)
    val days = (0L until 7L).map { start.plusDays(it) }
    var entries by remember(weekOf) { mutableStateOf(store.read("plan-$weekOf")?.let { runCatching { json.decodeFromJsonElement(ListSerializer(PlanEntry.serializer()), it) }.getOrNull() } ?: emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<LocalDate?>(null) }
    var shopping by remember { mutableStateOf(false) }

    suspend fun load() {
        loading = true
        runCatching {
            val list = store.api.call("GET", "/plan?from=${days.first()}&to=${days.last()}")
            entries = json.decodeFromJsonElement(ListSerializer(PlanEntry.serializer()), list)
            store.write("plan-$weekOf", list)
        }.onFailure { if ((it as? com.au12.fond.data.ApiException)?.offline != true) store.oops(it) }
        loading = false
    }
    LaunchedEffect(weekOf) { load() }
    LaunchedEffect(Unit) { store.changes.collect { if (it == "plan") load() } }

    fun remove(e: PlanEntry) {
        entries = entries.filter { it.id != e.id }
        scope.launch {
            runCatching { store.api.call("DELETE", "/plan/${e.id}") }.onFailure { store.oops(it) }
            store.toast("Taken off the plan", "Undo") {
                store.api.call("POST", "/plan", buildJsonObject {
                    put("day", e.day); put("meal", e.meal); put("servings", e.servings); put("text", e.text)
                    if (e.recipeId != null) put("recipeId", e.recipeId) else put("recipeId", JsonNull)
                })
                load()
            }
        }
    }

    /** Puts the week's planned recipes on the shopping list, each scaled to the servings planned. */
    fun shopWeek() {
        val planned = entries.filter { it.recipeId != null }
        if (planned.isEmpty()) return
        shopping = true
        scope.launch {
            try {
                val recipes = coroutineScope {
                    planned.mapNotNull { it.recipeId }.distinct().map { id -> async { runCatching { id to store.recipe(id) }.getOrNull() } }.awaitAll().filterNotNull()
                }
                val input = buildJsonObject {
                    put("entries", json.encodeToJsonElement(ListSerializer(PlanEntry.serializer()), planned))
                    put("recipes", JsonObject(recipes.associate { (id, r) -> id.toString() to r.raw }))
                    put("prefs", prefs.forCore())
                }
                val out = store.core.call("planItems", input) as JsonObject
                val items = out["items"] as JsonArray
                val replace = out["replace"] as JsonArray
                var i = 0
                do {
                    store.api.call("POST", "/shopping", buildJsonObject {
                        put("items", JsonArray(items.drop(i).take(300)))
                        put("replace", if (i == 0) replace else JsonArray(emptyList()))
                    })
                    i += 300
                } while (i < items.size)
                load()
                store.toast("${items.size} item${if (items.size == 1) "" else "s"} on your shopping list", "View") { nav.tab(Screen.Shopping) }
            } catch (e: Exception) {
                store.oops(e)
            } finally {
                shopping = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp).padding(top = 8.dp)) {
            Text("Meal plan", style = Type.display, color = c.ink)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous week") { weekOf = start.minusWeeks(1).toString() }
                Text(
                    "${start.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))} – ${days.last().format(DateTimeFormatter.ofPattern(if (days.last().month == start.month) "d" else "MMM d", Locale.getDefault()))}",
                    style = Type.bodyBold, color = c.ink,
                )
                IconBtn(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next week") { weekOf = start.plusWeeks(1).toString() }
                if (today !in days) QuietButton("This week") { weekOf = today.with(TemporalAdjusters.previousOrSame(first)).toString() }
                Spacer(Modifier.weight(1f))
                if (entries.any { it.recipeId != null }) OutlineButton(if (shopping) "Adding…" else "Shop", icon = Icons.Rounded.ShoppingBasket) { if (!shopping) shopWeek() }
            }
        }
        PullToRefreshBox(isRefreshing = loading, onRefresh = { scope.launch { load() } }, modifier = Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 100.dp)) {
                for (d in days) {
                    val mine = entries.filter { it.day == d.toString() }.sortedWith(compareBy({ MEALS.indexOfFirst { m -> m.first == it.meal } }, { it.position }))
                    item(key = "d$d") {
                        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(d.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())), style = Type.heading, color = if (d == today) c.bay else c.ink)
                            Spacer(Modifier.width(8.dp))
                            Text(d.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())), style = Type.small, color = c.ink3)
                            if (d == today) Text("  · Today", style = Type.label, color = c.bay)
                            Spacer(Modifier.weight(1f))
                            IconBtn(Icons.Rounded.Add, "Add to ${d.dayOfWeek}", tint = c.bay) { adding = d }
                        }
                    }
                    if (mine.isEmpty()) item(key = "e$d") { Text("Nothing planned", style = Type.small, color = c.ink3, modifier = Modifier.padding(start = 20.dp, bottom = 4.dp)) }
                    items(mine, key = { it.id }) { e ->
                        val card = cards.firstOrNull { it.id == e.recipeId }
                        PlanRow(e, card, onOpen = { card?.let { nav.go(Screen.RecipePage(it.id)) } }, onDelete = { remove(e) })
                    }
                }
            }
        }
    }
    adding?.let { d -> PlanSheet(null, "", 0, day = d, onSaved = { scope.launch { load() } }) { adding = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanRow(e: PlanEntry, card: com.au12.fond.data.Card?, onOpen: () -> Unit, onDelete: () -> Unit) {
    val c = LocalFond.current
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) {
            onDelete()
            state.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }
    SwipeToDismissBox(state, enableDismissFromStartToEnd = false, backgroundContent = {
        Box(Modifier.fillMaxSize().background(c.tomato).padding(horizontal = 24.dp), contentAlignment = Alignment.CenterEnd) { Icon(Icons.Rounded.Delete, "Delete", tint = c.onBay) }
    }) {
        Row(Modifier.fillMaxWidth().background(c.paper).clickable(onClick = onOpen).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (card != null) Photo(card.image, card.color, card.title, card.tags, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)), iconSize = 22.dp)
            else Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(c.sunk))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Label(MEALS.firstOrNull { it.first == e.meal }?.second ?: e.meal)
                Text(card?.title ?: e.text, style = Type.bodyBold, color = c.ink, maxLines = 2)
                val state = when {
                    e.recipeId == null -> ""
                    e.onList > 0 && e.shopped >= 0 && e.shopped != e.servings -> "Servings changed since shopping"
                    e.onList > 0 -> "On the shopping list"
                    else -> ""
                }
                val servings = if (e.servings > 0) "${if (e.servings % 1.0 == 0.0) e.servings.toInt() else e.servings} servings" else ""
                val meta = listOf(servings, state).filter { it.isNotEmpty() }.joinToString(" · ")
                if (meta.isNotEmpty()) Text(meta, style = Type.tiny, color = c.ink3)
            }
        }
    }
}
