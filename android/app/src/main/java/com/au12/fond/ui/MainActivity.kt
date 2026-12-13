package com.au12.fond.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.au12.fond.FondApp
import com.au12.fond.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Asks once for permission to post notifications, so a timer can ring with the screen off. */
val LocalAskNotifications = staticCompositionLocalOf<() -> Unit> { {} }

class MainActivity : ComponentActivity() {
    private val nav = Nav()
    private var openRecipe by mutableLongStateOf(0L)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        handle(intent)
        val store = FondApp.instance.store
        setContent {
            val prefs by store.prefs.collectAsState()
            val signedIn by store.signedIn.collectAsState()
            FondTheme(prefs.theme) {
                Surface(color = LocalFond.current.paper, modifier = Modifier.fillMaxSize()) {
                    if (!signedIn) SignInScreen() else {
                        LaunchedEffect(Unit) { store.refresh() }
                        LaunchedEffect(openRecipe) {
                            if (openRecipe > 0) {
                                nav.go(Screen.RecipePage(openRecipe))
                                openRecipe = 0
                            }
                        }
                        Shell(nav)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val id = intent?.getLongExtra("recipe", 0L) ?: 0L
        if (id > 0) openRecipe = id
    }
}

@Composable
fun Shell(nav: Nav) {
    val store = FondApp.instance.store
    val c = LocalFond.current
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val holder = rememberSaveableStateHolder()
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val askNotifications = remember {
        {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        store.toasts.collect { t ->
            scope.launch {
                val r = snack.showSnackbar(t.text, actionLabel = t.action, duration = if (t.action != null) SnackbarDuration.Long else SnackbarDuration.Short)
                if (r == SnackbarResult.ActionPerformed) t.run?.let { runCatching { it() }.onFailure { e -> store.oops(e) } }
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { FondApp.instance.updater.check() } }

    BackHandler(enabled = nav.stack.size > 1) { nav.back() }
    BackHandler(enabled = nav.stack.size == 1 && nav.tab != Screen.Library) { nav.tab(Screen.Library) }

    CompositionLocalProvider(LocalNav provides nav, LocalAskNotifications provides askNotifications) {
        val top = nav.top
        val showBar = top.isTab
        Scaffold(
            containerColor = c.paper,
            snackbarHost = {
                SnackbarHost(snack) { data ->
                    Snackbar(data, shape = RoundedCornerShape(14.dp), containerColor = c.ink, contentColor = c.paper, actionColor = c.butter)
                }
            },
            bottomBar = {
                AnimatedVisibility(showBar, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                    NavigationBar(containerColor = c.surface, tonalElevation = 0.dp) {
                        val items = listOf(
                            Triple(Screen.Library, "Recipes", R.drawable.food_utensils),
                            Triple(Screen.Plan, "Plan", -1),
                            Triple(Screen.Shopping, "List", -2),
                            Triple(Screen.Books, "Cookbooks", -3),
                        )
                        for ((screen, label, res) in items) {
                            NavigationBarItem(
                                selected = nav.tab == screen,
                                onClick = { nav.tab(screen) },
                                icon = {
                                    when (res) {
                                        -1 -> Icon(Icons.Rounded.CalendarMonth, null)
                                        -2 -> Icon(Icons.Rounded.ShoppingBasket, null)
                                        -3 -> Icon(Icons.AutoMirrored.Rounded.MenuBook, null)
                                        else -> Icon(painterResource(res), null, Modifier.size(24.dp))
                                    }
                                },
                                label = { Text(label, style = Type.tiny) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = c.bay, selectedTextColor = c.bay, indicatorColor = c.wash,
                                    unselectedIconColor = c.ink3, unselectedTextColor = c.ink3,
                                ),
                            )
                        }
                    }
                }
            },
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(bottom = if (showBar) pad.calculateBottomPadding() else 0.dp)) {
                AnimatedContent(
                    targetState = nav.stack.size to top,
                    transitionSpec = {
                        if (initialState.second.isTab && targetState.second.isTab) fadeIn(tween(160)) togetherWith fadeOut(tween(120))
                        else if (nav.forward) (slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(260)) { -it / 6 } + fadeOut(tween(160)))
                        else (slideInHorizontally(tween(260)) { -it / 6 } + fadeIn(tween(200))) togetherWith (slideOutHorizontally(tween(260)) { it / 3 } + fadeOut(tween(160)))
                    },
                    label = "nav",
                ) { (depth, screen) ->
                    holder.SaveableStateProvider("$depth:$screen") {
                        when (screen) {
                            Screen.Library -> LibraryScreen()
                            Screen.Plan -> PlanScreen()
                            Screen.Shopping -> ShoppingScreen()
                            Screen.Books -> BooksScreen()
                            is Screen.RecipePage -> RecipeScreen(screen.id)
                            is Screen.Cook -> CookScreen(screen.id, screen.system, screen.weigh)
                            is Screen.Edit -> EditScreen(screen.id, screen.draft)
                            is Screen.History -> HistoryScreen(screen.id)
                            is Screen.Book -> BookScreen(screen.id)
                            Screen.Settings -> SettingsScreen()
                        }
                    }
                }
                if (top !is Screen.Cook) TimerDock(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            }
        }
    }
}

/** Running timers, floating above whatever screen is open (cook mode shows them itself). */
@Composable
fun TimerDock(modifier: Modifier = Modifier) {
    val app = FondApp.instance
    val timers by app.timers.all.collectAsState()
    val nav = LocalNav.current
    val c = LocalFond.current
    if (timers.isEmpty()) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timers) {
        while (true) {
            now = System.currentTimeMillis()
            delay(250)
        }
    }
    Column(modifier.padding(horizontal = 16.dp)) {
        for (t in timers.sortedBy { it.left(now) }.take(3)) {
            val done = t.done(now)
            Row(
                Modifier.padding(top = 8.dp).shadow(8.dp, RoundedCornerShape(999.dp)).clip(RoundedCornerShape(999.dp))
                    .background(if (done) c.tomato else c.ink).clickable { nav.go(Screen.RecipePage(t.recipeId)) }
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Timer, null, tint = c.paper, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Text(if (done) "Done · ${t.label}" else clock(t.left(now)), style = Type.bodyBold, color = c.paper)
                    Text(t.recipeTitle, style = Type.tiny, color = c.paper.copy(alpha = 0.7f), maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                if (!done) IconBtn(if (t.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Pause", tint = c.paper) { app.timers.toggle(t.id) }
                IconBtn(Icons.Rounded.Close, "Stop", tint = c.paper) { app.timers.remove(t.id) }
            }
        }
    }
}
