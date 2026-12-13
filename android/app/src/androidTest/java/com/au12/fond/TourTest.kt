package com.au12.fond

import android.graphics.Bitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.au12.fond.ui.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * A tour of the app against a real Fond server with the demo recipes (scripts/seed_demo.py), run by
 * CI on an emulator: sign in, the library, a recipe (as written, then metric and weighed), cook mode,
 * the shopping list, the plan, the cookbooks and settings. Each stop is saved as a screenshot.
 *
 * The server address comes from the instrumentation argument "server" (default http://10.0.2.2:8080).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class TourTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val server = InstrumentationRegistry.getArguments().getString("server") ?: "http://10.0.2.2:8080"
    private val shots = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }

    private fun shot(name: String) {
        rule.waitForIdle()
        Thread.sleep(900)
        instrumentation.uiAutomation.takeScreenshot()?.let { bmp ->
            File(shots, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun waitFor(text: String, timeout: Long = 20_000) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), timeout)

    @Test
    fun tour() {
        try {
            walk()
        } catch (e: Throwable) {
            shot("failure")
            throw e
        }
    }

    private fun walk() {
        if (!FondApp.instance.store.session.signedIn) {
            waitFor("Server address")
            shot("0-sign-in")
            rule.onNodeWithText("Server address").performTextInput(server)
            rule.onNodeWithText("Continue").performClick()
            waitFor("Username")
            rule.onNodeWithText("Username").performTextInput("adam")
            rule.onNodeWithText("Password").performTextInput("demo-password")
            rule.onNodeWithText("Sign in").performClick()
        }
        waitFor("Country Sourdough Loaf", 40_000)
        Thread.sleep(2500) // photos
        shot("1-library")

        rule.onAllNodesWithText("Butter Chicken").onFirst().performClick()
        waitFor("Ingredients")
        Thread.sleep(1500)
        shot("2-recipe")
        rule.onNodeWithText("Metric").performClick()
        rule.onNodeWithText("Weigh").performClick()
        waitFor("by weight")
        shot("3-recipe-metric")

        rule.onNodeWithText("Start cooking").performClick()
        waitFor("You’ll need")
        shot("4-cook-ready")
        rule.onNodeWithText("Start").performClick()
        waitFor("Step 1")
        shot("5-cook-step")
        rule.onNodeWithContentDescription("Close").performClick()
        waitFor("Ingredients")
        rule.onNodeWithContentDescription("Back").performClick()

        waitFor("Recipes")
        rule.onNodeWithText("List").performClick()
        waitFor("Shopping list")
        Thread.sleep(800)
        shot("6-shopping")
        rule.onNodeWithText("Plan").performClick()
        waitFor("Meal plan")
        shot("7-plan")
        rule.onNodeWithText("Cookbooks").performClick()
        waitFor("The Bread Book")
        Thread.sleep(3000) // leather
        shot("8-cookbooks")
        rule.onNodeWithText("Recipes").performClick()
        rule.onNodeWithContentDescription("Settings").performClick()
        waitFor("Weigh by default")
        shot("9-settings")
    }
}
