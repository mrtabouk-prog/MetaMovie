@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.metamovie.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private data class HomeData(val trending: List<Title>, val series: List<Title>, val top: List<Title>)

@Composable
fun HomeScreen(open: (Title) -> Unit) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)))
                Spacer(Modifier.width(10.dp))
                Text("متامووی", fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
        }
        item {
            Loader("home", {
                HomeData(Api.list(false, 6), Api.list(true, 1), Api.list(false, 3))
            }) { data ->
                Column {
                    Hero(data.trending.take(6), open)
                    FilmStrip()
                    Shelf("تازه‌ترین فیلم‌ها", data.trending, open)
                    Shelf("سریال‌های به‌روز شده", data.series, open)
                    Shelf("بالاترین امتیاز IMDb", data.top, open)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun Hero(titles: List<Title>, open: (Title) -> Unit) {
    if (titles.isEmpty()) return
    val pager = rememberPagerState { titles.size }
    HorizontalPager(pager) { index ->
        val t = titles[index]
        Box(Modifier.fillMaxWidth().height(420.dp).clickable { open(t) }) {
            AsyncImage(t.backdrop ?: t.poster, t.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Night)))
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                Text(t.name, fontSize = 28.sp, fontWeight = FontWeight.Black, maxLines = 2)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { open(t) }) { Text("تماشا") }
            }
        }
    }
}

@Composable
private fun Shelf(label: String, titles: List<Title>, open: (Title) -> Unit) {
    Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 20.dp, 16.dp, 10.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(titles) { Poster(it, Modifier.width(120.dp), open) }
    }
}

private val sorts = listOf(1 to "به‌روزترین", 6 to "جدیدترین", 2 to "سال ساخت", 3 to "امتیاز", 4 to "محبوب")

@Composable
fun BrowseScreen(series: Boolean, open: (Title) -> Unit) {
    var sort by remember { mutableIntStateOf(1) }
    var dubbed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(dubbed, { dubbed = !dubbed }, { Text("دوبله و ایرانی") }) }
            items(sorts) { (value, label) -> FilterChip(sort == value, { sort = value }, { Text(label) }) }
        }
        key(series, sort, dubbed) { PagedGrid(series, sort, "", dubbed, open) }
    }
}

@Composable
fun SearchScreen(open: (Title) -> Unit) {
    var text by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var series by remember { mutableStateOf(false) }
    LaunchedEffect(text) {
        delay(500)
        query = text.trim()
    }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            text, { text = it }, Modifier.fillMaxWidth().padding(12.dp),
            placeholder = { Text("نام فارسی فیلم یا سریال") }, singleLine = true
        )
        Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!series, { series = false }, { Text("فیلم") })
            FilterChip(series, { series = true }, { Text("سریال") })
        }
        if (query.length >= 2) key(series, query) { PagedGrid(series, 1, query, false, open) }
    }
}

@Composable
private fun PagedGrid(series: Boolean, sort: Int, query: String, dubbed: Boolean, open: (Title) -> Unit) {
    var results by remember { mutableStateOf(emptyList<Title>()) }
    var page by remember { mutableIntStateOf(1) }
    var attempt by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Load.Failed?>(null) }

    LaunchedEffect(page, attempt) {
        busy = true
        error = null
        try {
            val next = Api.list(series, sort, page, query, dubbed)
            val merged = (results + next).distinctBy { it.id }
            ended = merged.size == results.size
            results = merged
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = failure(e)
        }
        busy = false
    }

    LazyVerticalGrid(
        GridCells.Adaptive(108.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(results, key = { it.id }) { Poster(it, onClick = open) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val failed = error
            Box(Modifier.fillMaxWidth().padding(16.dp), Alignment.Center) {
                when {
                    busy -> CircularProgressIndicator()
                    failed != null -> ErrorBox(failed) { attempt++ }
                    results.isEmpty() -> Text("چیزی پیدا نشد")
                    !ended -> OutlinedButton(onClick = { page++ }) { Text("نمایش بیشتر") }
                }
            }
        }
    }
}
