package com.au12.fond.ui

import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.au12.fond.FondApp
import com.au12.fond.data.ApiException
import com.au12.fond.data.CookState
import com.au12.fond.data.IngView
import com.au12.fond.data.Recipe
import com.au12.fond.data.RecipeView
import com.au12.fond.data.StepView
import com.au12.fond.data.SwapOffer
import com.au12.fond.data.Token
import com.au12.fond.data.long
import com.au12.fond.data.objOrNull
import com.au12.fond.data.str
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Works out a recipe's view with the shared core whenever the recipe, the scale or the units change. */
@Composable
fun rememberView(r: Recipe?, scale: Double, system: String, weigh: Boolean, swaps: Map<String, String> = emptyMap()): RecipeView? {
    val store = FondApp.instance.store
    val prefs by store.prefs.collectAsState()
    var view by remember { mutableStateOf<RecipeView?>(null) }
    LaunchedEffect(r?.raw, scale, system, weigh, prefs.raw, swaps) {
        if (r == null) return@LaunchedEffect
        val input = buildJsonObject {
            put("recipe", r.raw); put("prefs", prefs.forCore()); put("scale", scale); put("system", system); put("weigh", weigh)
            put("swaps", buildJsonObject { for ((line, choice) in swaps) put(line, choice) })
        }
        view = runCatching { store.core.typed<RecipeView>("recipe", input) }.onFailure { store.oops(it) }.getOrNull() ?: view
    }
    return view
}

/** A clock that ticks while any timer runs, for countdowns on screen. */
@Composable
fun rememberNow(): Long {
    val timers by FondApp.instance.timers.all.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timers) {
        while (timers.any { it.running }) {
            now = System.currentTimeMillis()
            delay(250)
        }
        now = System.currentTimeMillis()
    }
    return now
}

/** Keeps the screen on while a recipe is open, if the reader wants that. */
@Composable
fun KeepAwake(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RecipeScreen(id: Long) {
    val app = FondApp.instance
    val store = app.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs by store.prefs.collectAsState()
    val me by store.me.collectAsState()
    var r by remember { mutableStateOf(store.cachedRecipe(id)) }
    var missing by remember { mutableStateOf(false) }
    var cook by remember { mutableStateOf(app.cook.get(id)) }
    var system by rememberSaveable { mutableStateOf(prefs.system) }
    var weigh by rememberSaveable { mutableStateOf(prefs.weigh) }
    var baker by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var menu by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    val ask = LocalAskNotifications.current
    val now = rememberNow()
    val timers by app.timers.all.collectAsState()

    LaunchedEffect(id) {
        try {
            r = store.recipe(id)
        } catch (e: ApiException) {
            if (r == null) missing = true
            if (!e.offline) store.oops(e)
        }
    }
    val recipe = r
    if (baker == null && recipe != null) baker = prefs.baker && recipe.baker
    KeepAwake(prefs.awake && recipe != null)
    val v = rememberView(recipe, cook.scale, system, weigh, cook.swaps)

    fun save(s: CookState) {
        cook = s
        app.cook.put(id, s)
    }
    /** Swaps a line for today, or with null (or the same swap again) puts it back. The recipe never changes. */
    fun setSwap(line: String, choice: String?) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        save(cook.copy(swaps = if (choice != null && cook.swaps[line] != choice) cook.swaps + (line to choice) else cook.swaps - line))
        sheet = ""
    }
    fun setScale(x: Double) = save(cook.copy(scale = x.coerceIn(0.125, 50.0)))
    fun stepServings(d: Int) {
        val rec = recipe ?: return
        if (rec.servings > 0) {
            val servings = rec.servings * cook.scale
            val step = if (rec.servings >= 12) max(1.0, (rec.servings / 4).roundToInt().toDouble()) else 1.0
            setScale(max(step, (servings + d * step).roundToInt().toDouble()) / rec.servings)
        } else {
            val ladder = listOf(0.25, 0.5, 1.0, 1.5, 2.0, 3.0, 4.0, 6.0, 8.0)
            val i = ladder.indexOfFirst { kotlin.math.abs(it - cook.scale) < 0.01 }.let { if (it < 0) 2 else it }
            setScale(ladder[(i + d).coerceIn(0, ladder.lastIndex)])
        }
    }
    fun update(next: Recipe, sendWhole: Boolean = true) {
        r = next
        if (sendWhole) scope.launch { runCatching { store.saveRecipe(next) }.onSuccess { r = it }.onFailure { store.oops(it) } }
    }
    fun fav() {
        val rec = recipe ?: return
        val on = !rec.favorite
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        r = rec.with("favorite" to JsonPrimitive(on))
        store.updateCard(id) { it.copy(fav = on) }
        scope.launch { runCatching { store.api.call("PUT", "/recipes/$id/favorite", buildJsonObject { put("on", on) }) }.onFailure { store.oops(it) } }
    }
    fun cooked(undo: Boolean = false) {
        scope.launch {
            try {
                val out = store.api.call("POST", "/recipes/$id/cooked", buildJsonObject { put("undo", undo) }).objOrNull()!!
                r = r?.with("cookedCount" to out["cookedCount"], "lastCooked" to out["lastCooked"])
                if (!undo) store.toast("Added to your cooking log", "Undo") { cooked(true) }
                runCatching { store.loadCards() }
            } catch (e: Exception) {
                store.oops(e)
            }
        }
    }
    fun rate(n: Int) {
        val rec = recipe ?: return
        val to = if (rec.rating == n.toDouble()) 0 else n
        r = rec.with("rating" to JsonPrimitive(to))
        scope.launch { runCatching { store.api.call("PUT", "/recipes/$id/rating", buildJsonObject { put("rating", to) }) }.onFailure { store.oops(it) } }
    }
    fun timer(step: Int, tok: Token) {
        val rec = recipe ?: return
        val t = app.timers.find(id, step, tok.v)
        if (t != null) {
            if (t.done(now)) app.timers.remove(t.id) else app.timers.toggle(t.id)
        } else {
            ask()
            app.timers.start(tok.v, id, rec.title, step, tok.seconds)
        }
    }

    if (missing) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("This recipe isn’t here", style = Type.title, color = c.ink)
            Text("It may have been deleted.", style = Type.body, color = c.ink2)
            Spacer(Modifier.height(16.dp))
            PrimaryButton("Back to recipes") { nav.back() }
        }
        return
    }

    val stepsDone = v?.steps?.count { !it.h && it.n > 0 && it.i in cook.steps } ?: 0
    val stepTotal = v?.stepTotal ?: 0
    val canBake = v?.baker != null
    val showBaker = baker == true && canBake
    val list = rememberLazyListState()
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
    // The buttons float over the photo; once its bottom edge passes under them they become a solid bar,
    // so nothing scrolls by behind them.
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.getTop(density)
    val barPx = with(density) { statusTop + 52.dp.roundToPx() }
    val solid by remember {
        derivedStateOf {
            val head = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
            head == null || head.offset + head.size <= barPx
        }
    }
    val barColor by animateColorAsState(if (solid) c.paper else Color.Transparent, label = "bar")
    val barLine by animateColorAsState(if (solid) c.line else Color.Transparent, label = "barLine")

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 120.dp), modifier = Modifier.fillMaxSize()) {
            // The photo runs under the status bar; without one, the title starts below the bar.
            item(key = "head") {
                if (recipe != null && recipe.image.isNotEmpty()) {
                    Photo(recipe.image, recipe.imageColor, recipe.title, recipe.tags, Modifier.fillMaxWidth().aspectRatio(if (wide) 2.2f else 4f / 3.2f), thumb = false)
                } else Spacer(Modifier.windowInsetsPadding(WindowInsets.statusBars).height(56.dp))
            }
            if (recipe == null) {
                item { Box(Modifier.fillMaxWidth().padding(60.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = c.bay) } }
                return@LazyColumn
            }
            item(key = "intro") {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp)) {
                    Text(recipe.title, style = Type.display, color = c.ink)
                    if (recipe.description.isNotEmpty()) Text(richText(recipe.description, c.bay), style = Type.lead, color = c.ink2, modifier = Modifier.padding(top = 10.dp))
                    v?.facts?.takeIf { it.isNotEmpty() }?.let { facts ->
                        FlowRow(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (f in facts) Column {
                                Text(f[0], style = Type.tiny, color = c.ink3)
                                Text(f[1], style = Type.bodyBold, color = c.ink)
                            }
                        }
                    }
                    if (recipe.sourceUrl.isNotEmpty() || recipe.author.isNotEmpty()) {
                        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (recipe.sourceUrl.isNotEmpty()) {
                                Text("From ", style = Type.small, color = c.ink2)
                                Row(Modifier.clickable { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(recipe.sourceUrl))) }, verticalAlignment = Alignment.CenterVertically) {
                                    Text(recipe.sourceName.ifEmpty { "the original page" }, style = Type.label.copy(fontSize = 14.sp), color = c.bay)
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = c.bay, modifier = Modifier.padding(start = 3.dp).size(13.dp))
                                }
                            }
                            if (recipe.author.isNotEmpty() && recipe.author != recipe.sourceName) Text(" ${if (recipe.sourceUrl.isNotEmpty()) "by" else "By"} ${recipe.author}", style = Type.small, color = c.ink2)
                        }
                    }
                    if (recipe.tags.isNotEmpty()) FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (t in recipe.tags) Chip(t)
                    }
                    if (stepTotal > 0) {
                        Spacer(Modifier.height(20.dp))
                        PrimaryButton(
                            if (stepsDone in 1 until stepTotal) "Keep cooking · step ${minOf(stepsDone + 1, stepTotal)}" else "Start cooking",
                            icon = Icons.Rounded.Timer,
                        ) { nav.go(Screen.Cook(id, system, weigh)) }
                    }
                }
            }
            item(key = "controls") {
                Controls(
                    v, cook.scale, system, weigh, showBaker, canBake,
                    onStep = ::stepServings, onReset = { setScale(1.0) }, onSystem = { system = it }, onWeigh = { weigh = !weigh },
                    onBaker = {
                        baker = !(baker ?: false)
                        update(recipe.withExtra("baker" to JsonPrimitive(baker == true)))
                    },
                )
            }
            if (v == null) return@LazyColumn
            item(key = "ingh") {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
                    Text("Ingredients", style = Type.title, color = c.ink)
                    if (weigh && v.counts.measurable > 0) {
                        Row(
                            Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.wash).clickable { sheet = "weights" }.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Scale, null, tint = c.ink2, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.ink)) { append("${v.counts.weighed} of ${v.counts.measurable}") }
                                append(" by weight")
                                val todo = v.counts.measurable - v.counts.weighed
                                if (todo > 0) withStyle(SpanStyle(color = c.ink, fontWeight = FontWeight.SemiBold)) { append("  ·  $todo to look at") }
                            }, style = Type.small, color = c.ink2)
                        }
                    }
                    if (v.tinyWeights && prefs.raw["seen"]?.objOrNull()?.get("smallWeights") == null) {
                        Row(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).background(c.butterSoft).padding(12.dp)) {
                            Text("Amounts under a gram or two need a scale that reads to 0.01 g. Without one, the spoon measures in “As written” are the safer guide.", style = Type.small, color = c.ink, modifier = Modifier.weight(1f))
                            QuietButton("Got it") {
                                val seen = (prefs.raw["seen"]?.objOrNull() ?: kotlinx.serialization.json.JsonObject(emptyMap())).let { kotlinx.serialization.json.JsonObject(it + ("smallWeights" to JsonPrimitive(true))) }
                                scope.launch { store.setPref("seen", seen) }
                            }
                        }
                    }
                    if (v.swapped.isNotEmpty()) {
                        // What's swapped for today, each with Undo, and Change to pick again.
                        Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.wash).padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.SwapHoriz, null, tint = c.bay, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Swapped for today", style = Type.small.copy(fontWeight = FontWeight.Bold), color = c.ink, modifier = Modifier.weight(1f))
                                QuietButton("Change") { sheet = "swap" }
                            }
                            for (a in v.swapped) Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(a.summary, style = Type.small, color = c.ink2, modifier = Modifier.padding(start = 26.dp).weight(1f))
                                QuietButton("Undo") { setSwap(a.line, null) }
                            }
                        }
                    }
                    if (showBaker) v.baker?.let { b ->
                        BakerBox(b, cook.scale, onFlour = { g -> if (b.flourBase > 0) setScale(g / b.flourBase) }, onTotal = { g -> if (b.totalBase > 0) setScale(g / b.totalBase) }, onStarter = { s ->
                            update(recipe.withExtra("starter" to JsonPrimitive(s)))
                        })
                    }
                }
            }
            items(v.ingredients, key = { "i${it.i}" }) { ing ->
                IngredientRow(ing, ing.i in cook.ing, showBaker, weigh, Modifier.padding(horizontal = 20.dp)) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    save(cook.copy(ing = if (ing.i in cook.ing) cook.ing - ing.i else cook.ing + ing.i))
                }
            }
            item(key = "shopbtn") {
                FlowRow(Modifier.padding(start = 8.dp, top = 6.dp)) {
                    QuietButton("Add to shopping list", icon = Icons.AutoMirrored.Rounded.PlaylistAdd) { sheet = "shop" }
                    if (v.swaps.isNotEmpty()) QuietButton("Swap an ingredient", icon = Icons.Rounded.SwapHoriz) { sheet = "swap" }
                }
            }
            item(key = "methodh") {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 26.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Method", style = Type.title, color = c.ink)
                        Spacer(Modifier.width(12.dp))
                        if (stepsDone > 0) Text("$stepsDone of $stepTotal done", style = Type.small, color = c.ink3)
                        Spacer(Modifier.weight(1f))
                        if (stepTotal > 0) QuietButton("Step by step", icon = Icons.Rounded.Timer) { nav.go(Screen.Cook(id, system, weigh)) }
                    }
                    if (v.swapped.isNotEmpty()) Text("Ingredients and amounts written inside the steps are the original recipe’s.", style = Type.small, color = c.ink2, modifier = Modifier.padding(top = 4.dp))
                    else if (cook.scale != 1.0) Text("Amounts written inside the steps are for the original recipe.", style = Type.small, color = c.ink2, modifier = Modifier.padding(top = 4.dp))
                }
            }
            items(v.steps, key = { "s${it.i}" }) { s ->
                StepRow(s, s.i in cook.steps, id, now, timers, Modifier.padding(horizontal = 20.dp), onTimer = { tok -> timer(s.i, tok) }) {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    val next = cook.copy(steps = if (s.i in cook.steps) cook.steps - s.i else cook.steps + s.i)
                    save(next)
                    val done = v.steps.count { !it.h && it.n > 0 && it.i in next.steps }
                    if (done == stepTotal && stepTotal > 0 && s.i !in cook.steps) store.toast("Every step done. Enjoy it!", "I made this") { cooked() }
                }
            }
            if (recipe.notes.isNotBlank()) item(key = "notes") {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 26.dp)) {
                    Text("Notes", style = Type.heading, color = c.ink)
                    Spacer(Modifier.height(8.dp))
                    Text(richText(recipe.notes, c.bay), style = Type.reading, color = c.ink)
                }
            }
            v.nutrition?.let { n -> item(key = "nutrition") { NutritionPanel(n, cook.scale, Modifier.padding(horizontal = 20.dp).padding(top = 26.dp)) } }
            item(key = "log") {
                Column(Modifier.padding(horizontal = 20.dp).padding(top = 28.dp)) {
                    Divider()
                    Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlineButton("I made this", icon = Icons.Rounded.Check) { cooked() }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (recipe.cookedCount > 0) "Made ${if (recipe.cookedCount == 1) "once" else "${recipe.cookedCount} times"}, last ${timeAgo(recipe.lastCooked)}" else "Not made yet",
                            style = Type.small, color = c.ink2, modifier = Modifier.weight(1f),
                        )
                    }
                    Stars(recipe.rating, onRate = ::rate, modifier = Modifier.padding(top = 10.dp))
                    Row(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(8.dp)).clickable { nav.go(Screen.History(id)) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.History, null, tint = c.ink3, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Version ${recipe.version} · ${if (recipe.version > 1) "changed ${timeAgo(recipe.updatedAt)}" else "saved ${timeAgo(recipe.createdAt)}"}", style = Type.small, color = c.ink3)
                    }
                }
            }
        }

        // The bar over the photo: round buttons that stay readable on any picture.
        Row(
            Modifier.fillMaxWidth().background(barColor).drawBehind { drawLine(barLine, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx()) }
                .windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Round(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { nav.back() }
            Spacer(Modifier.weight(1f))
            if (recipe != null) {
                Round(if (recipe.favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, "Favorite", tint = if (recipe.favorite) c.tomato else null) { fav() }
                Round(Icons.Rounded.CalendarMonth, "Plan it") { sheet = "plan" }
                Round(Icons.Rounded.Share, "Share") { sheet = "share" }
                Round(Icons.Rounded.Edit, "Edit") { nav.go(Screen.Edit(id)) }
                Box {
                    Round(Icons.Rounded.MoreVert, "More") { menu = true }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Add to shopping list") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) }, onClick = { menu = false; sheet = "shop" })
                        if (!v?.swaps.isNullOrEmpty()) DropdownMenuItem(text = { Text("Swap an ingredient") }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) }, onClick = { menu = false; sheet = "swap" })
                        DropdownMenuItem(text = { Text("Cookbooks") }, leadingIcon = { Icon(Icons.Rounded.BookmarkAdd, null) }, onClick = { menu = false; sheet = "books" })
                        DropdownMenuItem(text = { Text("History · version ${recipe.version}") }, leadingIcon = { Icon(Icons.Rounded.History, null) }, onClick = { menu = false; nav.go(Screen.History(id)) })
                        if (cook.ing.isNotEmpty() || cook.steps.isNotEmpty() || cook.scale != 1.0 || cook.swaps.isNotEmpty()) DropdownMenuItem(text = { Text("Clear my progress") }, leadingIcon = { Icon(Icons.Rounded.RestartAlt, null) }, onClick = { menu = false; save(CookState()) })
                        DropdownMenuItem(text = { Text("Open on the web") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }, onClick = {
                            menu = false
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("${store.api.base}/r/${recipe.id}-${recipe.slug}")))
                        })
                        DropdownMenuItem(text = { Text("Delete recipe", color = c.tomato) }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = c.tomato) }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
        }
    }

    if (confirmDelete && recipe != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “${recipe.title}”?") },
        text = { Text("This can’t be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                scope.launch {
                    try {
                        store.deleteRecipe(id)
                        nav.back()
                        store.toast("Recipe deleted")
                    } catch (e: Exception) {
                        store.oops(e)
                    }
                }
            }) { Text("Delete", color = c.tomato) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )

    if (recipe != null && v != null) when (sheet) {
        "shop" -> ShopSheet(recipe, v, cook) { sheet = "" }
        "plan" -> PlanSheet(recipe.id, recipe.title, if (recipe.servings > 0) (recipe.servings * cook.scale).roundToInt() else 0) { sheet = "" }
        "books" -> BooksSheet(recipe, onChange = { r = it }) { sheet = "" }
        "share" -> ShareSheet(recipe, me?.origin ?: store.api.base, onToken = { r = recipe.with("shareToken" to JsonPrimitive(it)) }) { sheet = "" }
        "weights" -> WeightsSheet(v) { sheet = "" }
        "swap" -> SwapSheet(v.swaps, v.swapped.isNotEmpty(), onPick = { line, choice -> setSwap(line, choice) }, onReset = { save(cook.copy(swaps = emptyMap())); sheet = "" }) { sheet = "" }
    }
}

@Composable
private fun Round(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tint: Color? = null, onClick: () -> Unit) {
    val c = LocalFond.current
    Box(
        Modifier.padding(horizontal = 3.dp).size(40.dp).clip(CircleShape).background(c.surface.copy(alpha = 0.9f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = tint ?: c.ink, modifier = Modifier.size(21.dp)) }
}

@Composable
private fun Controls(
    v: RecipeView?, scale: Double, system: String, weigh: Boolean, baker: Boolean, canBake: Boolean,
    onStep: (Int) -> Unit, onReset: () -> Unit, onSystem: (String) -> Unit, onWeigh: () -> Unit, onBaker: () -> Unit,
) {
    val c = LocalFond.current
    Column(Modifier.fillMaxWidth().background(c.paper.copy(alpha = 0.97f)).padding(top = 14.dp, bottom = 10.dp)) {
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.height(40.dp).clip(RoundedCornerShape(999.dp)).background(c.surface).border(1.dp, c.line2, RoundedCornerShape(999.dp)), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { onStep(-1) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Make less", tint = c.bay, modifier = Modifier.size(18.dp)) }
                Text(v?.servingsText ?: "", style = Type.bodyBold, color = c.ink, modifier = Modifier.widthIn(min = 96.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { onStep(1) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "Make more", tint = c.bay, modifier = Modifier.size(18.dp)) }
            }
            if (scale != 1.0) Box(Modifier.padding(start = 4.dp).size(40.dp).clip(CircleShape).clickable(onClick = onReset), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.RestartAlt, "Original amounts", tint = c.ink2, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.weight(1f))
            if ((v?.counts?.measurable ?: 0) > 0) ToggleChip("Weigh", weigh, icon = Icons.Rounded.Scale, onClick = onWeigh)
            if (canBake) {
                Spacer(Modifier.width(6.dp))
                ToggleChip("%", baker, icon = Icons.Rounded.Percent, onClick = onBaker)
            }
        }
        Segmented(listOf("original" to "As written", "metric" to "Metric", "us" to "US"), system, Modifier.padding(horizontal = 20.dp).padding(top = 10.dp).fillMaxWidth(), onSystem)
        Spacer(Modifier.height(10.dp))
        Divider()
    }
}

@Composable
fun IngredientRow(ing: IngView, done: Boolean, baker: Boolean, weigh: Boolean, modifier: Modifier = Modifier, onTick: () -> Unit) {
    val c = LocalFond.current
    if (ing.h) {
        Text(ing.text, style = Type.section, color = c.ink2, modifier = modifier.padding(top = 18.dp, bottom = 4.dp))
        return
    }
    if (ing.omit) {
        // Left out today because of a swap: struck through, with why, and nothing to tick.
        Column(modifier) {
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Rounded.Block, null, tint = c.ink3, modifier = Modifier.padding(top = 1.dp).size(22.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        buildAnnotatedString {
                            if (ing.measure.isNotEmpty()) { withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(ing.measure) }; append(" ") }
                            append(ing.rest)
                        },
                        style = Type.body.copy(textDecoration = TextDecoration.LineThrough), color = c.ink3,
                    )
                    Text(ing.why, style = Type.small, color = c.bay.copy(alpha = 0.85f), modifier = Modifier.padding(top = 3.dp))
                }
            }
            Divider()
        }
        return
    }
    val ink by animateColorAsState(if (done) c.ink3 else c.ink, label = "ing")
    Column(modifier) {
        Row(Modifier.fillMaxWidth().clickable(onClick = onTick).padding(vertical = 11.dp), verticalAlignment = Alignment.Top) {
            TickCircle(done, modifier = Modifier.padding(top = 1.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
            Text(
                buildAnnotatedString {
                    if (ing.measure.isNotEmpty()) {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = if (ing.converted && !done) TextDecoration.None else null)) { append(ing.measure) }
                        append(" ")
                    }
                    append(ing.rest)
                    if (ing.also.isNotEmpty()) withStyle(SpanStyle(color = c.ink3, fontSize = 14.sp)) { append("  ${ing.also}") }
                },
                style = Type.body.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                color = ink,
            )
            if (ing.why.isNotEmpty()) Text(ing.why, style = Type.small, color = c.bay.copy(alpha = if (done) 0.5f else 0.85f), modifier = Modifier.padding(top = 3.dp))
            }
            if (weigh && ing.measurable && !ing.weighed) Text("?", style = Type.bodyBold, color = c.tomato, modifier = Modifier.padding(start = 8.dp))
            if (baker) Row(Modifier.widthIn(min = 58.dp).padding(start = 8.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                Text(ing.pct ?: "–", style = Type.label.copy(fontSize = 14.sp), color = if (ing.flour) c.bay else c.ink2)
            }
        }
        Divider()
    }
}

/** A step's text, with its timers as tappable pills inline and temperatures converted. */
@Composable
fun StepText(s: StepView, recipeId: Long, now: Long, timers: List<com.au12.fond.data.CookTimer>, style: TextStyle, color: Color, onTimer: (Token) -> Unit) {
    val c = LocalFond.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val pill = style.copy(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = style.fontSize * 0.86f)
    val inline = mutableMapOf<String, InlineTextContent>()
    val text: AnnotatedString = buildAnnotatedString {
        s.tokens.forEachIndexed { k, tok ->
            when (tok.t) {
                "timer" -> {
                    val t = timers.firstOrNull { it.recipeId == recipeId && it.step == s.i && it.label == tok.v }
                    val label = when {
                        t == null -> tok.v
                        t.done(now) -> "Done"
                        else -> clock(t.left(now))
                    }
                    val widest = listOf(tok.v, clock(tok.seconds)).map { measurer.measure(it, pill).size }.maxBy { it.width }
                    // Text, the timer glyph (as tall as the text), the gap between and the padding either side.
                    val w = with(density) { (widest.width.toDp() + pill.fontSize.toDp() + 4.dp + 16.dp + 6.dp).toSp() }
                    val h = with(density) { (widest.height.toDp() + 6.dp).toSp() }
                    val key = "t$k"
                    inline[key] = InlineTextContent(Placeholder(w, h, PlaceholderVerticalAlign.TextCenter)) {
                        val running = t != null && t.running && !t.done(now)
                        val finished = t != null && t.done(now)
                        Row(
                            Modifier.fillMaxSize().clip(RoundedCornerShape(999.dp))
                                .background(if (finished) c.tomato else if (running) c.bay else c.wash)
                                .clickable { onTimer(tok) }.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                        ) {
                            val fg = if (running || finished) c.onBay else c.bay
                            Icon(Icons.Rounded.Timer, null, tint = fg, modifier = Modifier.size(with(density) { pill.fontSize.toDp() }))
                            Spacer(Modifier.width(4.dp))
                            Text(label, style = pill, color = fg, maxLines = 1, softWrap = false)
                        }
                    }
                    appendInlineContent(key, tok.v)
                }
                "temp" -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, textDecoration = if (tok.converted) TextDecoration.Underline else null)) { append(tok.shown) }
                else -> append(tok.v)
            }
        }
    }
    Text(text, style = style, color = color, inlineContent = inline)
}

@Composable
fun StepRow(s: StepView, done: Boolean, recipeId: Long, now: Long, timers: List<com.au12.fond.data.CookTimer>, modifier: Modifier = Modifier, onTimer: (Token) -> Unit, onTick: () -> Unit) {
    val c = LocalFond.current
    if (s.h) {
        Text(s.text, style = Type.section, color = c.ink2, modifier = modifier.padding(top = 20.dp, bottom = 2.dp))
        return
    }
    if (s.n == 0) return
    val ink by animateColorAsState(if (done) c.ink3 else c.ink, label = "step")
    Row(modifier.fillMaxWidth().clickable(onClick = onTick).padding(vertical = 12.dp)) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(if (done) c.bay else c.wash), contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Rounded.Check, "Done", tint = c.onBay, modifier = Modifier.size(18.dp))
            else Text("${s.n}", style = Type.heading.copy(fontSize = 16.sp), color = c.bay)
        }
        Spacer(Modifier.width(14.dp))
        Box(Modifier.weight(1f).padding(top = 3.dp)) { StepText(s, recipeId, now, timers, Type.reading, ink, onTimer) }
    }
}

@Composable
private fun BakerBox(b: com.au12.fond.data.BakerView, scale: Double, onFlour: (Double) -> Unit, onTotal: (Double) -> Unit, onStarter: (Int) -> Unit) {
    val c = LocalFond.current
    Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.butterSoft).padding(14.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberFigure("Flour", b.flour, "g", onFlour)
            NumberFigure("Total", b.total, "g", onTotal)
            for (f in b.figures) Column {
                Text(f[0], style = Type.tiny, color = c.ink2)
                Text(f[1], style = Type.bodyBold, color = c.ink, modifier = Modifier.heightIn(min = 32.dp).padding(top = 6.dp))
            }
            if (b.hasStarter) NumberFigure("Starter at", b.starter, "%") { onStarter(it.roundToInt()) }
        }
        if (b.gap.isNotEmpty()) Text(b.gap, style = Type.small, color = c.ink2, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun NumberFigure(label: String, value: Int, unit: String, onSet: (Double) -> Unit) {
    val c = LocalFond.current
    var text by remember(value) { mutableStateOf(value.toString()) }
    Column {
        Text(label, style = Type.tiny, color = c.ink2)
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicTextField(
                text, { text = it.filter { ch -> ch.isDigit() || ch == '.' } }, singleLine = true,
                textStyle = Type.bodyBold.copy(color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.End),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { text.toDoubleOrNull()?.takeIf { it > 0 }?.let(onSet) }),
                modifier = Modifier.padding(top = 4.dp).width(72.dp).height(32.dp).clip(RoundedCornerShape(8.dp)).background(c.surface).border(1.dp, c.line2, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 5.dp),
            )
            Text(" $unit", style = Type.bodyBold, color = c.ink)
        }
    }
}

@Composable
private fun NutritionPanel(n: com.au12.fond.data.NutritionView, scale: Double, modifier: Modifier = Modifier) {
    val c = LocalFond.current
    var whole by rememberSaveable { mutableStateOf(false) }
    val per = n.each != null && !whole
    val rows = if (per) n.each!! else n.total
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Nutrition", style = Type.heading, color = c.ink, modifier = Modifier.weight(1f))
            if (n.each != null) Segmented(listOf("serving" to "Per serving", "whole" to if (scale == 1.0) "Whole" else "All of it"), if (whole) "whole" else "serving") { whole = it == "whole" }
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(12.dp)).padding(16.dp)) {
            val kcal = rows.first { it.key == "kcal" }
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${if (n.approx) "≈ " else ""}${kcal.value}", style = Type.display.copy(fontFamily = Sans, fontWeight = FontWeight.Bold), color = c.ink)
                Spacer(Modifier.width(8.dp))
                Text(if (per) "calories a serving" else "calories", style = Type.small, color = c.ink2, modifier = Modifier.padding(bottom = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            for (x in rows.drop(1)) Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                val sub = x.key == "satfat" || x.key == "sugar" || x.key == "fiber"
                Text(x.label, style = Type.small, color = if (sub) c.ink2 else c.ink, modifier = Modifier.weight(1f).padding(start = if (sub) 14.dp else 0.dp))
                Text("${x.value} ${x.unit}", style = Type.label.copy(fontSize = 14.sp), color = c.ink)
            }
        }
        Text(n.note, style = Type.tiny, color = c.ink3, modifier = Modifier.padding(top = 8.dp))
    }
}

// ------------------------------------------------------------------ sheets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FondSheet(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalFond.current
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = c.paper) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding()) {
            Text(title, style = Type.title, color = c.ink)
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun ShopSheet(r: Recipe, v: RecipeView, cook: CookState, onClose: () -> Unit) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val pick = remember { mutableStateOf(v.ingredients.filter { !it.h && !it.omit && it.text.isNotBlank() && it.i !in cook.ing }.map { it.i }.toSet()) }
    var busy by remember { mutableStateOf(false) }
    FondSheet("Add to shopping list", onClose) {
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            for (ing in v.ingredients) {
                if (ing.h) Label(ing.text, Modifier.padding(top = 12.dp, bottom = 4.dp))
                else if (ing.text.isNotBlank() && !ing.omit) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { pick.value = if (ing.i in pick.value) pick.value - ing.i else pick.value + ing.i }.padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TickCircle(ing.i in pick.value)
                    Spacer(Modifier.width(12.dp))
                    Text(ing.shop, style = Type.body, color = c.ink)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val n = pick.value.size
        PrimaryButton("Add $n to list", Modifier.fillMaxWidth(), enabled = n > 0, busy = busy) {
            busy = true
            scope.launch {
                try {
                    val items = buildJsonArray {
                        for (ing in v.ingredients) if (!ing.h && ing.i in pick.value) add(buildJsonObject {
                            put("text", ing.shop); put("recipeId", r.id); put("recipeTitle", r.title)
                        })
                    }
                    store.api.call("POST", "/shopping", buildJsonObject { put("items", items) })
                    onClose()
                    store.toast("$n item${if (n == 1) "" else "s"} added to your shopping list", "View") { nav.tab(Screen.Shopping) }
                } catch (e: Exception) {
                    store.oops(e)
                } finally {
                    busy = false
                }
            }
        }
    }
}

val MEALS = listOf("breakfast" to "Breakfast", "lunch" to "Lunch", "dinner" to "Dinner", "snack" to "Snack")

@Composable
fun PlanSheet(recipeId: Long?, title: String, servings: Int, day: LocalDate? = null, onSaved: () -> Unit = {}, onClose: () -> Unit) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var pickDay by remember { mutableStateOf(day ?: today) }
    var meal by remember { mutableStateOf("dinner") }
    var count by remember { mutableStateOf(servings) }
    var note by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(recipeId) }
    var chosenTitle by remember { mutableStateOf(title) }
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val cards by store.cards.collectAsState()
    FondSheet(if (recipeId != null) "Plan it" else "Add to the plan", onClose) {
        if (recipeId == null) {
            if (chosen == null) {
                SearchField(query, { query = it }, "Find a recipe, or write a note below")
                val found = remember(query, cards) { if (query.isBlank()) emptyList() else cards.filter { it.title.contains(query.trim(), true) }.take(5) }
                for (card in found) Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { chosen = card.id; chosenTitle = card.title; query = "" }.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Photo(card.image, card.color, card.title, card.tags, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)), iconSize = 20.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(card.title, style = Type.body, color = c.ink)
                }
                if (found.isEmpty()) Field(note, { note = it }, "Or a note", "Leftovers, eating out…", modifier = Modifier.padding(top = 10.dp))
            } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(chosenTitle, style = Type.heading, color = c.ink, modifier = Modifier.weight(1f))
                QuietButton("Change") { chosen = null }
            }
            Spacer(Modifier.height(14.dp))
        } else {
            Text(title, style = Type.heading, color = c.ink2)
            Spacer(Modifier.height(12.dp))
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items((0 until 21).map { today.plusDays(it.toLong()) }) { d ->
                val on = d == pickDay
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(if (on) c.bay else c.surface).border(1.dp, if (on) c.bay else c.line2, RoundedCornerShape(12.dp))
                        .clickable { pickDay = d }.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(if (d == today) "Today" else d.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())), style = Type.tiny, color = if (on) c.onBay else c.ink2)
                    Text("${d.dayOfMonth}", style = Type.bodyBold, color = if (on) c.onBay else c.ink)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Segmented(MEALS, meal, Modifier.fillMaxWidth()) { meal = it }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Servings", style = Type.body, color = c.ink, modifier = Modifier.weight(1f))
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { count = max(0, count - 1) }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Remove, "Fewer", tint = c.bay) }
            Text(if (count > 0) "$count" else "—", style = Type.bodyBold, color = c.ink, modifier = Modifier.widthIn(min = 32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { count += 1 }, contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Add, "More", tint = c.bay) }
        }
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Add to the plan", Modifier.fillMaxWidth(), busy = busy, enabled = chosen != null || note.isNotBlank()) {
            busy = true
            scope.launch {
                try {
                    store.api.call("POST", "/plan", buildJsonObject {
                        put("day", pickDay.toString()); put("meal", meal); put("servings", count)
                        put("text", if (chosen != null) "" else note.trim())
                        if (chosen != null) put("recipeId", chosen!!) else put("recipeId", kotlinx.serialization.json.JsonNull)
                    })
                    onClose()
                    onSaved()
                    val label = MEALS.first { it.first == meal }.second
                    val when_ = if (pickDay == today) "today" else pickDay.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
                    store.toast("${chosenTitle.ifEmpty { note.trim() }} · $label $when_", if (recipeId != null) "View plan" else null) { nav.tab(Screen.Plan) }
                } catch (e: Exception) {
                    store.oops(e)
                } finally {
                    busy = false
                }
            }
        }
    }
}

@Composable
private fun BooksSheet(r: Recipe, onChange: (Recipe) -> Unit, onClose: () -> Unit) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val scope = rememberCoroutineScope()
    val books by store.books.collectAsState()
    var mine by remember { mutableStateOf(r.cookbooks.toSet()) }
    var name by remember { mutableStateOf("") }
    fun send(next: Set<Long>) {
        mine = next
        onChange(r.with("cookbooks" to JsonArray(next.map { JsonPrimitive(it) })))
        scope.launch {
            runCatching { store.api.call("PUT", "/recipes/${r.id}/cookbooks", buildJsonObject { put("ids", JsonArray(next.map { JsonPrimitive(it) })) }); store.loadBooks() }.onFailure { store.oops(it) }
        }
    }
    FondSheet("Cookbooks", onClose) {
        if (books.isEmpty()) Text("A cookbook is a collection you arrange yourself. A recipe can sit in as many as you like.", style = Type.body, color = c.ink2)
        for (b in books) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { send(if (b.id in mine) mine - b.id else mine + b.id) }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TickCircle(b.id in mine)
            Spacer(Modifier.width(12.dp))
            Text(b.title, style = Type.body, color = c.ink, modifier = Modifier.weight(1f))
            Text("${b.count}", style = Type.small, color = c.ink3)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Field(name, { name = it }, "New cookbook", modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            OutlineButton("Create", icon = Icons.Rounded.Add) {
                if (name.isBlank()) return@OutlineButton
                scope.launch {
                    try {
                        val b = store.api.call("POST", "/cookbooks", buildJsonObject {
                            put("title", name.trim()); put("color", "bay"); put("leather", (1..Int.MAX_VALUE).random().toLong())
                        }).objOrNull()!!
                        name = ""
                        store.loadBooks()
                        send(mine + b.long("id"))
                    } catch (e: Exception) {
                        store.oops(e)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareSheet(r: Recipe, origin: String, onToken: (String) -> Unit, onClose: () -> Unit) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(r.shareToken) }
    var busy by remember { mutableStateOf(false) }
    fun link() = "${origin.trimEnd('/')}/s/$token"
    fun send(text: String) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, r.title), null))
    fun setShared(on: Boolean, then: (() -> Unit)? = null) {
        busy = true
        scope.launch {
            try {
                token = store.api.call("PUT", "/recipes/${r.id}/share", buildJsonObject { put("on", on) }).objOrNull()?.str("shareToken") ?: ""
                onToken(token)
                then?.invoke()
            } catch (e: Exception) {
                store.oops(e)
            } finally {
                busy = false
            }
        }
    }
    FondSheet("Share", onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Public link", style = Type.bodyBold, color = c.ink)
                Text(if (token.isNotEmpty()) "Anyone with the link can read this recipe, without signing in." else "Make a link anyone can open, without an account.", style = Type.small, color = c.ink2)
            }
            Switch(token.isNotEmpty(), { setShared(it) }, enabled = !busy, colors = SwitchDefaults.colors(checkedTrackColor = c.bay, checkedThumbColor = c.onBay))
        }
        Spacer(Modifier.height(16.dp))
        PrimaryButton("Share the link", Modifier.fillMaxWidth(), icon = Icons.Rounded.Share, busy = busy) {
            if (token.isNotEmpty()) send(link()) else setShared(true) { send(link()) }
        }
        Spacer(Modifier.height(8.dp))
        OutlineButton("Share as text", Modifier.fillMaxWidth()) {
            val text = buildString {
                appendLine(r.title); appendLine()
                for (l in r.ingredients) appendLine(if (l.h) "\n${l.text}" else "• ${l.text}")
                appendLine()
                var n = 0
                for (l in r.steps) appendLine(if (l.h) "\n${l.text}" else "${++n}. ${l.text}")
                if (r.sourceUrl.isNotEmpty()) { appendLine(); appendLine(r.sourceUrl) }
            }
            send(text.trim())
        }
    }
}

/** Out of something? Each line Fond knows a swap for, with its choices. Tapping a choice swaps it for today. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SwapSheet(offers: List<SwapOffer>, anySwapped: Boolean, onPick: (String, String) -> Unit, onReset: () -> Unit, onClose: () -> Unit) {
    val c = LocalFond.current
    FondSheet("Swap an ingredient", onClose) {
        Text("Out of something? Swap it for today and Fond works out what else changes. The recipe itself stays as written.", style = Type.body, color = c.ink2)
        Spacer(Modifier.height(6.dp))
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            for (o in offers) {
                Column(Modifier.padding(vertical = 10.dp)) {
                    Text(o.line, style = Type.bodyBold, color = c.ink)
                    FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (x in o.options) ToggleChip(x.label, x.on, icon = if (x.on) Icons.Rounded.Check else null) { onPick(o.line, x.id) }
                    }
                }
                Divider()
            }
        }
        if (anySwapped) OutlineButton("Put everything back", Modifier.padding(top = 14.dp).fillMaxWidth(), icon = Icons.Rounded.RestartAlt, onClick = onReset)
    }
}

@Composable
private fun WeightsSheet(v: RecipeView, onClose: () -> Unit) {
    val c = LocalFond.current
    FondSheet("Weights", onClose) {
        Text(
            when {
                v.counts.measurable == 0 -> "Nothing in this recipe is measured by volume."
                v.counts.weighed == v.counts.measurable -> "Every measured ingredient has a weight."
                else -> "${v.counts.weighed} of ${v.counts.measurable} measured ingredients have a weight. To teach Fond the others, open the recipe on the web and tap a line marked ?."
            },
            style = Type.body, color = c.ink2,
        )
        Spacer(Modifier.height(10.dp))
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
            for (ing in v.ingredients) if (!ing.h && !ing.omit && (ing.measurable || ing.grams != null)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ing.text, style = Type.body, color = c.ink)
                        if (ing.basis.isNotEmpty()) Text(ing.basis, style = Type.tiny, color = c.ink3)
                    }
                    Text(ing.gramsText.ifEmpty { "?" }, style = Type.bodyBold, color = if (ing.gramsText.isEmpty()) c.tomato else c.ink, modifier = Modifier.padding(start = 10.dp))
                }
                Divider()
            }
        }
        if (v.scale != 1.0) Text("Weights here are for the amounts you are making now (${v.scaleText}× the recipe).", style = Type.tiny, color = c.ink3, modifier = Modifier.padding(top = 8.dp))
    }
}
