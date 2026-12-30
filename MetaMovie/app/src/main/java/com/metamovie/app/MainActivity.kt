package com.metamovie.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MetaTheme { App() } }
    }
}

@Composable
private fun App() {
    var tab by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf<Title?>(null) }
    var video by remember { mutableStateOf<String?>(null) }
    val saved = rememberSaveableStateHolder()

    BackHandler(video != null || title != null || tab != 0) {
        when {
            video != null -> video = null
            title != null -> title = null
            else -> tab = 0
        }
    }

    val url = video
    val selected = title
    if (url != null) {
        PlayerScreen(url)
        return
    }
    val tabs = listOf(
        "خانه" to Icons.Filled.Home, "فیلم" to Icons.Filled.PlayArrow,
        "سریال" to Icons.Filled.List, "جست‌وجو" to Icons.Filled.Search
    )
    Scaffold(bottomBar = {
        if (selected == null) NavigationBar(containerColor = Surface1) {
            tabs.forEachIndexed { i, (label, icon) ->
                NavigationBarItem(tab == i, { tab = i }, { Icon(icon, null) }, label = { Text(label) })
            }
        }
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (selected != null) {
                DetailScreen(selected, back = { title = null }, play = { video = it })
            } else {
                val open: (Title) -> Unit = { title = it }
                saved.SaveableStateProvider(tab) {
                    when (tab) {
                        0 -> HomeScreen(open)
                        1 -> BrowseScreen(false, open)
                        2 -> BrowseScreen(true, open)
                        else -> SearchScreen(open)
                    }
                }
            }
        }
    }
}
