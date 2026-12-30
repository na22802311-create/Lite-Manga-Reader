package com.litemanga.reader

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.litemanga.reader.models.ThemeMode
import com.litemanga.reader.reader.KeyRouter
import com.litemanga.reader.reader.ReaderScreen
import com.litemanga.reader.ui.AppViewModel
import com.litemanga.reader.ui.screens.MainScaffold
import com.litemanga.reader.ui.theme.LiteTheme
import kotlinx.coroutines.flow.receiveAsFlow

class MainActivity : AppCompatActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handle(intent)
        setContent {
            val prefs by vm.prefs.collectAsStateWithLifecycle()
            val p = prefs ?: return@setContent // wait for the first DataStore read
            val dark = when (p.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            LiteTheme(dark) {
                val nav = rememberNavController()
                LaunchedEffect(Unit) { vm.openRequests.receiveAsFlow().collect { nav.navigate("reader/$it?page=-1") } }
                NavHost(nav, "main") {
                    composable("main") {
                        MainScaffold(vm, onOpen = { id, page -> nav.navigate("reader/$id?page=$page") })
                    }
                    composable(
                        "reader/{id}?page={page}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.LongType },
                            navArgument("page") { type = NavType.IntType; defaultValue = -1 },
                        ),
                    ) {
                        ReaderScreen(
                            onBack = { nav.popBackStack() },
                            // replace the current chapter so Back returns to the list, not the previous chapter
                            onChapter = { id, page ->
                                nav.navigate("reader/$id?page=$page") {
                                    popUpTo("reader/{id}?page={page}") { inclusive = true }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    // Volume keys only reach the reader while it has registered a handler; everywhere else (and with Keybind OFF)
    // they fall through to the system and change the volume as usual.
    override fun dispatchKeyEvent(event: KeyEvent): Boolean = KeyRouter.dispatch(event) || super.dispatchKeyEvent(event)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        if (i?.action == Intent.ACTION_VIEW) i.data?.let(vm::openExternal)
    }
}
