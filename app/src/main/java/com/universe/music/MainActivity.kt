package com.universe.music

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import com.universe.music.ui.BottomBar
import com.universe.music.ui.SplashScreen
import com.universe.music.ui.SettingsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.universe.music.ui.AccountDrawer
import com.universe.music.ui.AppViewModel
import com.universe.music.ui.Backdrop
import com.universe.music.ui.HomeScreen
import com.universe.music.ui.LibraryScreen
import com.universe.music.ui.MiniPlayer
import com.universe.music.ui.PageScreen
import com.universe.music.ui.Page
import com.universe.music.ui.PlayerScreen
import com.universe.music.ui.RecapScreen
import com.universe.music.ui.SearchScreen
import com.universe.music.ui.Sheet
import com.universe.music.ui.Sheets
import com.universe.music.ui.Tab
import com.universe.music.ui.UniverseTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UniverseTheme { App(vm) }
        }
    }
}

@Composable
private fun App(vm: AppViewModel) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        val message = vm.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        vm.message = null
    }
    BackHandler(enabled = vm.canGoBack, onBack = vm::back)

    var splash by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        if (!splash) return@LaunchedEffect
        delay(1500)
        // Tunggu player siap, paling lama 2,5 detik lagi.
        withTimeoutOrNull(2500) { snapshotFlow { vm.player != null }.first { it } }
        splash = false
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    MiniPlayer(vm)
                    BottomBar(vm)
                }
            },
            containerColor = Color.Transparent,
            contentColor = Color.White,
            modifier = Modifier.background(Backdrop),
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                val page = vm.pages.lastOrNull()
                when {
                    page != null -> PageScreen(vm, page)
                    vm.tab == Tab.HOME -> HomeScreen(vm)
                    vm.tab == Tab.SEARCH -> SearchScreen(vm)
                    vm.tab == Tab.PROFILE -> SettingsScreen(vm, showBack = false)
                    else -> LibraryScreen(vm)
                }
            }
        }
        (vm.pages.lastOrNull() as? Page.Recap)?.let { RecapScreen(vm, it) }
        if (vm.playerOpen) PlayerScreen(vm)
        AccountDrawer(vm)
        Sheets(vm)
        if (splash) SplashScreen()
        SnackbarHost(snackbar, Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = androidx.compose.ui.unit.Dp(48f)))
    }
}
