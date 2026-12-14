package com.au12.fond.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.au12.fond.FondApp
import com.au12.fond.data.CookState
import com.au12.fond.data.StepView
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private sealed interface CookCard {
    data object Ready : CookCard
    data class Step(val s: StepView) : CookCard
    data object Done : CookCard
}

/**
 * Cook mode: the recipe one step at a time, in type you can read from across the counter. Each step
 * carries the ingredients it uses and its timers; swipe or tap Next to move on (which ticks the step).
 */
@Composable
fun CookScreen(id: Long, system: String, weigh: Boolean) {
    val app = FondApp.instance
    val store = app.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var r by remember { mutableStateOf(store.cachedRecipe(id)) }
    var cook by remember { mutableStateOf(app.cook.get(id)) }
    var logged by remember { mutableStateOf(false) }
    val now = rememberNow()
    val timers by app.timers.all.collectAsState()
    val ask = LocalAskNotifications.current
    KeepAwake(true)
    LaunchedEffect(id) { runCatching { r = store.recipe(id) } }
    val v = rememberView(r, cook.scale, system, weigh, cook.swaps)
    val recipe = r
    if (recipe == null || v == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = c.bay) }
        return
    }
    val cards = remember(v) { listOf<CookCard>(CookCard.Ready) + v.steps.filter { !it.h && it.n > 0 }.map { CookCard.Step(it) } + CookCard.Done }
    val start = remember(v) {
        val steps = v.steps.filter { !it.h && it.n > 0 }
        if (steps.none { it.i in cook.steps }) 0 else steps.indexOfFirst { it.i !in cook.steps }.let { if (it < 0) cards.lastIndex else it + 1 }
    }
    val pager = rememberPagerState(initialPage = start) { cards.size }
    fun save(s: CookState) {
        cook = s
        app.cook.put(id, s)
    }
    fun tickIng(i: Int) = save(cook.copy(ing = if (i in cook.ing) cook.ing - i else cook.ing + i))
    fun next() {
        val card = cards[pager.currentPage]
        if (card is CookCard.Step && card.s.i !in cook.steps) save(cook.copy(steps = cook.steps + card.s.i))
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
    }
    // Swiping past a step counts as doing it, as Next does.
    LaunchedEffect(pager.currentPage) {
        val before = cards.getOrNull(pager.currentPage - 1)
        if (before is CookCard.Step && before.s.i !in cook.steps && pager.currentPage > 0) save(cook.copy(steps = cook.steps + before.s.i))
    }
    fun timer(s: StepView, t: com.au12.fond.data.Token) {
        val running = app.timers.find(id, s.i, t.v)
        if (running != null) {
            if (running.done(now)) app.timers.remove(running.id) else app.timers.toggle(running.id)
        } else {
            ask()
            app.timers.start(t.v, id, recipe.title, s.i, t.seconds)
        }
    }

    Column(Modifier.fillMaxSize().background(c.paper).windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Rounded.Close, "Close") { nav.back() }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(recipe.title, style = Type.label, color = c.ink2, maxLines = 1)
                val card = cards[pager.currentPage]
                Text(
                    when (card) {
                        CookCard.Ready -> "Get ready"
                        is CookCard.Step -> "Step ${card.s.n} of ${v.stepTotal}"
                        CookCard.Done -> "Done"
                    },
                    style = Type.tiny, color = c.ink3,
                )
            }
            Spacer(Modifier.width(48.dp))
        }
        LinearProgressIndicator(
            progress = { pager.currentPage / (cards.size - 1).coerceAtLeast(1).toFloat() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = c.bay, trackColor = c.line, drawStopIndicator = {},
        )
        // Timers from other steps (or other recipes), so they're never out of sight.
        val others = timers.filter { t -> val card = cards[pager.currentPage]; !(card is CookCard.Step && t.recipeId == id && t.step == card.s.i) }
        if (others.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in others.take(3)) {
                val done = t.done(now)
                Row(
                    Modifier.clip(RoundedCornerShape(999.dp)).background(if (done) c.tomato else c.wash).clickable {
                        if (done) app.timers.remove(t.id)
                        else if (t.recipeId == id) cards.indexOfFirst { it is CookCard.Step && it.s.i == t.step }.takeIf { it >= 0 }?.let { scope.launch { pager.animateScrollToPage(it) } }
                    }.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Timer, null, tint = if (done) c.onBay else c.bay, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(if (done) "Done" else clock(t.left(now)), style = Type.label, color = if (done) c.onBay else c.bay)
                }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 1) { page ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth()) {
                    when (val card = cards[page]) {
                        CookCard.Ready -> {
                            Text("You’ll need", style = Type.display, color = c.ink)
                            if (cook.scale != 1.0) Text(v.servingsText, style = Type.body, color = c.ink2, modifier = Modifier.padding(top = 4.dp))
                            Spacer(Modifier.height(12.dp))
                            for (ing in v.ingredients) IngredientRow(ing, ing.i in cook.ing, false, false) { tickIng(ing.i) }
                        }
                        is CookCard.Step -> {
                            val s = card.s
                            if (s.section.isNotEmpty()) Text(s.section, style = Type.section, color = c.ink2)
                            Text("Step ${s.n}", style = Type.heading, color = c.bay, modifier = Modifier.padding(top = 4.dp))
                            Spacer(Modifier.height(10.dp))
                            StepText(s, id, now, timers, Type.reading.copy(fontSize = 25.sp, lineHeight = 37.sp), c.ink) { timer(s, it) }
                            val mine = s.tokens.filter { it.t == "timer" }
                            if (mine.isNotEmpty()) {
                                Spacer(Modifier.height(18.dp))
                                for (t in mine) BigTimer(s, t, id, now, timers, onTap = { timer(s, t) }, onAdd = { app.timers.find(id, s.i, t.v)?.let { app.timers.addMinute(it.id) } })
                            }
                            if (s.uses.isNotEmpty()) {
                                Spacer(Modifier.height(22.dp))
                                Label("For this step")
                                Spacer(Modifier.height(4.dp))
                                for (i in s.uses) v.ingredients.firstOrNull { it.i == i }?.let { ing -> IngredientRow(ing, ing.i in cook.ing, false, false) { tickIng(ing.i) } }
                            }
                        }
                        CookCard.Done -> {
                            Spacer(Modifier.height(40.dp))
                            Text("Enjoy it!", style = Type.display.copy(fontSize = 40.sp), color = c.ink, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                            Text("Every step done.", style = Type.lead, color = c.ink2, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                            Spacer(Modifier.height(28.dp))
                            PrimaryButton(if (logged) "In your cooking log" else "I made this", Modifier.fillMaxWidth(), icon = Icons.Rounded.Check, enabled = !logged) {
                                scope.launch {
                                    try {
                                        store.api.call("POST", "/recipes/$id/cooked", buildJsonObject { put("undo", false) })
                                        logged = true
                                        store.toast("Added to your cooking log")
                                        runCatching { store.loadCards() }
                                    } catch (e: Exception) {
                                        store.oops(e)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlineButton("Back to the recipe", Modifier.fillMaxWidth()) { nav.back() }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlineButton("Back", Modifier.weight(1f), icon = Icons.AutoMirrored.Rounded.ArrowBack) {
                scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) }
            }
            if (pager.currentPage < cards.lastIndex) PrimaryButton(if (pager.currentPage == 0) "Start" else "Next", Modifier.weight(1.4f), icon = Icons.AutoMirrored.Rounded.ArrowForward) { next() }
        }
    }
}

@Composable
private fun BigTimer(s: StepView, t: com.au12.fond.data.Token, id: Long, now: Long, timers: List<com.au12.fond.data.CookTimer>, onTap: () -> Unit, onAdd: () -> Unit) {
    val c = LocalFond.current
    val run = timers.firstOrNull { it.recipeId == id && it.step == s.i && it.label == t.v }
    val done = run?.done(now) == true
    Row(
        Modifier.padding(vertical = 5.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(if (done) c.tomato else if (run?.running == true) c.bay else c.wash).clickable(onClick = onTap).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (done || run?.running == true) c.onBay else c.bay
        Icon(if (run == null) Icons.Rounded.Timer else if (done) Icons.Rounded.Check else if (run.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = fg, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(if (run == null) clock(t.seconds) else if (done) "Time’s up" else clock(run.left(now)), style = Type.display.copy(fontFamily = Sans, fontSize = 30.sp), color = fg)
            Text(if (run == null) "Start a timer for ${t.v}" else if (done) "Tap to clear" else if (run.running) "Tap to pause" else "Paused · tap to go on", style = Type.small, color = fg.copy(alpha = 0.8f))
        }
        if (run != null && !done) Box(Modifier.size(44.dp).clip(CircleShape).background(c.onBay.copy(alpha = 0.15f)).clickable(onClick = onAdd), contentAlignment = Alignment.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Add, "One more minute", tint = fg, modifier = Modifier.size(16.dp)); Text("1", style = Type.label, color = fg) }
        }
    }
}
