package com.au12.fond.ui

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.au12.fond.BuildConfig
import com.au12.fond.FondApp
import com.au12.fond.data.Recipe
import com.au12.fond.data.Version
import com.au12.fond.data.json
import com.au12.fond.data.objOrNull
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray

@Composable
fun TopBar(title: String, onBack: () -> Unit) {
    val c = LocalFond.current
    Row(Modifier.windowInsetsPadding(WindowInsets.statusBars).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = onBack)
        Text(title, style = Type.heading, color = c.ink)
    }
}

/** A recipe's saved versions, newest first; any one can be put back (which makes a new version). */
@Composable
fun HistoryScreen(id: Long) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var versions by remember { mutableStateOf<List<Version>?>(null) }
    var current by remember { mutableStateOf(0) }
    var open by remember { mutableStateOf<Version?>(null) }
    LaunchedEffect(id) {
        runCatching {
            val o = store.api.call("GET", "/recipes/$id/versions").objOrNull()!!
            current = (o["version"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull() ?: 0
            versions = json.decodeFromJsonElement(ListSerializer(Version.serializer()), o["versions"] as JsonArray).sortedByDescending { it.version }
        }.onFailure { store.oops(it) }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("History") { nav.back() }
        val list = versions
        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = c.bay) }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item { Text("A new version is kept each time the ingredients or steps really change.", style = Type.small, color = c.ink2, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
            items(list, key = { it.version }) { v ->
                Row(Modifier.fillMaxWidth().clickable { open = v }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(if (v.version == current) c.bay else c.wash), contentAlignment = Alignment.Center) {
                        Text("${v.version}", style = Type.bodyBold, color = if (v.version == current) c.onBay else c.bay)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(v.note.ifEmpty { if (v.version == 1) "First saved" else "Changed" }, style = Type.bodyBold, color = c.ink)
                        Text(listOf(v.user, timeAgo(v.at)).filter { it.isNotEmpty() }.joinToString(" · ") + if (v.version == current) " · current" else "", style = Type.tiny, color = c.ink3)
                    }
                }
                Divider(Modifier.padding(start = 72.dp))
            }
        }
    }
    open?.let { v ->
        FondSheet("Version ${v.version}", { open = null }) {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("Ingredients", style = Type.heading, color = c.ink)
                for (l in v.ingredients) Text(if (l.h) l.text else "• ${l.text}", style = if (l.h) Type.section else Type.body, color = c.ink, modifier = Modifier.padding(vertical = 3.dp))
                Spacer(Modifier.height(12.dp))
                Text("Method", style = Type.heading, color = c.ink)
                var n = 0
                for (l in v.steps) Text(if (l.h) l.text else "${++n}. ${l.text}", style = if (l.h) Type.section else Type.body, color = c.ink, modifier = Modifier.padding(vertical = 4.dp))
            }
            if (v.version != current) {
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Restore this version", Modifier.fillMaxWidth()) {
                    scope.launch {
                        try {
                            val saved = Recipe(store.api.call("POST", "/recipes/$id/versions/${v.version}/restore").objOrNull()!!)
                            store.write("recipe-$id", saved.raw)
                            open = null
                            nav.back()
                            store.toast("Back to version ${v.version}, saved as version ${saved.version}")
                        } catch (e: Exception) {
                            store.oops(e)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen() {
    val app = FondApp.instance
    val store = app.store
    val c = LocalFond.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by store.prefs.collectAsState()
    val me by store.me.collectAsState()
    val update by app.updater.available.collectAsState()
    var checking by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var checked by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Settings") { nav.back() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 40.dp)) {
            me?.let { m ->
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(m.user.name.ifEmpty { m.user.username }, style = Type.title, color = c.ink)
                    Text("${m.user.username} · ${store.api.base.removePrefix("https://").removePrefix("http://")}", style = Type.small, color = c.ink2)
                }
            }
            if (update != null) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.butterSoft).padding(16.dp)) {
                    Text("Fond ${update!!.version} (build ${update!!.build}) is ready", style = Type.bodyBold, color = c.ink)
                    Text("You have ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE % 1000}).", style = Type.small, color = c.ink2)
                    Spacer(Modifier.height(10.dp))
                    if (progress >= 0) LinearProgressIndicator(progress = { progress }, color = c.bay, trackColor = c.line, modifier = Modifier.fillMaxWidth())
                    else PrimaryButton("Update", icon = Icons.Rounded.SystemUpdate) {
                        progress = 0f
                        scope.launch {
                            runCatching { app.updater.install(update!!) { progress = it } }.onFailure { store.oops(it) }
                            progress = -1f
                        }
                    }
                }
            }
            Group("Measurements")
            Pick("Units", listOf("original" to "As written", "metric" to "Metric", "us" to "US"), prefs.system) { store.setPrefAsync("system", it) }
            Toggle("Weigh by default", "Show cups and spoons as grams where Fond knows the weight", prefs.weigh) { store.setPrefAsync("weigh", it) }
            Toggle("Fractions", "½ cup rather than 0.5 cup", prefs.fractions) { store.setPrefAsync("fractions", it) }
            Pick("Oven temperatures", listOf("original" to "As written", "C" to "°C", "F" to "°F"), prefs.temp) { store.setPrefAsync("temp", it) }
            Pick("A cup of flour", listOf("spoon" to "Spooned, 120 g", "dip" to "Dipped, 142 g"), prefs.flour) { store.setPrefAsync("flour", it) }
            Group("Kitchen")
            Toggle("Keep the screen on", "While a recipe is open", prefs.awake) { store.setPrefAsync("awake", it) }
            Toggle("Baker’s percentages", "Offer them on recipes with flour", prefs.baker) { store.setPrefAsync("baker", it) }
            Toggle("Nutrition", "Estimated from the ingredients", prefs.nutrition) { store.setPrefAsync("nutrition", it) }
            Group("Appearance")
            Pick("Theme", listOf("auto" to "Automatic", "light" to "Light", "dark" to "Dark"), prefs.theme) { store.setPrefAsync("theme", it) }
            Group("App")
            RowItem(onClick = {
                checking = true
                scope.launch {
                    app.updater.check(force = true)
                    checking = false
                    checked = true
                }
            }) {
                Column(Modifier.weight(1f)) {
                    Text("Check for updates", style = Type.body, color = c.ink)
                    Text(if (checking) "Checking…" else if (checked && update == null) "You have the latest: ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE % 1000})" else "Fond ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE % 1000})", style = Type.small, color = c.ink2)
                }
            }
            RowItem(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(store.api.base + "/settings"))) }) {
                Column(Modifier.weight(1f)) {
                    Text("More settings on the web", style = Type.body, color = c.ink)
                    Text("Two-step sign-in, users, imports and backups", style = Type.small, color = c.ink2)
                }
                androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = c.ink3)
            }
            RowItem(onClick = { scope.launch { store.signOut() } }) {
                androidx.compose.material3.Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = c.tomato)
                Spacer(Modifier.width(12.dp))
                Text("Sign out", style = Type.body, color = c.tomato)
            }
            Text("Server ${me?.version ?: ""}", style = Type.tiny, color = c.ink3, modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        }
    }
}

@Composable
private fun Group(title: String) {
    Label(title, Modifier.padding(start = 20.dp, top = 24.dp, bottom = 4.dp))
}

@Composable
private fun Toggle(title: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val c = LocalFond.current
    RowItem(onClick = { onChange(!on) }) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.body, color = c.ink)
            Text(hint, style = Type.small, color = c.ink2)
        }
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = c.bay, checkedThumbColor = c.onBay))
    }
}

@Composable
private fun Pick(title: String, options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    val c = LocalFond.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(title, style = Type.body, color = c.ink)
        Spacer(Modifier.height(8.dp))
        Segmented(options, value, Modifier.fillMaxWidth(), onChange)
    }
}
