package com.au12.fond.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.au12.fond.FondApp
import com.au12.fond.data.ApiException
import com.au12.fond.data.obj
import com.au12.fond.data.objOrNull
import com.au12.fond.data.str
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

/**
 * "Save to Fond" in the share sheet. Shows a small card over the app the link came from: saving,
 * then the recipe's name with Open and Done, or what went wrong.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val subject = intent?.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        setContent {
            val prefs by FondApp.instance.store.prefs.collectAsState()
            FondTheme(prefs.theme) { ShareCard(shared, subject, onOpen = ::open, onDone = ::finish) }
        }
    }

    private fun open(id: Long) {
        startActivity(Intent(this, MainActivity::class.java).putExtra("recipe", id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}

@Composable
private fun ShareCard(shared: String, subject: String, onOpen: (Long) -> Unit, onDone: () -> Unit) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("saving") }
    var message by remember { mutableStateOf("") }
    var recipe by remember { mutableStateOf<JsonObject?>(null) }
    val url = remember(shared) { Regex("""https?://\S+""").find(shared)?.value?.trimEnd('.', ',', ')', '"') }

    fun save(force: Boolean = false) {
        state = "saving"
        scope.launch {
            try {
                val out = if (url != null) store.api.call("POST", "/import/url", buildJsonObject { put("url", JsonPrimitive(url)); put("force", JsonPrimitive(force)) }).objOrNull()!!
                else store.api.call("POST", "/import/text", buildJsonObject { put("text", JsonPrimitive(listOf(subject, shared).filter { it.isNotBlank() }.joinToString("\n"))) }).objOrNull()!!
                recipe = out.obj("recipe")
                state = if (out["duplicate"] != null) "duplicate" else "saved"
                runCatching { store.loadCards() }
            } catch (e: ApiException) {
                message = e.message ?: "That didn’t work"
                state = "error"
            }
        }
    }
    LaunchedEffect(Unit) {
        if (!store.session.signedIn) {
            state = "signin"
        } else if (shared.isBlank()) {
            message = "There was nothing to save."
            state = "error"
        } else save()
    }

    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 380.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.paper).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (state) {
                "saving" -> {
                    CircularProgressIndicator(color = c.bay, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(14.dp))
                    Text("Saving to Fond…", style = Type.heading, color = c.ink)
                    if (url != null) Text(url.removePrefix("https://").removePrefix("www.").take(60), style = Type.small, color = c.ink3, maxLines = 1)
                }
                "saved", "duplicate" -> {
                    Icon(Icons.Rounded.CheckCircle, null, tint = c.bay, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(if (state == "saved") "Saved" else "Already in Fond", style = Type.tiny, color = c.ink3)
                    Text(recipe?.str("title").orEmpty(), style = Type.title, color = c.ink, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlineButton("Done", Modifier.weight(1f)) { onDone() }
                        PrimaryButton("Open", Modifier.weight(1f)) { onOpen(recipe?.str("id")?.toLongOrNull() ?: 0L) }
                    }
                    if (state == "duplicate") QuietButton("Save another copy") { save(force = true) }
                }
                "signin" -> {
                    Text("Sign in first", style = Type.title, color = c.ink)
                    Text("Open Fond and sign in to your server, then share the page again.", style = Type.body, color = c.ink2, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Open Fond", Modifier.fillMaxWidth()) { onOpen(0) }
                }
                else -> {
                    Text("Couldn’t save that", style = Type.title, color = c.ink)
                    Spacer(Modifier.height(6.dp))
                    Text(message, style = Type.body, color = c.ink2, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlineButton("Close", Modifier.weight(1f)) { onDone() }
                        PrimaryButton("Try again", Modifier.weight(1f)) { save() }
                    }
                }
            }
        }
    }
}
