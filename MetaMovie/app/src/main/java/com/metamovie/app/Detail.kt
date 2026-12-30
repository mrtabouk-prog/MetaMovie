@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.metamovie.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

private data class Target(val id: String, val type: String, val label: String)

private fun external(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        Toast.makeText(context, "برنامه‌ای برای باز کردن لینک نیست", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun DetailScreen(title: Title, back: () -> Unit, play: (String) -> Unit) {
    var target by remember { mutableStateOf<Target?>(null) }
    var season by remember { mutableStateOf<Int?>(null) }

    Loader(title.id, { Api.details(title) }) { details ->
        val t = details.title
        val seasons = details.episodes.map { it.season }.distinct()
        val current = season ?: seasons.firstOrNull()
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Box(Modifier.fillMaxWidth().height(380.dp)) {
                    AsyncImage(t.backdrop ?: t.poster, t.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Night)))
                    FilledTonalButton(onClick = back, modifier = Modifier.padding(12.dp)) { Text("بازگشت") }
                    Text(
                        t.name, fontSize = 28.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier.align(Alignment.BottomStart).padding(16.dp)
                    )
                }
                FilmStrip()
                Column(Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (t.year.isNotEmpty()) Text(t.year, color = Mist)
                        if (t.rating.isNotEmpty()) Text("★ ${t.rating}", color = Gold)
                    }
                    if (t.overview.isNotEmpty()) {
                        Text(t.overview, lineHeight = 26.sp, modifier = Modifier.padding(top = 12.dp))
                    }
                    if (!t.isSeries) {
                        Button(
                            onClick = { target = Target(t.id, "movie", t.name) },
                            modifier = Modifier.fillMaxWidth().padding(top = 20.dp).height(52.dp)
                        ) { Text("پخش و دانلود") }
                    } else if (details.episodes.isEmpty()) {
                        Text("قسمتی پیدا نشد", color = Mist, modifier = Modifier.padding(top = 20.dp))
                    }
                }
            }
            if (t.isSeries && seasons.isNotEmpty()) {
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(seasons) { s -> FilterChip(s == current, { season = s }, { Text("فصل $s") }) }
                    }
                }
                item {
                    val clipboard = LocalClipboardManager.current
                    val context = LocalContext.current
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(details.sample))
                            Toast.makeText(context, "کپی شد", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.padding(horizontal = 16.dp)
                    ) { Text("کپی داده‌ی قسمت‌ها (موقت)", color = Blue) }
                }
                items(details.episodes.filter { it.season == current }) { e ->
                    OutlinedButton(
                        onClick = { target = Target(e.id, "episode", "${t.name}، قسمت ${e.number}") },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("قسمت ${e.number}", color = Color.White)
                            if (e.name.isNotEmpty()) Text(e.name, color = Mist, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }

    target?.let { chosen ->
        ModalBottomSheet(onDismissRequest = { target = null }, containerColor = Surface1) {
            val context = LocalContext.current
            Text(chosen.label, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            Loader(chosen.id, { Api.links(chosen.id, chosen.type) }) { links ->
                LazyColumn(Modifier.heightIn(max = 420.dp), contentPadding = PaddingValues(16.dp)) {
                    items(links) { link ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(link.label, Modifier.weight(1f))
                            TextButton(onClick = { external(context, link.url) }) { Text("دانلود", color = Blue) }
                            Button(onClick = { target = null; play(link.url) }) { Text("پخش") }
                        }
                    }
                }
            }
        }
    }
}