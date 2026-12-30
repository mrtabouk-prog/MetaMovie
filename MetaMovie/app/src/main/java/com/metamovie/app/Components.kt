package com.metamovie.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException

sealed interface Load<out T> {
    data object Busy : Load<Nothing>
    data class Done<T>(val value: T) : Load<T>
    data class Failed(val message: String, val raw: String) : Load<Nothing>
}

fun failure(e: Exception): Load.Failed =
    if (e is ApiException) Load.Failed(e.message ?: "خطا", e.raw)
    else Load.Failed("اتصال برقرار نشد. اینترنت را بررسی کنید.", e.toString())

@Composable
fun <T> Loader(key: Any, block: suspend () -> T, content: @Composable (T) -> Unit) {
    var attempt by remember { mutableIntStateOf(0) }
    var state by remember(key) { mutableStateOf<Load<T>>(Load.Busy) }
    LaunchedEffect(key, attempt) {
        state = Load.Busy
        state = try {
            Load.Done(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure(e)
        }
    }
    when (val s = state) {
        is Load.Busy -> Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
        is Load.Failed -> ErrorBox(s) { attempt++ }
        is Load.Done -> content(s.value)
    }
}

@Composable
fun ErrorBox(error: Load.Failed, retry: () -> Unit) {
    var showRaw by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(error.message, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Button(onClick = retry) { Text("تلاش دوباره") }
        if (error.raw.isNotEmpty()) {
            TextButton(onClick = { showRaw = !showRaw }) { Text("جزئیات فنی") }
            if (showRaw) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(
                        error.raw, fontSize = 11.sp, color = Mist,
                        modifier = Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())
                    )
                }
            }
        }
    }
}

/** نوار سوراخ‌دار فیلم، امضای بصری برنامه */
@Composable
fun FilmStrip(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(14.dp).background(Surface1)) {
        val w = 9.dp.toPx()
        val gap = 8.dp.toPx()
        var x = gap
        while (x < size.width) {
            drawRoundRect(Night, Offset(x, 3.dp.toPx()), Size(w, 8.dp.toPx()), CornerRadius(2.dp.toPx()))
            x += w + gap
        }
    }
}

@Composable
fun Poster(title: Title, modifier: Modifier = Modifier, onClick: (Title) -> Unit) {
    Column(modifier.clickable { onClick(title) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Surface1)) {
            AsyncImage(title.poster, title.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (title.rating.isNotEmpty() && title.rating != "0") {
                Text(
                    "★ ${title.rating}", color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                        .background(Night.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            title.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}
