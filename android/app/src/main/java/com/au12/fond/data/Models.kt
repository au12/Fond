package com.au12.fond.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

val json = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    encodeDefaults = true
    coerceInputValues = true
}

/** One line of a recipe's ingredients or steps. `h` marks a heading ("For the frosting"). */
@Serializable
data class Line(val text: String, val h: Boolean = false)

fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull ?: ""
fun JsonObject.num(key: String): Double = (this[key] as? JsonPrimitive)?.doubleOrNull ?: 0.0
fun JsonObject.long(key: String): Long = (this[key] as? JsonPrimitive)?.longOrNull ?: num(key).toLong()
fun JsonObject.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false
fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
fun JsonObject.arr(key: String): JsonArray = this[key] as? JsonArray ?: JsonArray(emptyList())
fun JsonObject.with(vararg pairs: Pair<String, JsonElement?>): JsonObject = JsonObject(toMutableMap().apply {
    for ((k, v) in pairs) if (v == null) remove(k) else put(k, v)
})

private fun lines(a: JsonArray): List<Line> = a.mapNotNull { e ->
    (e as? JsonObject)?.let { Line(it.str("text"), it.bool("h")) }
}

fun List<Line>.toJson(): JsonArray = buildJsonArray {
    for (l in this@toJson) add(buildJsonObject {
        put("text", JsonPrimitive(l.text))
        if (l.h) put("h", JsonPrimitive(true))
    })
}

/**
 * A recipe, kept as the JSON the server sent. Saving sends the same object back with only the
 * edited fields changed, so whatever this app doesn't know about (the cook's corrections, roles in
 * the baker's formula, things a newer server adds) is never lost.
 */
class Recipe(val raw: JsonObject) {
    val id get() = raw.long("id")
    val slug get() = raw.str("slug")
    val title get() = raw.str("title")
    val description get() = raw.str("description")
    val image get() = raw.str("image")
    val imageColor get() = raw.str("imageColor")
    val sourceUrl get() = raw.str("sourceUrl")
    val sourceName get() = raw.str("sourceName")
    val author get() = raw.str("author")
    val yields get() = raw.str("yield")
    val servings get() = raw.num("servings")
    val prepMin get() = raw.long("prepMin").toInt()
    val cookMin get() = raw.long("cookMin").toInt()
    val totalMin get() = raw.long("totalMin").toInt()
    val ingredients get() = lines(raw.arr("ingredients"))
    val steps get() = lines(raw.arr("steps"))
    val notes get() = raw.str("notes")
    val tags get() = raw.arr("tags").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    val rating get() = raw.num("rating")
    val favorite get() = raw.bool("favorite")
    val cookedCount get() = raw.long("cookedCount").toInt()
    val lastCooked get() = raw.long("lastCooked")
    val shareToken get() = raw.str("shareToken")
    val cookbooks get() = raw.arr("cookbooks").mapNotNull { (it as? JsonPrimitive)?.longOrNull }
    val version get() = raw.long("version").toInt()
    val createdAt get() = raw.long("createdAt")
    val updatedAt get() = raw.long("updatedAt")
    val extra get() = raw.obj("extra")
    /** Whether this recipe has asked for baker's percentages to be on. */
    val baker get() = extra?.bool("baker") ?: false

    fun with(vararg pairs: Pair<String, JsonElement?>) = Recipe(raw.with(*pairs))
    fun withExtra(vararg pairs: Pair<String, JsonElement?>) = with("extra" to (extra ?: JsonObject(emptyMap())).with(*pairs))

    companion object {
        fun blank() = Recipe(buildJsonObject {
            put("title", JsonPrimitive("")); put("ingredients", JsonArray(emptyList())); put("steps", JsonArray(emptyList()))
            put("tags", JsonArray(emptyList()))
        })
    }
}

/** The compact recipe shape the library grid uses. */
@Serializable
data class Card(
    val id: Long, val slug: String = "", val title: String = "", val image: String = "", val color: String = "",
    val tags: List<String> = emptyList(), val total: Int = 0, val fav: Boolean = false, val rating: Double = 0.0,
    val cooked: Int = 0, val lastCooked: Long = 0, val source: String = "", val created: Long = 0, val updated: Long = 0,
)

@Serializable
data class CookbookEntry(val recipeId: Long, val chapter: String = "")

@Serializable
data class Cookbook(
    val id: Long, val title: String = "", val subtitle: String = "", val description: String = "", val color: String = "bay",
    val style: String = "", val chapters: List<String> = emptyList(), val leather: Long = 0, val shareToken: String = "",
    val count: Int = 0, val covers: List<String> = emptyList(), val entries: List<CookbookEntry>? = null,
)

@Serializable
data class ShopItem(
    val id: Long, val text: String, val checked: Boolean = false, val recipeId: Long? = null, val recipeTitle: String = "",
    val group: String = "", val planId: Long? = null,
)

@Serializable
data class PlanEntry(
    val id: Long, val day: String, val meal: String = "dinner", val recipeId: Long? = null, val text: String = "",
    val servings: Double = 0.0, val position: Int = 0, val shopped: Double = -1.0, val onList: Int = 0,
)

@Serializable
data class Version(
    val version: Int, val title: String = "", @SerialName("yield") val yields: String = "", val servings: Double = 0.0,
    val ingredients: List<Line> = emptyList(), val steps: List<Line> = emptyList(), val note: String = "", val user: String = "", val at: Long = 0,
)

@Serializable
data class User(val id: Long, val username: String = "", val name: String = "", val role: String = "member", val prefs: JsonObject = JsonObject(emptyMap()), val twoFactor: Boolean = false)

@Serializable
data class Features(val ai: Boolean = false)

@Serializable
data class Me(val user: User, val version: String = "", val origin: String = "", val features: Features = Features(), val token: String? = null)

/**
 * The reader's settings, kept as the server's JSON (the web app keeps print settings and one-time notes
 * in there too). Changing one sends the whole object back with just that key changed.
 */
class Prefs(val raw: JsonObject = JsonObject(emptyMap())) {
    val system get() = raw.str("system").ifEmpty { "original" }
    val weigh get() = (raw["weigh"] as? JsonPrimitive)?.booleanOrNull ?: false
    val fractions get() = (raw["fractions"] as? JsonPrimitive)?.booleanOrNull ?: true
    val temp get() = raw.str("temp").ifEmpty { "original" }
    val theme get() = raw.str("theme").ifEmpty { "auto" }
    val awake get() = (raw["awake"] as? JsonPrimitive)?.booleanOrNull ?: true
    val baker get() = (raw["baker"] as? JsonPrimitive)?.booleanOrNull ?: true
    val flour get() = raw.str("flour").ifEmpty { "spoon" }
    val nutrition get() = (raw["nutrition"] as? JsonPrimitive)?.booleanOrNull ?: true

    fun with(key: String, value: JsonElement) = Prefs(raw.with(key to value))

    /** What the shared core needs to know. */
    fun forCore(): JsonObject = buildJsonObject {
        put("system", JsonPrimitive(system)); put("weigh", JsonPrimitive(weigh)); put("fractions", JsonPrimitive(fractions))
        put("temp", JsonPrimitive(temp)); put("flour", JsonPrimitive(flour)); put("nutrition", JsonPrimitive(nutrition))
    }
}

// ------------------------------------------------------------------ what the shared core works out

@Serializable
data class Token(val t: String, val v: String = "", val seconds: Int = 0, val shown: String = "", val converted: Boolean = false)

@Serializable
data class IngView(
    val i: Int, val h: Boolean = false, val text: String = "", val measure: String = "", val rest: String = "", val also: String = "",
    val converted: Boolean = false, val tip: String = "", val measurable: Boolean = false, val weighed: Boolean = false,
    val grams: Double? = null, val gramsText: String = "", val basis: String = "", val shop: String = "", val pct: String? = null,
    val flour: Boolean = false, val role: String? = null,
    /** Today's swaps: a line to leave out, a line a swap added, a line a swap changed, and why. */
    val omit: Boolean = false, val added: Boolean = false, val changed: Boolean = false, val why: String = "",
)

@Serializable
data class StepView(
    val i: Int, val h: Boolean = false, val n: Int = 0, val text: String = "", val tokens: List<Token> = emptyList(),
    val uses: List<Int> = emptyList(), val section: String = "",
)

@Serializable
data class Counts(val measurable: Int = 0, val weighed: Int = 0, val writable: Int = 0)

@Serializable
data class BakerView(
    val flour: Int = 0, val total: Int = 0, val flourBase: Double = 0.0, val totalBase: Double = 0.0,
    val figures: List<List<String>> = emptyList(), val hasStarter: Boolean = false, val starter: Int = 100, val gap: String = "",
)

@Serializable
data class Nutrient(val key: String, val label: String, val unit: String = "", val value: String = "")

@Serializable
data class NutritionView(val approx: Boolean = false, val servings: Double = 0.0, val each: List<Nutrient>? = null, val total: List<Nutrient> = emptyList(), val note: String = "")

@Serializable
data class RecipeView(
    val scale: Double = 1.0, val system: String = "original", val weigh: Boolean = false,
    val ingredients: List<IngView> = emptyList(), val steps: List<StepView> = emptyList(), val stepTotal: Int = 0,
    val counts: Counts = Counts(), val tinyWeights: Boolean = false, val servings: Double = 0.0, val servingsText: String = "",
    val scaleText: String = "1", val yieldText: String = "", val facts: List<List<String>> = emptyList(),
    val baker: BakerView? = null, val nutrition: NutritionView? = null,
    /** The swaps on offer, line by line, and the ones in force today. */
    val swaps: List<SwapOffer> = emptyList(), val swapped: List<SwapActive> = emptyList(),
)

@Serializable
data class SwapOption(val id: String, val label: String, val summary: String = "", val on: Boolean = false)

@Serializable
data class SwapOffer(val line: String, val options: List<SwapOption> = emptyList())

@Serializable
data class SwapActive(val line: String, val summary: String = "")

@Serializable
data class ShopLine(
    val key: String, val ids: List<Long>, val amount: String = "", val name: String = "", val text: String = "",
    val checked: Boolean = false, val aisle: String = "", val from: List<String> = emptyList(), val manual: Boolean = false, val count: Int = 1,
)

@Serializable
data class Aisle(val name: String, val lines: List<ShopLine>)

@Serializable
data class ShopView(val aisles: List<Aisle> = emptyList(), val done: List<ShopLine> = emptyList(), val total: Int = 0)

@Serializable
data class IconRule(val pattern: String, val name: String)

fun JsonElement?.orNull(): JsonElement? = if (this == null || this is JsonNull) null else this
fun JsonElement.objOrNull(): JsonObject? = runCatching { jsonObject }.getOrNull()
fun JsonElement.arrOrNull(): JsonArray? = runCatching { jsonArray }.getOrNull()
fun JsonElement.strOrNull(): String? = runCatching { jsonPrimitive.contentOrNull }.getOrNull()
