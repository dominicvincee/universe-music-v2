package com.universe.music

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.universe.music.ui.Panel
import com.universe.music.ui.PlayerScreen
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

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    MiniPlayer(vm)
                    NavigationBar(containerColor = Panel) {
                        listOf(
                            Triple(Tab.HOME, Icons.Filled.Home, "Beranda"),
                            Triple(Tab.SEARCH, Icons.Filled.Search, "Cari"),
                            Triple(Tab.LIBRARY, Icons.Filled.LibraryMusic, "Koleksi"),
                        ).forEach { (tab, icon, label) ->
                            NavigationBarItem(
                                selected = vm.tab == tab,
                                onClick = { vm.selectTab(tab) },
                                icon = { Icon(icon, null) },
                                label = { Text(label) },
                            )
                        }
                        // Bukan menu: hanya membuka popup.
                        NavigationBarItem(
                            selected = false,
                            onClick = { vm.sheet = Sheet.Create },
                            icon = { Icon(Icons.Filled.Add, null) },
                            label = { Text("Buat") },
                        )
                    }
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
                    else -> LibraryScreen(vm)
                }
            }
        }
        if (vm.playerOpen) PlayerScreen(vm)
        AccountDrawer(vm)
        Sheets(vm)
        SnackbarHost(snackbar, Modifier.align(androidx.compose.ui.Alignment.TopCenter).padding(top = androidx.compose.ui.unit.Dp(48f)))
    }
}
