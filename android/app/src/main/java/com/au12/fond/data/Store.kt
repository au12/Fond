package com.au12.fond.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import java.io.File

/** A short message at the bottom of the screen, with an optional action ("Undo"). */
data class Toast(val text: String, val action: String? = null, val run: (suspend () -> Unit)? = null, val id: Long = System.nanoTime())

/**
 * The app's shared state: who is signed in, their settings, the library and the cookbooks. Screens
 * read the flows; what was last loaded is kept on disk so the app opens instantly, even offline.
 */
class Store(private val context: Context, val session: Session, val api: Api, val core: Core) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val dir = File(context.filesDir, "cache").apply { mkdirs() }

    private val _me = MutableStateFlow<Me?>(null)
    val me = _me.asStateFlow()
    private val _prefs = MutableStateFlow(Prefs())
    val prefs = _prefs.asStateFlow()
    private val _cards = MutableStateFlow<List<Card>>(emptyList())
    val cards = _cards.asStateFlow()
    private val _books = MutableStateFlow<List<Cookbook>>(emptyList())
    val books = _books.asStateFlow()
    private val _signedIn = MutableStateFlow(session.signedIn)
    val signedIn = _signedIn.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading = _loading.asStateFlow()
    private val _toasts = MutableSharedFlow<Toast>(extraBufferCapacity = 4)
    val toasts = _toasts.asSharedFlow()
    /** Topics another device changed ("shopping", "plan"), from the server's live updates. */
    private val _changes = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val changes = _changes.asSharedFlow()
    /** Food glyph rules from the core, compiled once. */
    var icons: List<Pair<Regex, String>> = emptyList()
        private set

    init {
        api.onUnauthorized = { scope.launch { signedOut() } }
        if (session.signedIn) {
            read("me")?.let { runCatching { json.decodeFromJsonElement<Me>(it) }.getOrNull() }?.let { setMe(it) }
            read("cards")?.let { runCatching { json.decodeFromJsonElement(ListSerializer(Card.serializer()), it) }.getOrNull() }?.let { _cards.value = it }
            read("books")?.let { runCatching { json.decodeFromJsonElement(ListSerializer(Cookbook.serializer()), it) }.getOrNull() }?.let { _books.value = it }
        }
        scope.launch {
            runCatching {
                core.warm()
                icons = core.typed<List<IconRule>>("iconRules", JsonObject(emptyMap())).map { Regex(it.pattern) to it.name }
            }.onFailure { Log.w(TAG, "core", it) }
        }
    }

    fun toast(text: String, action: String? = null, run: (suspend () -> Unit)? = null) {
        _toasts.tryEmit(Toast(text, action, run))
    }

    fun oops(e: Throwable) {
        Log.w(TAG, "error", e)
        toast(e.message ?: "Something went wrong")
    }

    private fun setMe(me: Me) {
        _me.value = me
        _prefs.value = Prefs(me.user.prefs)
    }

    // ------------------------------------------------------------------ disk cache

    private fun file(name: String) = File(dir, "$name.json")
    fun read(name: String): JsonElement? = runCatching { file(name).takeIf { it.exists() }?.readText()?.let { json.parseToJsonElement(it) } }.getOrNull()
    fun write(name: String, value: JsonElement) {
        scope.launch(Dispatchers.IO) { runCatching { file(name).writeText(json.encodeToString(JsonElement.serializer(), value)) } }
    }

    // ------------------------------------------------------------------ session

    suspend fun signedIn(server: String, me: JsonObject) {
        val token = me.str("token")
        // Servers before the phone apps sign in with a cookie and send no token.
        if (token.isEmpty()) throw ApiException(0, "This Fond server is too old for the app. Update it to Fond 3.4.0 or later and try again.")
        session.server = server
        session.token = token
        session.username = (me.obj("user"))?.str("username") ?: ""
        val m = json.decodeFromJsonElement<Me>(me)
        setMe(m)
        write("me", me.with("token" to null))
        _signedIn.value = true
        refresh()
    }

    suspend fun signOut() {
        runCatching { api.call("POST", "/auth/logout") }
        signedOut()
    }

    private fun signedOut() {
        session.clear()
        _signedIn.value = false
        _me.value = null
        _cards.value = emptyList()
        _books.value = emptyList()
        dir.listFiles()?.forEach { it.delete() }
        stopLive()
    }

    // ------------------------------------------------------------------ loading

    suspend fun refresh() {
        if (!session.signedIn) return
        _loading.value = true
        try {
            val me = api.call("GET", "/me")
            setMe(json.decodeFromJsonElement(me))
            write("me", me)
            loadCards()
            loadBooks()
            loadRules()
        } catch (e: ApiException) {
            if (!e.offline) oops(e)
        } finally {
            _loading.value = false
        }
    }

    suspend fun loadCards() {
        val list = api.call("GET", "/recipes")
        _cards.value = json.decodeFromJsonElement(ListSerializer(Card.serializer()), list)
        write("cards", list)
    }

    suspend fun loadBooks() {
        val list = api.call("GET", "/cookbooks")
        _books.value = json.decodeFromJsonElement(ListSerializer(Cookbook.serializer()), list)
        write("books", list)
    }

    /** The household's corrections to how ingredients are weighed, handed to the core. */
    private suspend fun loadRules() {
        runCatching {
            val rules = api.call("GET", "/food-rules")
            core.call("rules", buildJsonObject { put("rules", rules) })
            write("rules", rules)
        }
    }

    fun restoreRules() {
        scope.launch { read("rules")?.let { r -> runCatching { core.call("rules", buildJsonObject { put("rules", r) }) } } }
    }

    fun updateCard(id: Long, f: (Card) -> Card) {
        _cards.value = _cards.value.map { if (it.id == id) f(it) else it }
    }

    // ------------------------------------------------------------------ recipes

    fun cachedRecipe(id: Long): Recipe? = read("recipe-$id")?.objOrNull()?.let { Recipe(it) }

    suspend fun recipe(id: Long): Recipe {
        val r = api.call("GET", "/recipes/$id").objOrNull() ?: throw ApiException(500, "That recipe couldn’t be read")
        write("recipe-$id", r)
        return Recipe(r)
    }

    suspend fun saveRecipe(r: Recipe): Recipe {
        val out = if (r.id > 0) api.call("PUT", "/recipes/${r.id}", r.raw) else api.call("POST", "/recipes", r.raw)
        val saved = Recipe(out.objOrNull()!!)
        write("recipe-${saved.id}", saved.raw)
        scope.launch { runCatching { loadCards() } }
        return saved
    }

    suspend fun deleteRecipe(id: Long) {
        api.call("DELETE", "/recipes/$id")
        file("recipe-$id").delete()
        _cards.value = _cards.value.filter { it.id != id }
    }

    // ------------------------------------------------------------------ settings

    suspend fun setPref(key: String, value: JsonElement) {
        val next = _prefs.value.with(key, value)
        _prefs.value = next
        try {
            val me = api.call("PUT", "/me/prefs", next.raw)
            setMe(json.decodeFromJsonElement(me))
            write("me", me)
        } catch (e: ApiException) {
            oops(e)
        }
    }

    fun setPrefAsync(key: String, value: Any) {
        val v: JsonElement = when (value) {
            is Boolean -> JsonPrimitive(value)
            is Number -> JsonPrimitive(value)
            else -> JsonPrimitive(value.toString())
        }
        scope.launch { setPref(key, v) }
    }

    // ------------------------------------------------------------------ live updates

    private var live: EventSource? = null

    /** Listens for changes made on other devices while the app is open (the shopping list, the plan). */
    fun startLive() {
        if (live != null || !session.signedIn) return
        val req = Request.Builder().url(api.url("/api/events"))
            .header("Authorization", "Bearer ${session.token}").header("Accept", "text/event-stream").build()
        live = EventSources.createFactory(api.http.newBuilder().readTimeout(0, java.util.concurrent.TimeUnit.SECONDS).build())
            .newEventSource(req, object : EventSourceListener() {
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    val o = runCatching { json.parseToJsonElement(data).objOrNull() }.getOrNull() ?: return
                    if (o.str("by") == api.client) return
                    _changes.tryEmit(o.str("topic"))
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    live = null
                    // Try again shortly; the server also asks for 4 s between attempts.
                    scope.launch {
                        kotlinx.coroutines.delay(5000)
                        if (foreground) startLive()
                    }
                }
            })
    }

    fun stopLive() {
        live?.cancel()
        live = null
    }

    var foreground = false
        set(v) {
            field = v
            if (v) startLive() else stopLive()
        }

    suspend fun <T> io(block: suspend () -> T): T = withContext(Dispatchers.IO) { block() }

    companion object {
        const val TAG = "Fond"
    }
}

fun JsonArray.ids(): List<Long> = mapNotNull { (it as? JsonPrimitive)?.content?.toLongOrNull() }
