package com.au12.fond.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.au12.fond.FondApp
import com.au12.fond.data.Line
import com.au12.fond.data.Recipe
import com.au12.fond.data.toJson
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

/** One editable line, with an id that stays put while lines move around. */
class EditLine(text: String, h: Boolean, val id: Long = next++) {
    var value by mutableStateOf(TextFieldValue(text))
    var h by mutableStateOf(h)

    companion object {
        private var next = 1L
    }
}

private fun lines(list: List<Line>) = mutableStateListOf<EditLine>().apply { list.forEach { add(EditLine(it.text, it.h)) } }

private fun num(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

/**
 * The recipe editor. Ingredients and steps are lists you type into like a list in a document:
 * Return starts the next line, Backspace on an empty one removes it, pasting several lines splits
 * them, the handle drags a line to a new place, and "H" turns a line into a section heading.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditScreen(id: Long, draft: Recipe?) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf(if (id > 0) store.cachedRecipe(id) else draft ?: Recipe.blank()) }
    var ready by remember { mutableStateOf(base != null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var yields by remember { mutableStateOf("") }
    var servings by remember { mutableStateOf("") }
    var prep by remember { mutableStateOf("") }
    var cookMin by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(listOf<String>()) }
    var tagDraft by remember { mutableStateOf("") }
    val ingredients = remember { mutableStateListOf<EditLine>() }
    val steps = remember { mutableStateListOf<EditLine>() }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var versionNote by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var loadedFor by remember { mutableStateOf<Recipe?>(null) }

    fun fill(r: Recipe) {
        title = r.title; description = r.description; yields = r.yields
        servings = if (r.servings > 0) fmt(r.servings) else ""
        prep = if (r.prepMin > 0) "${r.prepMin}" else ""; cookMin = if (r.cookMin > 0) "${r.cookMin}" else ""; total = if (r.totalMin > 0) "${r.totalMin}" else ""
        notes = r.notes; source = r.sourceUrl; tags = r.tags
        ingredients.clear(); ingredients.addAll(lines(r.ingredients).ifEmpty { listOf(EditLine("", false)) })
        steps.clear(); steps.addAll(lines(r.steps).ifEmpty { listOf(EditLine("", false)) })
        loadedFor = r
    }
    LaunchedEffect(id) {
        if (id > 0) runCatching { base = store.recipe(id) }.onFailure { if (base == null) store.oops(it) }
        base?.let { if (loadedFor == null) fill(it) }
        ready = base != null
    }

    fun current(): List<Line> = ingredients.map { Line(it.value.text.trim(), it.h) }.filter { it.text.isNotEmpty() }
    fun currentSteps(): List<Line> = steps.map { Line(it.value.text.trim(), it.h) }.filter { it.text.isNotEmpty() }
    val r0 = loadedFor
    val linesChanged = r0 != null && (current() != r0.ingredients || currentSteps() != r0.steps)
    val changed = r0 != null && (linesChanged || title != r0.title || description != r0.description || yields != r0.yields || notes != r0.notes ||
        source != r0.sourceUrl || tags != r0.tags || photo != null || servings != (if (r0.servings > 0) fmt(r0.servings) else "") ||
        prep != (if (r0.prepMin > 0) "${r0.prepMin}" else "") || cookMin != (if (r0.cookMin > 0) "${r0.cookMin}" else "") || total != (if (r0.totalMin > 0) "${r0.totalMin}" else ""))

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) photo = uri }

    fun save() {
        val b = base ?: return
        if (title.isBlank()) {
            store.toast("Give the recipe a title")
            return
        }
        busy = true
        scope.launch {
            try {
                val extraTag = tagDraft.trim().takeIf { it.isNotEmpty() }
                val next = b.with(
                    "title" to JsonPrimitive(title.trim()), "description" to JsonPrimitive(description.trim()), "yield" to JsonPrimitive(yields.trim()),
                    "servings" to JsonPrimitive(num(servings) ?: 0.0), "prepMin" to JsonPrimitive(num(prep)?.roundToInt() ?: 0),
                    "cookMin" to JsonPrimitive(num(cookMin)?.roundToInt() ?: 0), "totalMin" to JsonPrimitive(num(total)?.roundToInt() ?: 0),
                    "notes" to JsonPrimitive(notes.trim()), "sourceUrl" to JsonPrimitive(source.trim()),
                    "tags" to JsonArray((tags + listOfNotNull(extraTag)).map { JsonPrimitive(it) }),
                    "ingredients" to current().toJson(), "steps" to currentSteps().toJson(),
                    "versionNote" to if (linesChanged && versionNote.isNotBlank()) JsonPrimitive(versionNote.trim()) else null,
                )
                var saved = store.saveRecipe(next)
                photo?.let { uri ->
                    val bytes = store.io { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                    store.api.upload("/recipes/${saved.id}/image", bytes, context.contentResolver.getType(uri) ?: "image/jpeg")
                    saved = store.recipe(saved.id)
                    runCatching { store.loadCards() }
                }
                if (id > 0) nav.back() else nav.replace(Screen.RecipePage(saved.id))
                store.toast(if (id > 0) "Saved" + if (linesChanged) " as version ${saved.version}" else "" else "Recipe saved")
            } catch (e: Exception) {
                store.oops(e)
            } finally {
                busy = false
            }
        }
    }

    BackHandler(enabled = changed) { confirmLeave = true }

    Column(Modifier.fillMaxSize().background(c.paper)) {
        Row(Modifier.windowInsetsPadding(WindowInsets.statusBars).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (changed) confirmLeave = true else nav.back() }) { Text("Cancel", color = c.ink2) }
            Text(if (id > 0) "Edit recipe" else "New recipe", style = Type.bodyBold, color = c.ink, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            TextButton(onClick = { save() }, enabled = !busy && (changed || id == 0L)) { Text(if (busy) "Saving…" else "Save", style = Type.bodyBold, color = if (changed || id == 0L) c.bay else c.ink3) }
        }
        Divider()
        if (!ready) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = c.bay) }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).background(c.sunk)
                    .clickable { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                contentAlignment = Alignment.Center,
            ) {
                val existing = base?.image.orEmpty()
                when {
                    photo != null -> AsyncImage(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    existing.isNotEmpty() -> AsyncImage(imageUrl(existing, false), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Row(Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(999.dp)).background(c.surface.copy(alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AddPhotoAlternate, null, tint = c.bay, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photo != null || existing.isNotEmpty()) "Change photo" else "Add a photo", style = Type.label, color = c.bay)
                }
            }
            Spacer(Modifier.height(16.dp))
            Plain(title, { title = it }, "Title", Type.title, capital = KeyboardCapitalization.Words)
            Plain(description, { description = it }, "A line or two about it", Type.lead.copy(color = c.ink2), single = false)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(servings, { servings = it }, "Serves", keyboard = KeyboardType.Decimal, modifier = Modifier.weight(1f))
                Field(yields, { yields = it }, "Makes", "2 loaves", modifier = Modifier.weight(1.6f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(prep, { prep = it }, "Prep min", keyboard = KeyboardType.Number, modifier = Modifier.weight(1f))
                Field(cookMin, { cookMin = it }, "Cook min", keyboard = KeyboardType.Number, modifier = Modifier.weight(1f))
                Field(total, { total = it }, "Total min", keyboard = KeyboardType.Number, modifier = Modifier.weight(1f))
            }

            Section("Ingredients", "One per line. Return starts the next; H makes a heading.")
            LineList(ingredients, numbered = false, placeholder = "2 cups flour")
            Section("Method", "One step per line.")
            LineList(steps, numbered = true, placeholder = "Describe this step")

            Section("Tags", null)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in tags) Row(Modifier.clip(RoundedCornerShape(999.dp)).background(c.wash).clickable { tags = tags - t }.padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(t, style = Type.label, color = c.ink)
                    Icon(Icons.Rounded.Close, "Remove $t", tint = c.ink3, modifier = Modifier.padding(start = 4.dp).size(14.dp))
                }
            }
            Field(tagDraft, { v ->
                if (v.endsWith(",") || v.endsWith("\n")) {
                    val t = v.trimEnd(',', '\n').trim()
                    if (t.isNotEmpty() && tags.none { it.equals(t, true) }) tags = tags + t
                    tagDraft = ""
                } else tagDraft = v
            }, "Add a tag", "Dinner, vegetarian…", modifier = Modifier.padding(top = 8.dp)) {
                val t = tagDraft.trim()
                if (t.isNotEmpty() && tags.none { it.equals(t, true) }) tags = tags + t
                tagDraft = ""
            }

            Section("Notes", null)
            Field(notes, { notes = it }, "Notes", "Tips, swaps, what you’d change", singleLine = false, minLines = 3)
            Spacer(Modifier.height(8.dp))
            Field(source, { source = it }, "Source link", "https://…", KeyboardType.Uri)
            if (id > 0 && linesChanged) {
                Section("What changed?", "Kept with this version in the recipe’s history. Optional.")
                Field(versionNote, { versionNote = it }, "Note for this version", "Less sugar, longer bake…")
            }
        }
    }

    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Discard your changes?") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; nav.back() }) { Text("Discard", color = c.tomato) } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Keep editing") } },
    )
}

private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else v.toString()

@Composable
private fun Section(title: String, hint: String?) {
    val c = LocalFond.current
    Column(Modifier.padding(top = 26.dp, bottom = 6.dp)) {
        Text(title, style = Type.title, color = c.ink)
        if (hint != null) Text(hint, style = Type.tiny, color = c.ink3, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Plain(value: String, onChange: (String) -> Unit, placeholder: String, style: androidx.compose.ui.text.TextStyle, single: Boolean = true, capital: KeyboardCapitalization = KeyboardCapitalization.Sentences) {
    val c = LocalFond.current
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (value.isEmpty()) Text(placeholder, style = style, color = c.ink3)
        BasicTextField(
            value, onChange, singleLine = single, textStyle = style.copy(color = if (style.color.value == 0UL) c.ink else style.color),
            cursorBrush = SolidColor(c.bay), keyboardOptions = KeyboardOptions(capitalization = capital), modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** A list of lines edited like an ordered list in a document. */
@Composable
private fun LineList(lines: SnapshotStateList<EditLine>, numbered: Boolean, placeholder: String) {
    val c = LocalFond.current
    val focus = remember { mutableStateMapOf<Long, FocusRequester>() }
    var want by remember { mutableStateOf<Long?>(null) }
    var focused by remember { mutableStateOf<Long?>(null) }
    val heights = remember { mutableStateMapOf<Long, Int>() }
    var dragging by remember { mutableStateOf<Long?>(null) }
    var offset by remember { mutableStateOf(0f) }
    var number = 0

    LaunchedEffect(want) {
        val id = want ?: return@LaunchedEffect
        runCatching { focus[id]?.requestFocus() }
        want = null
    }

    fun insertAfter(i: Int, texts: List<String>): Long {
        var last = 0L
        texts.forEachIndexed { k, t ->
            val l = EditLine(t, false)
            l.value = TextFieldValue(t, TextRange(t.length))
            lines.add(i + 1 + k, l)
            last = l.id
        }
        return last
    }

    Column(Modifier.fillMaxWidth()) {
        lines.forEachIndexed { i, line ->
            val n = if (line.h) 0 else ++number
            val isDragging = dragging == line.id
            val fr = focus.getOrPut(line.id) { FocusRequester() }
            Row(
                Modifier.fillMaxWidth().zIndex(if (isDragging) 1f else 0f)
                    .graphicsLayer { translationY = if (isDragging) offset else 0f }
                    .then(if (isDragging) Modifier.shadow(6.dp, RoundedCornerShape(10.dp)) else Modifier)
                    .clip(RoundedCornerShape(10.dp)).background(if (isDragging) c.surface else c.paper)
                    .onSizeChanged { heights[line.id] = it.height },
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    Icons.Rounded.DragIndicator, "Drag to move", tint = c.ink3,
                    modifier = Modifier.padding(top = 10.dp).size(24.dp).pointerInput(line.id) {
                        detectDragGestures(
                            onDragStart = { dragging = line.id; offset = 0f },
                            onDragEnd = { dragging = null; offset = 0f },
                            onDragCancel = { dragging = null; offset = 0f },
                        ) { change, drag ->
                            change.consume()
                            offset += drag.y
                            val at = lines.indexOfFirst { it.id == line.id }
                            if (offset > 0 && at < lines.lastIndex) {
                                val h = heights[lines[at + 1].id] ?: 0
                                if (offset > h / 2f) { lines.add(at + 1, lines.removeAt(at)); offset -= h }
                            } else if (offset < 0 && at > 0) {
                                val h = heights[lines[at - 1].id] ?: 0
                                if (-offset > h / 2f) { lines.add(at - 1, lines.removeAt(at)); offset += h }
                            }
                        }
                    },
                )
                if (!line.h) Text(
                    if (numbered) "$n." else "•", style = if (numbered) Type.bodyBold else Type.body, color = c.ink3,
                    modifier = Modifier.width(if (numbered) 26.dp else 16.dp).padding(top = 11.dp),
                ) else Spacer(Modifier.width(4.dp))
                Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    val style = if (line.h) Type.section.copy(color = c.ink2) else (if (numbered) Type.reading else Type.body).copy(color = c.ink)
                    if (line.value.text.isEmpty()) Text(if (line.h) "Section heading" else placeholder, style = style.copy(color = c.ink3))
                    BasicTextField(
                        line.value,
                        { v ->
                            if ('\n' in v.text) {
                                // Return (or a paste of several lines) splits into lines.
                                val parts = v.text.split('\n')
                                val before = parts.first()
                                line.value = TextFieldValue(before, TextRange(before.length))
                                val rest = parts.drop(1).map { it.trim() }.let { if (it.size > 1) it.filter { s -> s.isNotEmpty() }.ifEmpty { listOf("") } else it }
                                want = insertAfter(i, rest)
                            } else line.value = v
                        },
                        textStyle = style, cursorBrush = SolidColor(c.bay),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().focusRequester(fr)
                            .onFocusChanged { if (it.isFocused) focused = line.id else if (focused == line.id) focused = null }
                            .onPreviewKeyEvent { e ->
                                if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && line.value.text.isEmpty() && lines.size > 1) {
                                    val at = lines.indexOfFirst { it.id == line.id }
                                    lines.removeAt(at)
                                    want = lines.getOrNull((at - 1).coerceAtLeast(0))?.id
                                    true
                                } else false
                            },
                    )
                }
                if (focused == line.id) {
                    Box(
                        Modifier.padding(top = 6.dp).size(32.dp).clip(CircleShape).background(if (line.h) c.bay else c.sunk).clickable { line.h = !line.h },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Title, "Heading", tint = if (line.h) c.onBay else c.ink2, modifier = Modifier.size(18.dp)) }
                    Box(
                        Modifier.padding(top = 6.dp, start = 4.dp).size(32.dp).clip(CircleShape).clickable {
                            val at = lines.indexOfFirst { it.id == line.id }
                            if (lines.size > 1) lines.removeAt(at) else line.value = TextFieldValue("")
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Close, "Remove line", tint = c.ink3, modifier = Modifier.size(18.dp)) }
                }
            }
            Divider(Modifier.padding(start = 28.dp))
        }
        QuietButton(if (numbered) "Add a step" else "Add an ingredient", Modifier.padding(top = 4.dp)) {
            val l = EditLine("", false)
            lines.add(l)
            want = l.id
        }
    }
}
