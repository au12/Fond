package com.au12.fond

import com.au12.fond.data.Core
import com.au12.fond.data.RecipeView
import com.au12.fond.data.ShopView
import com.au12.fond.data.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The shared core (assets/core.js) running in QuickJS, as the app runs it, and decoding into the app's types. */
class CoreTest {
    private val core = Core { File("src/main/assets/core.js").readText() }

    private val bread = json.parseToJsonElement(
        """{"id":1,"title":"Country loaf","tags":["bread"],"servings":2,"yield":"2 loaves","prepMin":20,"cookMin":45,"totalMin":65,
        "ingredients":[{"text":"Dough","h":true},{"text":"4 cups all-purpose flour"},{"text":"1 1/2 cups water"},{"text":"2 teaspoons fine sea salt"},{"text":"1 teaspoon instant yeast"}],
        "steps":[{"text":"Mix the flour, water, salt and yeast."},{"text":"Bake at 450°F for 40 minutes."}]}""",
    )
    private val prefs = buildJsonObject { put("system", "original"); put("weigh", false); put("fractions", true); put("temp", "original"); put("flour", "spoon"); put("nutrition", true) }

    @Test
    fun readsAndWeighsARecipe() = runBlocking {
        val v = core.typed<RecipeView>("recipe", buildJsonObject { put("recipe", bread); put("prefs", prefs); put("system", "metric"); put("weigh", true); put("scale", 2.0) })
        assertEquals("960 g", v.ingredients[1].measure)
        assertEquals("4 loaves", v.yieldText)
        assertNotNull(v.baker)
        assertEquals("100%", v.ingredients[1].pct)
        assertTrue(v.steps[1].tokens.any { it.t == "timer" && it.seconds == 2400 })
    }

    @Test
    fun swapsSaltedButterAndTakesOutItsSalt() = runBlocking {
        val cookies = json.parseToJsonElement(
            """{"id":2,"title":"Cookies","tags":[],"servings":18,"yield":"","prepMin":0,"cookMin":0,"totalMin":0,
            "ingredients":[{"text":"1 tsp salt"},{"text":"1 cup unsalted butter"},{"text":"1 cup buttermilk"}],
            "steps":[{"text":"Stir in the buttermilk."}]}""",
        )
        val swaps = buildJsonObject { put("1 cup unsalted butter", "salted"); put("1 cup buttermilk", "soured-milk") }
        val v = core.typed<RecipeView>("recipe", buildJsonObject { put("recipe", cookies); put("prefs", prefs); put("swaps", swaps) })
        assertEquals(listOf("Salted butter for unsalted", "Milk and lemon juice for buttermilk"), v.swapped.map { it.summary })
        assertEquals("⅜ tsp", v.ingredients[0].measure)
        assertTrue(v.ingredients[0].why.startsWith("Was 1 tsp."))
        assertEquals(listOf(0, 1, 2, 1021), v.ingredients.map { it.i })
        assertTrue(v.ingredients[3].added)
        assertEquals(listOf(2, 1021), v.steps[0].uses)
    }

    @Test
    fun addsUpTheShoppingList() = runBlocking {
        val items = json.parseToJsonElement("""[{"id":1,"text":"1 cup all-purpose flour","checked":false,"recipeId":null,"recipeTitle":"A","group":""},{"id":2,"text":"200 g all-purpose flour","checked":false,"recipeId":null,"recipeTitle":"B","group":""}]""")
        val s = core.typed<ShopView>("shopping", buildJsonObject { put("items", items); put("prefs", prefs) })
        assertEquals("320 g", s.aisles.single().lines.single().amount)
    }

    @Test
    fun isQuickEnough() = runBlocking {
        core.typed<RecipeView>("recipe", buildJsonObject { put("recipe", bread); put("prefs", prefs) })
        val start = System.nanoTime()
        repeat(20) { core.typed<RecipeView>("recipe", buildJsonObject { put("recipe", bread); put("prefs", prefs); put("scale", 1.0 + it) }) }
        val ms = (System.nanoTime() - start) / 1e6 / 20
        println("recipe() takes %.1f ms in QuickJS".format(ms))
        assertTrue("recipe() took $ms ms", ms < 200)
    }
}
