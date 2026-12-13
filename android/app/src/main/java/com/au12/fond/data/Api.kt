package com.au12.fond.data

import android.content.Context
import android.os.Build
import com.au12.fond.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** The server said no (status and its message), or couldn't be reached (status 0). */
class ApiException(val status: Int, message: String, val data: JsonObject? = null) : IOException(message) {
    val offline get() = status == 0 || status == 502 || status == 503 || status == 504
}

/** Where the server is and who is signed in. Kept in the app's private storage, never backed up. */
class Session(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    var server: String
        get() = prefs.getString("server", "") ?: ""
        set(v) = prefs.edit().putString("server", v).apply()
    var token: String
        get() = prefs.getString("token", "") ?: ""
        set(v) = prefs.edit().putString("token", v).apply()
    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(v) = prefs.edit().putString("username", v).apply()
    val signedIn get() = server.isNotEmpty() && token.isNotEmpty()

    fun clear() = prefs.edit().remove("token").apply()
}

/**
 * The Fond API over OkHttp. Every call carries the device's token; a 401 means it was revoked
 * (Settings, API tokens, on the web) and the app goes back to the sign-in screen.
 */
class Api(private val session: Session, val http: OkHttpClient) {
    /** This install, so live updates it caused itself aren't echoed back to it. */
    val client: String = UUID.randomUUID().toString().take(10)
    var onUnauthorized: () -> Unit = {}

    val base get() = session.server.trimEnd('/')

    fun url(path: String) = base + path

    private fun request(method: String, path: String, body: okhttp3.RequestBody?): Request {
        val b = Request.Builder().url(url("/api$path")).header("X-Fond-Client", client)
            .header("User-Agent", "Fond-Android/${BuildConfig.VERSION_NAME}")
        if (session.token.isNotEmpty()) b.header("Authorization", "Bearer ${session.token}")
        return b.method(method, body).build()
    }

    suspend fun call(method: String, path: String, body: JsonElement? = null): JsonElement = withContext(Dispatchers.IO) {
        val rb = when {
            body != null -> json.encodeToString(JsonElement.serializer(), body).toRequestBody(JSON)
            method == "GET" || method == "DELETE" -> null
            else -> "{}".toRequestBody(JSON)
        }
        execute(request(method, path, rb), path)
    }

    suspend fun upload(path: String, bytes: ByteArray, mime: String, field: String = "file"): JsonElement = withContext(Dispatchers.IO) {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart(field, "photo.jpg", bytes.toRequestBody(mime.toMediaType())).build()
        execute(request("POST", path, body), path)
    }

    private fun execute(req: Request, path: String): JsonElement {
        val res = try {
            http.newCall(req).execute()
        } catch (e: IOException) {
            throw ApiException(0, "Fond can’t reach the server. Check your connection.")
        }
        res.use {
            val text = it.body.string()
            val parsed = if (text.isBlank()) JsonObject(emptyMap()) else runCatching { json.parseToJsonElement(text) }.getOrNull()
            if (!it.isSuccessful) {
                val obj = parsed?.objOrNull()
                if (it.code == 401 && !path.startsWith("/auth/")) onUnauthorized()
                val msg = obj?.str("error")?.ifEmpty { null } ?: "Request failed (${it.code})"
                throw ApiException(it.code, msg, obj)
            }
            return parsed ?: JsonObject(emptyMap())
        }
    }

    suspend inline fun <reified T> get(path: String): T = json.decodeFromJsonElement(call("GET", path))

    // ------------------------------------------------------------------ signing in

    /** Checks the address answers like a Fond server; returns the normalised address. */
    suspend fun probe(address: String): String = withContext(Dispatchers.IO) {
        var a = address.trim().trimEnd('/')
        if (!a.startsWith("http://") && !a.startsWith("https://")) a = "https://$a"
        val url = "$a/api/state".toHttpUrlOrNull() ?: throw ApiException(0, "That doesn’t look like a web address.")
        val res = try {
            http.newBuilder().callTimeout(12, TimeUnit.SECONDS).build().newCall(Request.Builder().url(url).build()).execute()
        } catch (e: IOException) {
            throw ApiException(0, "Nothing answered at $a. Check the address, and that this phone can reach it.")
        }
        res.use {
            val body = it.body.string()
            if (!it.isSuccessful || !body.contains("\"setup\"")) throw ApiException(it.code, "That address answered, but it isn’t a Fond server.")
            if (body.contains("\"setup\":true")) throw ApiException(409, "This Fond server has no accounts yet. Open it in a browser first to create the admin account.")
        }
        a
    }

    suspend fun signIn(username: String, password: String): JsonObject =
        call("POST", "/auth/login", buildJsonObject {
            put("username", JsonPrimitive(username)); put("password", JsonPrimitive(password)); put("app", JsonPrimitive(deviceName()))
        }).objOrNull() ?: JsonObject(emptyMap())

    suspend fun signInCode(ticket: String, code: String): JsonObject =
        call("POST", "/auth/code", buildJsonObject {
            put("ticket", JsonPrimitive(ticket)); put("code", JsonPrimitive(code)); put("app", JsonPrimitive(deviceName()))
        }).objOrNull() ?: JsonObject(emptyMap())

    companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        fun deviceName(): String {
            val model = Build.MODEL.orEmpty()
            val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
            return if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
        }
    }
}
