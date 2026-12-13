package com.au12.fond.ui

import androidx.compose.runtime.mutableStateListOf
import com.au12.fond.data.Recipe

/** Where the app can be. The four tabs are roots; everything else stacks on top of one. */
sealed interface Screen {
    data object Library : Screen
    data object Plan : Screen
    data object Shopping : Screen
    data object Books : Screen
    data class RecipePage(val id: Long) : Screen
    data class Cook(val id: Long, val system: String, val weigh: Boolean) : Screen
    /** id 0 is a new recipe, started from [draft] when there is one. */
    data class Edit(val id: Long, val draft: Recipe? = null) : Screen
    data class History(val id: Long) : Screen
    data class Book(val id: Long) : Screen
    data object Settings : Screen
}

val Screen.isTab get() = this is Screen.Library || this is Screen.Plan || this is Screen.Shopping || this is Screen.Books

/** A plain back stack: tabs reset it, everything else pushes and pops. */
class Nav {
    val stack = mutableStateListOf<Screen>(Screen.Library)
    val top get() = stack.last()
    val tab get() = stack.first()
    /** The direction of the last move, for the slide. */
    var forward = true
        private set

    fun go(s: Screen) {
        forward = true
        stack.add(s)
    }

    fun replace(s: Screen) {
        forward = true
        stack[stack.lastIndex] = s
    }

    fun tab(s: Screen) {
        forward = true
        if (stack.size == 1 && stack[0] == s) return
        stack.clear()
        stack.add(s)
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        forward = false
        stack.removeAt(stack.lastIndex)
        return true
    }
}
