package com.au12.fond.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.au12.fond.FondApp
import com.au12.fond.R
import com.au12.fond.data.ApiException
import com.au12.fond.data.str
import kotlinx.coroutines.launch

@Composable
fun SignInScreen() {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(if (store.session.server.isEmpty()) 0 else 1) }
    var server by rememberSaveable { mutableStateOf(store.session.server) }
    var username by rememberSaveable { mutableStateOf(store.session.username) }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var ticket by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current

    // Signed in: put the keyboard away before the library appears, so it doesn't sit over it.
    suspend fun done(out: kotlinx.serialization.json.JsonObject) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            focus.clearFocus()
            keyboard?.hide()
        }
        store.signedIn(server, out)
    }

    fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = ""
        scope.launch {
            try {
                block()
            } catch (e: ApiException) {
                error = e.message ?: "That didn’t work"
            } catch (e: Exception) {
                error = e.message ?: "That didn’t work"
            } finally {
                busy = false
            }
        }
    }

    fun connect() = run {
        server = store.api.probe(server)
        store.session.server = server
        step = 1
    }

    fun signIn() = run {
        store.session.server = server
        val out = store.api.signIn(username.trim(), password)
        if (out["twoFactor"] != null) {
            ticket = out.str("ticket")
            step = 2
        } else done(out)
    }

    fun sendCode() = run {
        done(store.api.signInCode(ticket, code.trim()))
    }

    Box(Modifier.fillMaxSize().background(c.paper).safeDrawingPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(84.dp).clip(RoundedCornerShape(22.dp)).background(c.bay), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(120.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text("Fond", style = Type.display, color = c.ink)
            Spacer(Modifier.height(6.dp))
            AnimatedContent(step, label = "signin") { s ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (s) {
                        0 -> {
                            Text("Your recipes, from your own Fond server.", style = Type.lead, color = c.ink2, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            Field(server, { server = it }, "Server address", "https://fond.example.com", KeyboardType.Uri, ImeAction.Go) { connect() }
                            PrimaryButton("Continue", Modifier.fillMaxWidth(), busy = busy, enabled = server.isNotBlank()) { connect() }
                        }
                        1 -> {
                            Text(server.removePrefix("https://").removePrefix("http://"), style = Type.small, color = c.ink2)
                            Spacer(Modifier.height(8.dp))
                            Field(username, { username = it }, "Username", "", KeyboardType.Email, ImeAction.Next)
                            Field(password, { password = it }, "Password", "", KeyboardType.Password, ImeAction.Go, password = true) { signIn() }
                            PrimaryButton("Sign in", Modifier.fillMaxWidth(), busy = busy, enabled = username.isNotBlank() && password.isNotEmpty()) { signIn() }
                            QuietButton("Use another server") { step = 0; error = "" }
                        }
                        else -> {
                            Text("Enter the 6-digit code from your authenticator app, or a recovery code.", style = Type.body, color = c.ink2, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(8.dp))
                            Field(code, { code = it }, "Code", "123 456", KeyboardType.Number, ImeAction.Go) { sendCode() }
                            PrimaryButton("Sign in", Modifier.fillMaxWidth(), busy = busy, enabled = code.isNotBlank()) { sendCode() }
                            QuietButton("Back") { step = 1; code = ""; error = "" }
                        }
                    }
                }
            }
            if (error.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(error, style = Type.small, color = c.tomato, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, placeholder: String = "",
    keyboard: KeyboardType = KeyboardType.Text, ime: ImeAction = ImeAction.Done, password: Boolean = false,
    modifier: Modifier = Modifier, singleLine: Boolean = true, minLines: Int = 1, onDone: (() -> Unit)? = null,
) {
    val c = LocalFond.current
    androidx.compose.material3.OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) ({ Text(placeholder, color = c.ink3) }) else null,
        singleLine = singleLine, minLines = minLines,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime, autoCorrectEnabled = !password && keyboard == KeyboardType.Text),
        keyboardActions = KeyboardActions(onAny = { onDone?.invoke() }),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = RoundedCornerShape(12.dp),
        textStyle = Type.body.copy(color = c.ink),
        modifier = modifier.fillMaxWidth(),
    )
}
