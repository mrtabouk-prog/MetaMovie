package com.metamovie.app

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.delay
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.*
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

private val Night = Color(0xFF090811)
private val Panel = Color(0xFF171422)
private val Purple = Color(0xFFB32CFF)
private val Muted = Color(0xFFAAA5B8)
private val mainHandler = Handler(Looper.getMainLooper())
private var cdnPosterBase = ""
private var cdnBackdropBase = ""
private const val API_REF = "6491064"
private fun catalogUrl(hours: Int) = "https://seeko.film/api/v1/get/getAllTitles?sort_by=created_at&age=&lang=&country=&f_type=&traffic=1&imdb=&limitbyhour=${hours.coerceIn(24, 87600)}"

data class Film(
    val id: String,
    val title: String,
    val originalTitle: String,
    val kind: String,
    val year: String,
    val genre: String,
    val description: String,
    val rating: String,
    val runtime: String,
    val posterFile: String,
    val backdropFile: String,
    val owner: String,
    val uperaId: String,
    val seriesId: String,
    val season: String,
    val episode: String,
    val dubbed: Boolean,
    val subtitle: Boolean,
    val country: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MetaMovieApp() }
    }
}

private fun imageUrl(file: String, backdrop: Boolean = false): String {
    if (file.startsWith("http")) return file
    if (file.isBlank()) return ""
    val base = if (backdrop) cdnBackdropBase else cdnPosterBase
    return if (base.isBlank()) "" else base.trimEnd('/') + "/" + file.trimStart('/')
}

private fun newTitlesUrl(hours: Int) = "https://seeko.film/api/v1/get/getNewTitles?sort_by=updated_at&age=&lang=&country=&f_type=&traffic=1&limitbyhour=" + hours + "&imdb="

private fun parseCatalog(root: JSONObject, searchQuery: String? = null): List<Film> {
    val data = root.optJSONObject("data") ?: JSONObject()
    val cdnRaw = data.opt("cdn") ?: root.opt("cdn")
    val cdnValue = cdnRaw as? JSONObject
    val cdnString = cdnRaw as? String
    cdnPosterBase = cdnValue?.optString("poster")?.takeIf { it.isNotBlank() && it != "null" }
        ?: cdnString?.takeIf { it.isNotBlank() } ?: cdnPosterBase
    cdnBackdropBase = cdnValue?.optString("backdrop")?.takeIf { it.isNotBlank() && it != "null" }
        ?: cdnPosterBase
    if (root.optString("status") != "success") throw IllegalStateException(root.optString("message", "پاسخ نامعتبر از آپرا"))
    val rows = data.optJSONObject("all_titles")?.optJSONArray("data")
        ?: data.optJSONObject("new_titles")?.optJSONArray("data")
        ?: data.optJSONObject("titles")?.optJSONArray("data")
        ?: data.optJSONArray("data")
        ?: run {
            var found: JSONArray? = null
            val keys = data.keys()
            while (keys.hasNext() && found == null) {
                val value = data.opt(keys.next())
                if (value is JSONObject) found = value.optJSONArray("data")
                if (value is JSONArray) found = value
            }
            found
        } ?: throw IllegalStateException("ساختار اطلاعات دریافتی قابل شناسایی نیست")
    val result = ArrayList<Film>()
    for (i in 0 until rows.length()) {
        val item = rows.optJSONObject(i) ?: continue
        val type = item.optString("type")
        if (type != "movie" && type != "episode") continue
        val title = item.optString("name_fa").takeIf { it.isNotBlank() && it != "null" } ?: item.optString("name")
        if (!searchQuery.isNullOrBlank()) {
            val term = searchQuery.trim()
            val searchableNames = listOf(
                title, item.optString("name"), item.optString("series_name_fa"),
                item.optString("series_name"), item.optString("parent_name_fa"),
                item.optString("parent_name")
            ).filter { it.isNotBlank() && it != "null" }
            if (searchableNames.none { it.contains(term, ignoreCase = true) || cleanSeriesTitle(it).contains(term, ignoreCase = true) }) continue
        }
        result += Film(
            id = item.optString("id"), title = title, originalTitle = item.optString("name"),
            kind = if (type == "movie") "فیلم" else "قسمت سریال",
            year = item.optString("year").takeIf { it != "0" } ?: "—",
            genre = item.optString("genre").replace(",", "، ").ifBlank { "بدون ژانر" },
            description = item.optString("overview_fa").takeIf { it.isNotBlank() && it != "null" }
                ?: item.optString("overview").ifBlank { "توضیحی برای این عنوان ثبت نشده است." },
            rating = item.opt("rate")?.toString()?.takeIf { it != "null" } ?: "—",
            runtime = item.opt("exact_runtime")?.toString()?.takeIf { it != "null" } ?: "—",
            posterFile = item.optString("poster"), backdropFile = item.optString("backdrop"),
            owner = item.optString("owner"), uperaId = item.optString("upera"),
            seriesId = item.optString("series_id"), season = item.optString("season_number"),
            episode = item.optString("episode_number"), dubbed = item.optInt("dubbed") == 1,
            subtitle = item.optInt("subbed") == 1,
            country = item.opt("country")?.let { raw -> if (raw is JSONArray) (0 until raw.length()).map { raw.optString(it) }.filter { it.isNotBlank() }.joinToString("، ") else raw.toString() }?.takeIf { it.isNotBlank() && it != "null" } ?: "نامشخص"
        )
    }
    return result
}

private fun requestCatalog(url: String, onResult: (List<Film>?, String?) -> Unit, searchQuery: String? = null) {
    thread {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"; connectTimeout = 15000; readTimeout = 60000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MetaMovie-Android/1.1")
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (code !in 200..299) throw IllegalStateException("خطای سرور: $code")
            val result = parseCatalog(JSONObject(body), searchQuery)
            mainHandler.post { onResult(result, null) }
        } catch (e: Exception) {
            mainHandler.post { onResult(null, e.message ?: "ارتباط با آپرا برقرار نشد") }
        } finally { connection?.disconnect() }
    }
}

private fun fetchCatalog(hours: Int, onResult: (List<Film>?, String?) -> Unit) =
    requestCatalog(catalogUrl(hours), onResult)

// Search the complete catalog window exposed by the Upera endpoint, not only
// the titles already cached on the device. Keep only matching rows in memory.
private fun fetchSearchCatalog(query: String, onResult: (List<Film>?, String?) -> Unit) =
    requestCatalog(catalogUrl(87600), onResult, searchQuery = query)

private fun fetchNewTitles(hours: Int, onResult: (List<Film>?, String?) -> Unit) =
    requestCatalog(newTitlesUrl(hours.coerceIn(24, 8760)), onResult)

private data class CatalogCache(val films: List<Film>, val lastSync: Long, val pageHours: Int, val catalogVersion: Int)

private fun cleanSeriesTitle(value: String): String {
    return value
        .replace(Regex("(?i)\\s*[-–—:]?\\s*(فصل\\s*\\d+\\s*)?(قسمت|اپیزود|episode|ep)\\s*[-#:]?\\s*\\d+.*$"), "")
        .replace(Regex("(?i)\\s*[-–—:]?\\s*s\\d{1,2}e\\d{1,3}.*$"), "")
        .replace(Regex("(?i)\\s*[-–—:]?\\s*season\\s*\\d+.*$"), "")
        .trim().trimEnd('-', '–', '—', ':', '|').trim()
        .ifBlank { value }
}

private fun normalizedSeriesName(film: Film): String {
    val source = film.originalTitle.takeIf { it.isNotBlank() } ?: film.title
    return cleanSeriesTitle(source).lowercase()
        .replace(Regex("[\\[\\]{}()،,:;.!?_|]+"), " ")
        .replace(Regex("\\s+"), " ").trim()
}

private fun seriesGroupKey(film: Film): String {
    val ownerKey = film.owner.ifBlank { "unknown-owner" }
    return if (film.seriesId.isNotBlank()) "id:$ownerKey:${film.seriesId}"
    else {
        val name = normalizedSeriesName(film)
        if (name.isBlank()) "episode:$ownerKey:${film.id}"
        else "name:$ownerKey:$name:${film.year}"
    }
}

private fun displayCatalog(all: List<Film>): List<Film> {
    val movies = all.filter { it.kind == "فیلم" }
    val episodes = all.filter { it.kind == "قسمت سریال" }
    val series = episodes.groupBy { seriesGroupKey(it) }.values.mapNotNull { eps ->
        val first = eps.minWithOrNull(compareBy<Film>({ it.season.toIntOrNull() ?: Int.MAX_VALUE }, { it.episode.toIntOrNull() ?: Int.MAX_VALUE })) ?: return@mapNotNull null
        first.copy(kind = "سریال", seriesId = seriesGroupKey(first), title = cleanSeriesTitle(first.title), originalTitle = cleanSeriesTitle(first.originalTitle))
    }
    return (movies + series).distinctBy { if (it.kind == "سریال") "series:${it.seriesId}" else "${it.owner}:${it.id}" }
}
private fun saveCatalogCache(context: android.content.Context, films: List<Film>, lastSync: Long, pageHours: Int = 24) {
    try {
        val rows = JSONArray()
        films.forEach { f ->
            rows.put(JSONObject().put("id",f.id).put("title",f.title).put("originalTitle",f.originalTitle)
                .put("kind",f.kind).put("year",f.year).put("genre",f.genre).put("description",f.description)
                .put("rating",f.rating).put("runtime",f.runtime).put("posterFile",f.posterFile)
                .put("backdropFile",f.backdropFile).put("owner",f.owner).put("uperaId",f.uperaId)
                .put("seriesId",f.seriesId).put("season",f.season).put("episode",f.episode)
                .put("dubbed",f.dubbed).put("subtitle",f.subtitle).put("country",f.country))
        }
        val cache = JSONObject().put("films",rows).put("posterCdn",cdnPosterBase)
            .put("backdropCdn",cdnBackdropBase).put("lastSync",lastSync).put("pageHours",pageHours).put("catalogVersion",6)
        context.openFileOutput("metamovie_catalog_cache.json", android.content.Context.MODE_PRIVATE).use {
            it.write(cache.toString().toByteArray(Charsets.UTF_8))
        }
    } catch (_: Exception) { }
}

private fun readCatalogCache(context: android.content.Context): CatalogCache? {
    return try {
        val file = context.getFileStreamPath("metamovie_catalog_cache.json")
        if (!file.exists()) return null
        val root = JSONObject(context.openFileInput("metamovie_catalog_cache.json").bufferedReader().use { it.readText() })
        cdnPosterBase = root.optString("posterCdn")
        cdnBackdropBase = root.optString("backdropCdn", cdnPosterBase).ifBlank { cdnPosterBase }
        val rows = root.optJSONArray("films") ?: return null
        val films = ArrayList<Film>()
        for (i in 0 until rows.length()) {
            val x = rows.optJSONObject(i) ?: continue
            films += Film(x.optString("id"),x.optString("title"),x.optString("originalTitle"),
                x.optString("kind"),x.optString("year"),x.optString("genre"),x.optString("description"),
                x.optString("rating"),x.optString("runtime"),x.optString("posterFile"),x.optString("backdropFile"),
                x.optString("owner"),x.optString("uperaId"),x.optString("seriesId"),x.optString("season"),
                x.optString("episode"),x.optBoolean("dubbed"),x.optBoolean("subtitle"),x.optString("country", "نامشخص"))
        }
        CatalogCache(films,root.optLong("lastSync",0L),root.optInt("pageHours",720),root.optInt("catalogVersion",0))
    } catch (_: Exception) { null }
}

private data class DownloadOption(val label: String, val url: String, val quality: String = "", val sizeBytes: Long? = null)

private data class ManagedDownload(val id: Long, val title: String, val status: Int, val downloaded: Long, val total: Long, val uri: String?)

private fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0L) return "حجم نامشخص"
    val megabytes = kotlin.math.round(bytes.toDouble() / 1000000.0).toLong()
    return "$megabytes مگابایت"
}
private fun parseApiSize(value: String): Long? {
    val normalized = value.replace(',', '.')
        .replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3').replace('۴','4')
        .replace('۵','5').replace('۶','6').replace('۷','7').replace('۸','8').replace('۹','9')
    val match = Regex("(?i)([0-9]+(?:\\.[0-9]+)?)\\s*(GB|GIB|MB|MIB|KB|KIB|B)").find(normalized) ?: return null
    val amount = match.groupValues[1].toDoubleOrNull() ?: return null
    val unit = match.groupValues[2].uppercase()
    val multiplier = when (unit) {
        "GB","GIB" -> 1000.0 * 1000.0 * 1000.0
        "MB","MIB" -> 1000.0 * 1000.0
        "KB","KIB" -> 1000.0
        else -> 1.0
    }
    return (amount * multiplier).toLong().takeIf { it > 0L }
}

private fun inspectRemoteSize(url: String): Long? {
    var c: HttpURLConnection? = null
    try {
        c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "HEAD"; connectTimeout = 5000; readTimeout = 5000
            setRequestProperty("User-Agent", "MetaMovie-Android/1.4")
        }
        c.connect()
        val headSize = c.getHeaderField("Content-Length")?.toLongOrNull()
        if (headSize != null && headSize > 0L) return headSize
    } catch (_: Exception) {
    } finally { c?.disconnect() }
    c = null
    return try {
        c = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 5000; readTimeout = 5000
            setRequestProperty("Range", "bytes=0-0")
            setRequestProperty("User-Agent", "MetaMovie-Android/1.4")
        }
        c.connect()
        val range = c.getHeaderField("Content-Range")
        range?.substringAfterLast('/')?.toLongOrNull()?.takeIf { it > 0L }
            ?: c.getHeaderField("Content-Length")?.toLongOrNull()?.takeIf { it > 1L }
    } catch (_: Exception) { null } finally { c?.disconnect() }
}

private fun readManagedDownloads(context: android.content.Context, completedOnly: Boolean = false): List<ManagedDownload> {
    val prefs = context.getSharedPreferences("metamovie_downloads", android.content.Context.MODE_PRIVATE)
    val ids = prefs.getStringSet("ids", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }
    if (ids.isEmpty()) return emptyList()
    val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
    val result = ArrayList<ManagedDownload>()
    ids.forEach { id ->
        val cursor = manager.query(android.app.DownloadManager.Query().setFilterById(id)) ?: return@forEach
        cursor.use {
            if (!it.moveToFirst()) return@use
            val status = it.getInt(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS))
            if (completedOnly && status != android.app.DownloadManager.STATUS_SUCCESSFUL) return@use
            val title = it.getString(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_TITLE)) ?: "فایل دانلودی"
            val downloaded = it.getLong(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = it.getLong(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val uri = if (status == android.app.DownloadManager.STATUS_SUCCESSFUL) manager.getUriForDownloadedFile(id)?.toString() else null
            result += ManagedDownload(id, title, status, downloaded, total, uri)
        }
    }
    return result.sortedByDescending { it.id }
}

private fun cancelManagedDownload(context: android.content.Context, id: Long) {
    val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
    manager.remove(id)
    val prefs = context.getSharedPreferences("metamovie_downloads", android.content.Context.MODE_PRIVATE)
    prefs.edit().putStringSet("ids", prefs.getStringSet("ids", emptySet()).orEmpty().filterNot { it == id.toString() }.toSet()).apply()
}
private data class MediaLinks(
    val streamUrl: String?,
    val downloadUrl: String?,
    val downloadOptions: List<DownloadOption> = emptyList()
)

private fun mediaCacheKey(film: Film) = "${film.owner}:${film.id}"
private fun saveMediaLinkCache(context: android.content.Context, film: Film, links: MediaLinks) {
    try {
        val prefs = context.getSharedPreferences("metamovie_media_cache", android.content.Context.MODE_PRIVATE)
        val options = JSONArray()
        links.downloadOptions.forEach { options.put(JSONObject().put("label",it.label).put("url",it.url).put("quality",it.quality).put("sizeBytes",it.sizeBytes ?: JSONObject.NULL)) }
        prefs.edit().putString(mediaCacheKey(film), JSONObject().put("streamUrl",links.streamUrl).put("downloadUrl",links.downloadUrl).put("options",options).toString()).apply()
    } catch (_: Exception) { }
}
private fun readMediaLinkCache(context: android.content.Context, film: Film): MediaLinks? {
    return try {
        val raw = context.getSharedPreferences("metamovie_media_cache", android.content.Context.MODE_PRIVATE).getString(mediaCacheKey(film), null) ?: return null
        val root = JSONObject(raw)
        val rows = root.optJSONArray("options") ?: JSONArray()
        val options = (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let { DownloadOption(it.optString("label"),it.optString("url"),it.optString("quality"),if(it.isNull("sizeBytes")) null else it.optLong("sizeBytes")) } }
        MediaLinks(root.optString("streamUrl").takeIf { it.isNotBlank() && it != "null" },root.optString("downloadUrl").takeIf { it.isNotBlank() && it != "null" },options)
    } catch (_: Exception) { null }
}
private fun hasMediaLinkCache(context: android.content.Context, film: Film) = readMediaLinkCache(context, film) != null

private fun fetchAffiliateLinks(context: android.content.Context, film: Film, onSizes: ((List<DownloadOption>) -> Unit)? = null, onResult: (MediaLinks?, String?) -> Unit) {
    thread {
        var connection: HttpURLConnection? = null
        try {
            // Official Upera Affiliate Links method: POST with API ref and traffic=1.
            val contentType = if (film.kind == "فیلم") "movie" else "episode"
            val params = listOf(
                "id" to film.id,
                "type" to contentType,
                "ref" to API_REF,
                "traffic" to "1",
                "token" to ""
            ).joinToString("&") { (k, v) ->
                java.net.URLEncoder.encode(k, "UTF-8") + "=" + java.net.URLEncoder.encode(v, "UTF-8")
            }
            val endpoint = "https://seeko.film/api/v1/ghost/get/getaffiliatelinks?$params"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                setRequestProperty("User-Agent", "MetaMovie-Android/1.3")
            }
            connection.outputStream.use { it.write(ByteArray(0)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val detail = try {
                    val errorJson = JSONObject(body)
                    val message = errorJson.optString("message").takeIf { it.isNotBlank() && it != "null" }
                    val errors = errorJson.opt("errors")?.toString()?.take(350)
                    listOfNotNull(message, errors).joinToString(" | ")
                } catch (_: Exception) { body.take(350) }
                throw IllegalStateException(if (detail.isNotBlank()) "آپرا: $detail (کد $code)" else "خطای دریافت لینک از آپرا: $code")
            }
            val json = JSONObject(body)
            val urls = ArrayList<Pair<String, String>>()
            fun scan(value: Any?, path: String = "") {
                when (value) {
                    is JSONObject -> {
                        val keys = value.keys()
                        val qualityHint = listOf("quality","resolution","label","name","title","format","height").mapNotNull { key ->
                            value.opt(key)?.toString()?.takeIf { it.isNotBlank() && it != "null" }
                        }.joinToString(" ")
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val nextPath = listOf(path, qualityHint, k.lowercase()).filter { it.isNotBlank() }.joinToString(".")
                            scan(value.opt(k), nextPath)
                        }
                    }
                    is JSONArray -> for (i in 0 until value.length()) scan(value.opt(i), path)
                    is String -> if (value.startsWith("http", true)) urls.add(path to value)
                }
            }
            scan(json)
            val sizeByUrl = HashMap<String, Long>()
            fun collectApiSizes(value: Any?) {
                when (value) {
                    is JSONObject -> {
                        val link = value.optString("link")
                        val size = parseApiSize(value.optString("size"))
                        if (link.startsWith("http") && size != null) sizeByUrl[link] = size
                        val keys = value.keys()
                        while (keys.hasNext()) collectApiSizes(value.opt(keys.next()))
                    }
                    is JSONArray -> for (i in 0 until value.length()) collectApiSizes(value.opt(i))
                }
            }
            collectApiSizes(json)
            // Affiliate responses can use signed URLs without a visible file extension.
            // Keep URLs whose JSON field names indicate a media/download resource as well.
            fun normalizeDigits(value: String) = value
                .replace('۰','0').replace('۱','1').replace('۲','2').replace('۳','3').replace('۴','4')
                .replace('۵','5').replace('۶','6').replace('۷','7').replace('۸','8').replace('۹','9')
                .replace('٠','0').replace('١','1').replace('٢','2').replace('٣','3').replace('٤','4')
                .replace('٥','5').replace('٦','6').replace('٧','7').replace('٨','8').replace('٩','9')
            val mediaUrls = urls.filter { (path, u) ->
                val clean = u.substringBefore("?").lowercase()
                val hasVideoExtension = clean.matches(Regex(".*\\.(m3u8|mpd|mp4|mkv|avi|mov|m4v|webm|ts)(/.*)?$"))
                val hasQualityMarker = Regex("(?<![0-9])(1080|720|480)\\s*p?(?![0-9])").containsMatchIn(normalizeDigits(path))
                val keySuggestsMedia = path.contains("download") || path.contains("stream") ||
                    path.contains("video") || path.contains("media") || path.contains("file") ||
                    path.contains("quality") || path.contains("resolution") || hasQualityMarker ||
                    path.endsWith(".url") || path.endsWith(".link")
                val notImage = !clean.matches(Regex(".*\\.(jpg|jpeg|png|webp|gif|svg)(/.*)?$"))
                (hasVideoExtension || keySuggestsMedia) && notImage
            }.distinctBy { it.second }
            val options = mediaUrls.filter { (path, u) ->
                !u.contains(".m3u8", true) && !u.contains(".mpd", true)
            }.distinctBy { it.second }.mapNotNull { (path, url) ->
                val source = normalizeDigits("$path $url").lowercase()
                val match = Regex("(?<![0-9])(1080|720|480)\\s*p?(?![0-9])").find(source) ?: return@mapNotNull null
                val quality = match.groupValues[1] + "P"
                DownloadOption("$quality  •  ${formatBytes(sizeByUrl[url])}", url, quality, sizeByUrl[url])
            }.distinctBy { it.quality }.sortedByDescending {
                when (it.quality) { "1080P" -> 3; "720P" -> 2; "480P" -> 1; else -> 0 }
            }
            val directDownload = mediaUrls.firstOrNull { (_, u) -> !u.contains(".m3u8", true) && !u.contains(".mpd", true) }?.second
            val download = options.firstOrNull()?.url ?: directDownload
            val playback = mediaUrls.firstOrNull { (_, u) -> u.contains(".m3u8", true) || u.contains(".mpd", true) }?.second
                ?: download ?: mediaUrls.firstOrNull()?.second
            if (playback == null && download == null) {
                val message = json.optString("message").ifBlank { "آپرا برای این عنوان لینک پخش یا دانلودی برنگرداند." }
                throw IllegalStateException(message)
            }
            // Show quality choices immediately; check file sizes in parallel after the dialog is visible.
            val resolvedLinks = MediaLinks(playback, download, options)
            saveMediaLinkCache(context, film, resolvedLinks)
            mainHandler.post { onResult(resolvedLinks, null) }
            if (options.isNotEmpty() && onSizes != null) {
                thread {
                    val sized = java.util.Collections.synchronizedList(mutableListOf<DownloadOption>())
                    val workers = options.map { option ->
                        thread {
                            val size = option.sizeBytes ?: inspectRemoteSize(option.url)
                            sized.add(option.copy(label = "${option.quality}  •  ${formatBytes(size)}", sizeBytes = size))
                        }
                    }
                    workers.forEach { it.join() }
                    val ordered = sized.sortedByDescending {
                        when (it.quality) { "1080P" -> 3; "720P" -> 2; "480P" -> 1; else -> 0 }
                    }
                    val updated = resolvedLinks.copy(downloadOptions = ordered, downloadUrl = ordered.firstOrNull()?.url ?: resolvedLinks.downloadUrl)
                    saveMediaLinkCache(context, film, updated)
                    mainHandler.post { onSizes(ordered) }
                }
            }
        } catch (e: Exception) {
            mainHandler.post { onResult(null, e.message ?: "دریافت لینک ناموفق بود") }
        } finally { connection?.disconnect() }
    }
}

private fun prefetchMediaLinksBlocking(context: android.content.Context, items: List<Film>) {
    val executor = java.util.concurrent.Executors.newFixedThreadPool(3)
    items.distinctBy { mediaCacheKey(it) }.forEach { film ->
        executor.submit {
            if (!hasMediaLinkCache(context, film)) {
                val latch = java.util.concurrent.CountDownLatch(1)
                fetchAffiliateLinks(context, film, onResult = { _, _ -> latch.countDown() })
                try { latch.await(35, java.util.concurrent.TimeUnit.SECONDS) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
            }
        }
    }
    executor.shutdown()
    try { executor.awaitTermination(6, java.util.concurrent.TimeUnit.HOURS) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
}
private fun startFirstRunWarmup(context: android.content.Context, firstBatch: List<Film>, onFullCatalog: (List<Film>) -> Unit) {
    thread {
        // Prepare the first few visible titles before requesting the full archive.
        prefetchMediaLinksBlocking(context, displayCatalog(firstBatch).take(6))
        val latch = java.util.concurrent.CountDownLatch(1)
        var archive: List<Film>? = null
        fetchCatalog(87600) { rows, _ ->
            archive = rows
            latch.countDown()
        }
        try { latch.await(90, java.util.concurrent.TimeUnit.SECONDS) } catch (_: InterruptedException) { return@thread }
        val all = archive ?: return@thread
        mainHandler.post { onFullCatalog(all) }
        // Continue in the background. The cache is persistent; a later app launch resumes missing entries.
        prefetchMediaLinksBlocking(context, all)
    }
}

private fun downloadMovieFile(context: android.content.Context, url: String, title: String): Long {
    val parsed = Uri.parse(url)
    require(parsed.scheme == "https" || parsed.scheme == "http") { "آدرس دانلود معتبر نیست." }
    require(!parsed.host.isNullOrBlank()) { "سرور لینک دانلود معتبر نیست." }
    val request = android.app.DownloadManager.Request(parsed).apply {
        setTitle(title)
        setDescription("دانلود از MetaMovie")
        setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        setAllowedOverMetered(true)
        setAllowedOverRoaming(false)
        setMimeType("video/*")
        val path = parsed.path.orEmpty().lowercase()
        val extension = when {
            path.endsWith(".mkv") -> ".mkv"
            path.endsWith(".m4v") -> ".m4v"
            path.endsWith(".avi") -> ".avi"
            path.endsWith(".mov") -> ".mov"
            path.endsWith(".webm") -> ".webm"
            path.endsWith(".ts") -> ".ts"
            else -> ".mp4"
        }
        val safeName = title.replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF _-]"), "_").take(80)
        // Avoid nested public folders: DownloadManager may reject a missing subdirectory.
        setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "MetaMovie - $safeName$extension")
    }
    val manager = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
    val id = manager.enqueue(request)
    val prefs = context.getSharedPreferences("metamovie_downloads", android.content.Context.MODE_PRIVATE)
    prefs.edit().putStringSet("ids", prefs.getStringSet("ids", emptySet()).orEmpty() + id.toString()).apply()
    return id
}

@Composable
fun MetaMovieApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val initialCache = remember(context) { readCatalogCache(context) }
    var films by remember { mutableStateOf(if (initialCache?.catalogVersion == 6) initialCache.films else emptyList()) }
    var lastSync by remember { mutableLongStateOf(initialCache?.lastSync ?: 0L) }
    var loading by remember { mutableStateOf(initialCache == null) }
    var syncing by remember { mutableStateOf(initialCache != null) }
    var loadingMore by remember { mutableStateOf(false) }
    var pageHours by remember { mutableIntStateOf(if (initialCache != null && initialCache.films.size <= 2 && initialCache.pageHours >= 8760) 24 else (initialCache?.pageHours ?: 720)) }
    var hasMore by remember { mutableStateOf(false) }
    var olderError by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    var error by remember { mutableStateOf<String?>(null) }
    var yearFilter by remember { mutableStateOf("همه سال‌ها") }
    var genreFilter by remember { mutableStateOf("همه ژانرها") }
    var countryFilter by remember { mutableStateOf("همه کشورها") }
    var query by remember { mutableStateOf("") }
    var remoteSearchResults by remember { mutableStateOf<List<Film>?>(null) }
    var remoteSearchLoading by remember { mutableStateOf(false) }
    var remoteSearchError by remember { mutableStateOf<String?>(null) }
    var tab by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Film?>(null) }
    var playLoading by remember { mutableStateOf(false) }
    var playError by remember { mutableStateOf<String?>(null) }
    var playingUrl by remember { mutableStateOf<String?>(null) }
    var mediaLinks by remember { mutableStateOf<MediaLinks?>(null) }
    var downloadLoading by remember { mutableStateOf(false) }
    var downloadMessage by remember { mutableStateOf<String?>(null) }
    var downloadOptions by remember { mutableStateOf<List<DownloadOption>>(emptyList()) }
    var downloadChoiceTitle by remember { mutableStateOf("") }
    var managedDownloads by remember { mutableStateOf(emptyList<ManagedDownload>()) }
    var showExitDialog by remember { mutableStateOf(false) }
    BackHandler(enabled = true) {
        when {
            downloadOptions.isNotEmpty() -> downloadOptions = emptyList()
            playingUrl != null -> playingUrl = null
            chosen != null -> { chosen = null; mediaLinks = null; playError = null; downloadMessage = null; downloadOptions = emptyList() }
            tab != 0 -> { tab = 0; query = ""; yearFilter = "همه سال‌ها"; genreFilter = "همه ژانرها"; countryFilter = "همه کشورها" }
            else -> showExitDialog = true
        }
    }
    LaunchedEffect(tab) {
        while (true) { managedDownloads = readManagedDownloads(context); delay(1000) }
    }
    val preferences = remember { context.getSharedPreferences("metamovie_settings", android.content.Context.MODE_PRIVATE) }
    val favorites = remember { mutableStateListOf<String>().apply {
        addAll(preferences.getStringSet("favorites", emptySet()) ?: emptySet())
    } }
    fun toggleFavorite(id: String) {
        if (favorites.contains(id)) favorites.remove(id) else favorites.add(id)
        preferences.edit().putStringSet("favorites", favorites.toSet()).apply()
    }

    fun load() {
        error = null
        hasMore = true
        olderError = null
        val now = System.currentTimeMillis()
        if (films.isEmpty()) {
            // Safer initial load: limit the response to the most recent 30 days to avoid oversized JSON and memory pressure.
            loading = films.isEmpty()
            syncing = films.isNotEmpty()
            fetchCatalog(720) { allData, message ->
                if (allData != null) {
                    films = allData.distinctBy { "${it.owner}:${it.id}" }
                    lastSync = now
                    pageHours = 720
                    hasMore = true
                    saveCatalogCache(context, films, lastSync, pageHours)
                    error = null
                } else if (films.isEmpty()) error = message
                loading = false
                syncing = false
            }
        } else {
            loading = false
            syncing = true
            val hoursSinceSync = if (lastSync <= 0L) 24 else (((now - lastSync).coerceAtLeast(0L) / 3600000L) + 2L).toInt().coerceIn(24, 8760)
            fetchNewTitles(hoursSinceSync) { newData, newMessage ->
                if (newData != null) {
                    val merged = LinkedHashMap<String, Film>()
                    films.forEach { merged["${it.owner}:${it.id}"] = it }
                    newData.forEach { merged["${it.owner}:${it.id}"] = it }
                    films = merged.values.toList()
                    lastSync = now
                    error = null
                } else error = newMessage
                saveCatalogCache(context, films, lastSync, pageHours)
                syncing = false
                hasMore = pageHours < 87600
            }
        }
    }
    fun loadOlder() {
        if (loadingMore || !hasMore) return
        val nextHours = (pageHours + 720).coerceAtMost(87600)
        if (nextHours <= pageHours) { hasMore = false; return }
        loadingMore = true
        olderError = null
        fetchCatalog(nextHours) { olderData, message ->
            if (olderData == null) {
                olderError = message ?: "دریافت بخش بعدی آرشیو ناموفق بود."
                loadingMore = false
            } else {
                val merged = LinkedHashMap<String, Film>()
                films.forEach { merged["${it.owner}:${it.id}"] = it }
                olderData.forEach { merged["${it.owner}:${it.id}"] = it }
                val previousCount = films.size
                films = merged.values.toList()
                pageHours = nextHours
                saveCatalogCache(context, films, lastSync, pageHours)
                hasMore = nextHours < 87600
                loadingMore = false
            }
        }
    }
    LaunchedEffect(Unit) { load() }

    LaunchedEffect(query) {
        val searchTerm = query.trim()
        if (searchTerm.isBlank()) {
            remoteSearchResults = null
            remoteSearchError = null
            remoteSearchLoading = false
            return@LaunchedEffect
        }
        if (searchTerm.length < 2) {
            remoteSearchResults = emptyList()
            remoteSearchError = null
            remoteSearchLoading = false
            return@LaunchedEffect
        }
        delay(650)
        remoteSearchLoading = true
        remoteSearchError = null
        remoteSearchResults = null
        fetchSearchCatalog(searchTerm) { rows, message ->
            if (query.trim() == searchTerm) {
                remoteSearchResults = rows.orEmpty()
                remoteSearchError = message
                remoteSearchLoading = false
            }
        }
    }

    val searchSourceFilms = if (query.isNotBlank()) remoteSearchResults.orEmpty() else films
    val knownFilms = (films + searchSourceFilms).distinctBy { "${it.owner}:${it.id}" }
    val visibleCatalog = displayCatalog(searchSourceFilms)
    val yearOptions = listOf("همه سال‌ها") + visibleCatalog.map { it.year }.filter { it != "—" }.distinct().sortedDescending()
    val genreOptions = listOf("همه ژانرها") + visibleCatalog.flatMap { it.genre.split(',', '،').map(String::trim) }.filter { it.isNotBlank() && it != "بدون ژانر" }.distinct().sorted()
    val countryOptions = listOf("همه کشورها") + visibleCatalog.flatMap { it.country.split(',', '،').map(String::trim) }.filter { it.isNotBlank() && it != "نامشخص" }.distinct().sorted()
    val filtered = visibleCatalog.filter { film ->
        val animation = film.genre.contains("animation", true) || film.genre.contains("انیمیشن") || film.genre.contains("کارتون")
        val sectionMatch = if (query.isNotBlank() && tab in 0..2) true else when (tab) {
            0 -> film.kind == "فیلم" && !animation
            1 -> film.kind == "سریال" && !animation
            2 -> animation
            3 -> (if (film.kind == "سریال") knownFilms.filter { seriesGroupKey(it) == film.seriesId }.any { favorites.contains(it.id) } else favorites.contains(film.id))
            else -> true
        }
        val textMatch = query.isBlank() || film.title.contains(query, true) || film.originalTitle.contains(query, true) || film.genre.contains(query, true)
        val yearMatch = yearFilter == "همه سال‌ها" || film.year == yearFilter
        val genreMatch = genreFilter == "همه ژانرها" || film.genre.contains(genreFilter, true)
        val countryMatch = countryFilter == "همه کشورها" || film.country.contains(countryFilter, true)
        sectionMatch && textMatch && yearMatch && genreMatch && countryMatch
    }

    val lastVisibleIndex by remember { androidx.compose.runtime.derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 } }
    LaunchedEffect(lastVisibleIndex, filtered.size, loadingMore, loading, tab, query, yearFilter, genreFilter, countryFilter, hasMore, listState.isScrollInProgress) { if (query.isBlank() && listState.isScrollInProgress && filtered.isNotEmpty() && lastVisibleIndex >= filtered.size - 3) loadOlder() }

    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Purple, onBackground = Color.White, onSurface = Color.White)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            Surface(Modifier.fillMaxSize(), color = Night) {
                if (playingUrl != null) {
                    InternalPlayer(url = playingUrl!!, onBack = { playingUrl = null })
                } else if (chosen != null) {
                    val detailFilm = chosen!!
                    DetailScreen(detailFilm, if (detailFilm.kind == "سریال") knownFilms.filter { it.kind == "قسمت سریال" && seriesGroupKey(it) == detailFilm.seriesId }.distinctBy { "${it.owner}:${it.id}" }.sortedWith(compareBy<Film>({ it.season.toIntOrNull() ?: 0 }, { it.episode.toIntOrNull() ?: 0 })) else emptyList(), favorites.contains(detailFilm.id),
                        onFavorite = { toggleFavorite(detailFilm.id) },
                        onBack = { chosen = null; mediaLinks = null; playError = null; downloadMessage = null; downloadOptions = emptyList() },
                        playLoading = playLoading, playError = playError,
                        downloadLoading = downloadLoading, downloadMessage = downloadMessage, downloadOptions = downloadOptions,
                        onCloseDownloadOptions = { downloadOptions = emptyList() },
                        onSelectDownload = { option -> try { downloadMovieFile(context, option.url, downloadChoiceTitle); downloadMessage = "دانلود با کیفیت ${option.label} شروع شد." } catch (e: Exception) { downloadMessage = e.message ?: "شروع دانلود ناموفق بود." }; downloadOptions = emptyList() },
                        onEpisodePlay = { ep ->
                            playLoading = true; playError = null
                            fetchAffiliateLinks(context, ep) { links, message ->
                                playLoading = false
                                if (links?.streamUrl != null) playingUrl = links.streamUrl
                                else playError = message ?: "لینک پخش این قسمت در دسترس نیست."
                            }
                        },
                        onEpisodeDownload = { ep -> fetchAffiliateLinks(context, ep) { links, message ->
                            if (links?.downloadOptions?.isNotEmpty() == true) {
                                downloadChoiceTitle = "قسمت ${ep.episode} - ${ep.title}"
                                downloadOptions = links.downloadOptions
                            } else if (links?.downloadUrl != null) {
                                try { downloadMovieFile(context, links.downloadUrl, "قسمت ${ep.episode} - ${ep.title}"); downloadMessage = "دانلود مستقیم قسمت آغاز شد." }
                                catch (e: Exception) { downloadMessage = e.message ?: "شروع دانلود ناموفق بود." }
                            } else { downloadMessage = message ?: "آپرا برای این قسمت لینک دانلودی برنگرداند." }
                        } },
                        onDownloadAllEpisodes = { episodesForDownload ->
                            episodesForDownload.forEach { ep -> fetchAffiliateLinks(context, ep) { links, message ->
                                if (links?.downloadUrl != null) {
                                    try { downloadMovieFile(context, links.downloadUrl, ep.title) } catch (_: Exception) { }
                                } else { downloadMessage = message ?: "برای بعضی قسمت‌ها لینک دانلود موجود نیست." }
                            } }
                            downloadMessage = "درخواست دانلود همه ${episodesForDownload.size} قسمت ارسال شد؛ وضعیت دانلودها را از اعلان‌های گوشی ببین."
                        },
                        canDownload = mediaLinks?.downloadUrl != null,
                        onPlay = {
                            playLoading = true; playError = null
                            val cached = mediaLinks
                            if (cached?.streamUrl != null) {
                                playingUrl = cached.streamUrl
                                playLoading = false
                            } else fetchAffiliateLinks(context, detailFilm) { links, message ->
                                playLoading = false
                                if (links != null) {
                                    mediaLinks = links
                                    if (links.streamUrl != null) playingUrl = links.streamUrl
                                    else playError = "لینک پخش برای این عنوان موجود نیست."
                                } else playError = message
                            }
                        },
                        onDownload = {
                            val cached = mediaLinks
                            if (cached?.downloadOptions?.isNotEmpty() == true) {
                                val selectedFilm = detailFilm
                                downloadChoiceTitle = selectedFilm.title
                                downloadOptions = cached.downloadOptions
                                thread {
                                    val sized = cached.downloadOptions.map { option ->
                                        val size = inspectRemoteSize(option.url)
                                        option.copy(label = "${option.quality}  •  ${formatBytes(size)}", sizeBytes = size)
                                    }
                                    val updated = cached.copy(downloadOptions = sized, downloadUrl = sized.firstOrNull()?.url ?: cached.downloadUrl)
                                    saveMediaLinkCache(context, selectedFilm, updated)
                                    mainHandler.post {
                                        if (chosen?.id == selectedFilm.id) {
                                            mediaLinks = updated
                                            downloadOptions = sized
                                        }
                                    }
                                }
                            } else if (cached?.downloadUrl != null) {
                                try { downloadMovieFile(context, cached.downloadUrl, detailFilm.title); downloadMessage = "لینک دانلود مستقیم دریافت شد و دانلود آغاز شد." }
                                catch (e: Exception) { downloadMessage = e.message ?: "شروع دانلود ناموفق بود." }
                            } else {
                                downloadLoading = true; downloadMessage = null
                                fetchAffiliateLinks(context, detailFilm, onResult = { links, message ->
                                    downloadLoading = false
                                    if (links != null) {
                                        mediaLinks = links
                                        if (links.downloadOptions.isNotEmpty()) {
                                            downloadChoiceTitle = detailFilm.title
                                            downloadOptions = links.downloadOptions
                                        } else if (links.downloadUrl != null) {
                                            try { downloadMovieFile(context, links.downloadUrl, detailFilm.title); downloadMessage = "لینک دانلود مستقیم دریافت شد و دانلود آغاز شد." }
                                            catch (e: Exception) { downloadMessage = e.message ?: "شروع دانلود ناموفق بود." }
                                        } else downloadMessage = "آپرا برای این عنوان لینک دانلودی برنگرداند؛ ممکن است فقط لینک پخش آنلاین موجود باشد."
                                    } else downloadMessage = message
                                }, onSizes = { sized ->
                                    mediaLinks = mediaLinks?.copy(downloadOptions = sized, downloadUrl = sized.firstOrNull()?.url)
                                    downloadOptions = sized
                                })
                            }
                        })
                } else Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("MetaMovie", fontSize = 27.sp, fontWeight = FontWeight.Black, color = Color.White)
                            Text("دنیای فیلم و سریال", color = Muted, fontSize = 12.sp)
                        }
                        IconButton(onClick = { load() }, enabled = !loading && !syncing) { Icon(Icons.Default.Refresh, "به‌روزرسانی", tint = Purple) }
                        Text("M", color = Purple, fontSize = 28.sp, fontWeight = FontWeight.Black)
                    }
                    OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        placeholder = { Text("جست‌وجوی فیلم یا سریال...", color = Muted) },
                        leadingIcon = { Icon(Icons.Default.Search, null, tint = Purple) }, singleLine = true, shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = Color(0xFF383244), focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterDropdown("سال تولید", yearOptions, yearFilter) { yearFilter = it }
                        FilterDropdown("ژانر", genreOptions, genreFilter) { genreFilter = it }
                        FilterDropdown("کشور", countryOptions, countryFilter) { countryFilter = it }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(when (tab) { 0 -> "فیلم‌ها"; 1 -> "سریال‌ها"; 2 -> "انیمیشن‌ها"; 3 -> "علاقه‌مندی‌ها"; else -> "آرشیو" }, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text("${filtered.size} عنوان", color = Muted, fontSize = 12.sp)
                    }
                    if (tab == 4) {
                        DownloadManagerScreen(managedDownloads, onCancel = { cancelManagedDownload(context, it); managedDownloads = readManagedDownloads(context) })
                    } else if (tab == 5) {
                        DownloadedFilesScreen(managedDownloads.filter { it.status == android.app.DownloadManager.STATUS_SUCCESSFUL }, onPlay = { playingUrl = it })
                    } else when {
                        loading && films.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(color = Purple); Spacer(Modifier.height(12.dp)); Text("در حال دریافت اطلاعات از آپرا...", color = Muted) }
                        }
                        error != null && films.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("اتصال به آرشیو برقرار نشد", color = Color.White, fontWeight = FontWeight.Bold)
                                Text(error ?: "", color = Muted, modifier = Modifier.padding(vertical = 12.dp))
                                Button(onClick = { load() }, colors = ButtonDefaults.buttonColors(containerColor = Purple)) { Text("تلاش دوباره") }
                            }
                        }
                        else -> LazyColumn(state = listState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filtered, key = { if (it.kind == "سریال") "series:${it.seriesId}" else "${it.owner}:${it.id}" }) { film -> FilmRow(film, favorites.contains(film.id)) { chosen = film; mediaLinks = readMediaLinkCache(context, film) } }
                            if (filtered.isEmpty()) item {
                                val message = when {
                                    query.length < 2 && query.isNotBlank() -> "برای جستجو حداقل دو حرف وارد کنید."
                                    remoteSearchLoading -> "در حال جستجو در آرشیو آپرا..."
                                    remoteSearchError != null -> remoteSearchError ?: "جستجو ناموفق بود."
                                    else -> "موردی در آرشیو آپرا پیدا نشد."
                                }
                                Text(message, color = Muted, modifier = Modifier.padding(24.dp))
                            }
                            if (loadingMore) item { Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), color = Purple); Spacer(Modifier.width(10.dp)); Text("در حال بارگذاری عناوین قدیمی‌تر...", color = Muted) } }
                            if (olderError != null) item { TextButton(onClick = { loadOlder() }, modifier = Modifier.fillMaxWidth()) { Text("تلاش دوباره برای عناوین قدیمی‌تر", color = Purple) } }
                            if (hasMore && !loadingMore && olderError == null && tab == 0 && query.isBlank() && yearFilter == "همه سال‌ها" && genreFilter == "همه ژانرها" && countryFilter == "همه کشورها") item { TextButton(onClick = { loadOlder() }, modifier = Modifier.fillMaxWidth()) { Text("بارگذاری عناوین قدیمی‌تر", color = Purple) } }
                            if (!hasMore && films.isNotEmpty()) item { Text("پایان آرشیو قابل دریافت", color = Muted, modifier = Modifier.fillMaxWidth().padding(18.dp)) }
                        }
                    }
                    NavigationBar(containerColor = Panel) {
                        NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("فیلم") })
                        NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.Tv, null) }, label = { Text("سریال") })
                        NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Text("✦", fontSize = 20.sp) }, label = { Text("انیمیشن") })
                        NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = { Icon(Icons.Default.FavoriteBorder, null) }, label = { Text("علاقه‌مندی") })
                        NavigationBarItem(selected = tab == 4, onClick = { tab = 4 }, icon = { Text("↓", fontSize = 24.sp) }, label = { Text("درحال دانلود") })
                        NavigationBarItem(selected = tab == 5, onClick = { tab = 5 }, icon = { Text("▣", fontSize = 22.sp) }, label = { Text("دانلودشده") })
                    }
                }
            }
            if (showExitDialog) {
                AlertDialog(
                    onDismissRequest = { showExitDialog = false },
                    title = { Text("خروج از MetaMovie") },
                    text = { Text("آیا می‌خواهید از برنامه خارج شوید؟") },
                    confirmButton = { TextButton(onClick = {
                        showExitDialog = false
                        (context as? android.app.Activity)?.finish()
                    }) { Text("خروج") } },
                    dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("ادامه استفاده") } }
                )
            }
        }
    }
}

@Composable
private fun FilterDropdown(label: String, options: List<String>, selected: String, onSelected: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text("$label: ${if (selected.startsWith("همه")) "همه" else selected}", color = if (selected.startsWith("همه")) Muted else Purple, maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { onSelected(option); expanded = false })
            }
        }
    }
}

@Composable
private fun DownloadManagerScreen(items: List<ManagedDownload>, onCancel: (Long) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("دانلودهای من", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("پیشرفت دانلودها به‌صورت خودکار به‌روزرسانی می‌شود.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        if (items.isEmpty()) Text("در حال حاضر دانلودی ندارید.", color = Muted, modifier = Modifier.padding(24.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { item ->
                Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp)) {
                    Text(item.title, color = Color.White, fontWeight = FontWeight.Bold)
                    val active = item.status == android.app.DownloadManager.STATUS_PENDING || item.status == android.app.DownloadManager.STATUS_RUNNING || item.status == android.app.DownloadManager.STATUS_PAUSED
                    val percent = if (item.total > 0) ((item.downloaded * 100) / item.total).toInt().coerceIn(0,100) else 0
                    Text(when(item.status) {
                        android.app.DownloadManager.STATUS_SUCCESSFUL -> "دانلود کامل شد • ${formatBytes(item.total.takeIf { it > 0 })}"
                        android.app.DownloadManager.STATUS_FAILED -> "دانلود ناموفق بود"
                        android.app.DownloadManager.STATUS_PAUSED -> "دانلود موقتاً متوقف شده • $percent٪"
                        else -> "در حال دانلود • $percent٪ • ${formatBytes(item.downloaded)} از ${formatBytes(item.total.takeIf { it > 0 })}"
                    }, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp))
                    if (active) {
                        LinearProgressIndicator(progress = { if (item.total > 0) percent / 100f else 0.05f }, modifier = Modifier.fillMaxWidth(), color = Purple)
                        TextButton(onClick = { onCancel(item.id) }) { Text("لغو دانلود", color = Color(0xFFFF8A80)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadedFilesScreen(items: List<ManagedDownload>, onPlay: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("فایل‌های دانلودشده", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("فایل‌های تکمیل‌شده را از اینجا تماشا کنید.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
        if (items.isEmpty()) Text("هنوز فایلی دانلود نشده است.", color = Muted, modifier = Modifier.padding(24.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { item ->
                Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontWeight = FontWeight.Bold)
                        Text(formatBytes(item.total.takeIf { it > 0 }), color = Muted, fontSize = 12.sp)
                    }
                    TextButton(onClick = { item.uri?.let(onPlay) }, enabled = item.uri != null) { Text("تماشا", color = Purple) }
                }
            }
        }
    }
}

@Composable
private fun FilmRow(film: Film, favorite: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).clickable { onClick() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (imageUrl(film.posterFile).isNotBlank()) {
            AsyncImage(model = imageUrl(film.posterFile), contentDescription = film.title,
                modifier = Modifier.size(width = 82.dp, height = 108.dp), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.size(width = 82.dp, height = 108.dp).background(Brush.linearGradient(listOf(Color(0xFF5C267B), Panel)), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Text("▶", color = Color.White, fontSize = 28.sp)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(film.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2)
            Text("${film.kind} • ${film.year} • ${film.genre}", color = Purple, fontSize = 11.sp, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            Text(film.description, color = Muted, fontSize = 12.sp, maxLines = 2)
            Text("★ ${film.rating}  •  ${film.runtime} دقیقه", color = Color(0xFFFFD166), fontSize = 11.sp)
        }
        if (favorite) Icon(Icons.Default.Favorite, null, tint = Purple, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun DetailScreen(film: Film, episodes: List<Film>, favorite: Boolean, onFavorite: () -> Unit, onBack: () -> Unit, playLoading: Boolean, playError: String?, downloadLoading: Boolean, downloadMessage: String?, downloadOptions: List<DownloadOption>, onSelectDownload: (DownloadOption) -> Unit, onCloseDownloadOptions: () -> Unit, onEpisodeDownload: (Film) -> Unit, onEpisodePlay: (Film) -> Unit, onDownloadAllEpisodes: (List<Film>) -> Unit, canDownload: Boolean, onPlay: () -> Unit, onDownload: () -> Unit) {
    if (downloadOptions.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = onCloseDownloadOptions,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("انتخاب کیفیت دانلود", modifier = Modifier.weight(1f))
                    IconButton(onClick = onCloseDownloadOptions) {
                        Icon(Icons.Default.Close, contentDescription = "بستن پنجره دانلود", tint = Purple)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    downloadOptions.forEach { option ->
                        OutlinedButton(onClick = { onSelectDownload(option) }, modifier = Modifier.fillMaxWidth()) {
                            Text(option.label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onCloseDownloadOptions) { Text("بستن") } }
        )
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹  بازگشت", color = Purple, modifier = Modifier.weight(1f).clickable { onBack() }.padding(vertical = 10.dp))
            IconButton(onClick = onFavorite) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "علاقه‌مندی", tint = Purple) }
        }
        Spacer(Modifier.height(16.dp))
        if (imageUrl(film.backdropFile, backdrop = true).isNotBlank()) {
            AsyncImage(model = imageUrl(film.backdropFile, backdrop = true), contentDescription = film.title,
                modifier = Modifier.fillMaxWidth().height(230.dp), contentScale = ContentScale.Crop)
        } else if (imageUrl(film.posterFile).isNotBlank()) {
            AsyncImage(model = imageUrl(film.posterFile), contentDescription = film.title,
                modifier = Modifier.fillMaxWidth().height(230.dp), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.fillMaxWidth().height(230.dp).background(Brush.linearGradient(listOf(Color(0xFF62218A), Panel)), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Text("▶", color = Color.White, fontSize = 64.sp)
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(film.title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(film.originalTitle, color = Muted, fontSize = 13.sp)
        Text("${film.kind} • ${film.year} • ${film.genre}", color = Purple, modifier = Modifier.padding(top = 8.dp))
        Text("★ ${film.rating}     مدت: ${film.runtime} دقیقه", color = Color(0xFFFFD166), modifier = Modifier.padding(top = 8.dp))
        if (film.kind == "قسمت سریال") Text("فصل ${film.season}  •  قسمت ${film.episode}", color = Purple, modifier = Modifier.padding(top = 6.dp))
        Text(film.description, color = Muted, fontSize = 15.sp, modifier = Modifier.padding(top = 14.dp))
        Text("دوبله فارسی: ${if (film.dubbed) "دارد" else "ندارد"}  •  زیرنویس: ${if (film.subtitle) "دارد" else "ندارد"}", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
        if (film.kind == "سریال") {
            Spacer(Modifier.height(18.dp))
            Text("قسمت‌های سریال (${episodes.size})", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (episodes.isNotEmpty()) {
                OutlinedButton(onClick = { onDownloadAllEpisodes(episodes) }, modifier = Modifier.fillMaxWidth()) { Text("دانلود همه قسمت‌ها") }
            }
            episodes.forEach { ep ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).background(Panel, RoundedCornerShape(10.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("فصل ${ep.season} • قسمت ${ep.episode}", color = Purple, fontWeight = FontWeight.Bold)
                        Text(ep.title, color = Color.White, maxLines = 1)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("پخش", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onEpisodePlay(ep) }.padding(8.dp)); Text("دانلود", color = Purple, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onEpisodeDownload(ep) }.padding(8.dp)) }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        if (film.kind != "سریال") {
            Button(onClick = onPlay, enabled = !playLoading, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Purple)) {
                if (playLoading) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White) else Icon(Icons.Default.PlayArrow, null)
                Spacer(Modifier.width(8.dp)); Text("پخش آنلاین")
            }
            if (playError != null) Text(playError, color = Color(0xFFFF8A80), modifier = Modifier.padding(top = 8.dp))
            OutlinedButton(onClick = onDownload, enabled = !downloadLoading, modifier = Modifier.fillMaxWidth()) {
                if (downloadLoading) CircularProgressIndicator(Modifier.size(18.dp), color = Purple)
                else Text("دانلود مستقیم برای تماشای آفلاین")
            }
            if (downloadMessage != null) Text(downloadMessage, color = if (downloadMessage.startsWith("دانلود شروع")) Color(0xFF80CBC4) else Color(0xFFFF8A80), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Text("شناسه محتوا: ${film.uperaId}", color = Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun InternalPlayer(url: String, onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Text("‹  بازگشت", color = Color.White, modifier = Modifier.clickable { onBack() }.padding(16.dp))
        AndroidView(factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
            modifier = Modifier.fillMaxWidth().weight(1f))
    }
}