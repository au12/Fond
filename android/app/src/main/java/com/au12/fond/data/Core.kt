package com.au12.fond.data

import app.cash.zipline.QuickJs
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import java.util.concurrent.Executors

/**
 * Fond's ingredient maths, from the web app's own code (mobile/core, bundled as assets/core.js), run
 * in QuickJS. QuickJS isn't thread-safe, so every call goes through one thread of its own; a call
 * takes a few milliseconds, so the screens never wait on it noticeably.
 */
class Core(private val load: () -> String) {
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "fond-core").apply { isDaemon = true } }
    private val dispatcher = thread.asCoroutineDispatcher()
    private var engine: QuickJs? = null

    private fun engine(): QuickJs = engine ?: QuickJs.create().also {
        it.evaluate(load(), "core.js")
        engine = it
    }

    /** Calls a core function by name with JSON in and JSON out (see mobile/core/index.ts). */
    suspend fun raw(name: String, input: String): String = withContext(dispatcher) { callNow(name, input) }

    /** The same, on the calling thread: only for tests and the warm-up. */
    fun callNow(name: String, input: String): String {
        val js = "FondCore.call(${JsonPrimitive(name)}, ${JsonPrimitive(input)})"
        return engine().evaluate(js, "call.js") as? String ?: """{"error":"no result"}"""
    }

    suspend fun call(name: String, input: JsonElement): JsonElement {
        val out = json.parseToJsonElement(raw(name, json.encodeToString(JsonElement.serializer(), input)))
        (out as? JsonObject)?.get("error")?.let { throw IllegalStateException("Core $name: ${it.strOrNull()}") }
        return out
    }

    suspend inline fun <reified T> typed(name: String, input: JsonElement): T = json.decodeFromJsonElement(call(name, input))

    /** Loads the engine early so the first recipe opens without the start-up cost. */
    suspend fun warm() = withContext(dispatcher) { engine(); Unit }
}
