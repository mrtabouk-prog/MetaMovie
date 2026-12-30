package com.metamovie.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.TimeUnit

data class Title(
    val id: String,
    val name: String,
    val isSeries: Boolean,
    val poster: String?,
    val backdrop: String?,
    val overview: String,
    val year: String,
    val rating: String
)

data class Episode(val id: String, val season: Int, val number: Int, val name: String)
data class Details(val title: Title, val episodes: List<Episode>, val sample: String = "")
data class MediaLink(val label: String, val url: String)

/** اگر ساختار پاسخ سرور با انتظار برنامه فرق داشته باشد، متن خام آن نمایش داده می‌شود. */
class ApiException(message: String, val raw: String = "") : Exception(message)

object Api {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun call(path: String, params: Map<String, String>, post: Boolean): String =
        withContext(Dispatchers.IO) {
            val url = (BuildConfig.API_BASE + path).toHttpUrl().newBuilder()
            params.forEach { (k, v) -> url.addQueryParameter(k, v) }
            fun run(usePost: Boolean): Pair<Int, String> {
                val request = Request.Builder().url(url.build()).header("Accept", "application/json")
                if (usePost) request.post(FormBody.Builder().build())
                client.newCall(request.build()).execute().use {
                    return it.code to (it.body?.string() ?: "")
                }
            }
            var result = run(post)
            if (result.first == 405) result = run(!post)
            if (result.first !in 200..299) {
                throw ApiException("خطای سرور (${result.first})", result.second.take(1500))
            }
            result.second
        }

    private fun parse(text: String): Any = try {
        JSONTokener(text).nextValue()
    } catch (e: Exception) {
        throw ApiException("پاسخ سرور خوانا نیست", text.take(1500))
    }

    suspend fun list(
        series: Boolean, sort: Int, page: Int = 1, query: String = "", dubbed: Boolean = false
    ): List<Title> {
        val params = mutableMapOf(
            "trending" to sort.toString(), "genre" to "all", "free" to "1", "country" to "0",
            "persian" to if (dubbed) "1" else "0", "query" to query,
            "affiliate" to "1", "page" to page.toString()
        )
        val text = call("/ghost/get/${if (series) "series" else "movies"}/sort", params, true)
        val root = parse(text)
        val cdn = Json.cdn(root)
        val titles = Json.objects(root).mapNotNull { Json.title(it, cdn, series) }.distinctBy { it.id }
        // صفحه‌ی خالی در جست‌وجو یا انتهای فهرست عادی است
        if (titles.isEmpty() && page == 1 && query.isEmpty() && !dubbed) {
            throw ApiException("فهرستی در پاسخ پیدا نشد", text.take(1500))
        }
        return titles
    }

    suspend fun details(title: Title): Details {
        val path = if (title.isSeries) "/ghost/get/series/${title.id}" else "/ghost/get/movie/${title.id}"
        val params = if (title.isSeries) mapOf("affiliate" to "1") else emptyMap()
        val root = parse(call(path, params, false))
        val cdn = Json.cdn(root)
        val all = Json.objects(root)
        val full = all.firstOrNull { it.optString("id") == title.id }
            ?.let { Json.title(it, cdn, title.isSeries) }
        val merged = title.copy(
            overview = full?.overview?.ifEmpty { title.overview } ?: title.overview,
            backdrop = full?.backdrop ?: title.backdrop,
            poster = title.poster ?: full?.poster,
            year = title.year.ifEmpty { full?.year ?: "" },
            rating = title.rating.ifEmpty { full?.rating ?: "" }
        )
        val raw = mutableListOf<String>()
        val episodes = if (!title.isSeries) emptyList() else all.mapNotNull { o ->
            val id = o.optString("id")
            val field = Json.first(o, "episode_number", "episode", "number").toIntOrNull()
            if (id.isEmpty() || id == title.id || field == null) return@mapNotNull null
            raw.add(o.toString())
            val name = Json.first(o, "name_fa", "title_fa", "name", "title")
            // اگر عنوان قسمت شماره داشته باشد، همان معتبرتر است
            val number = Json.numberInName(name) ?: field
            val season = Json.first(o, "season_number", "season").toIntOrNull() ?: 1
            if (season <= 0 || number <= 0) null else Episode(id, season, number, name)
        }.distinctBy { it.id }.sortedWith(compareBy({ it.season }, { it.number }))
        return Details(merged, episodes, raw.joinToString("\n").take(60000))
    }

    suspend fun links(id: String, type: String): List<MediaLink> {
        val text = call(
            "/ghost/get/getaffiliatelinks",
            mapOf("id" to id, "type" to type, "ref" to BuildConfig.API_REF, "traffic" to "1", "token" to ""),
            true
        )
        val all = Json.links(parse(text))
        // فقط لینک‌های کیفیت؛ HLS، پلیر و آپرا پلاس نمایش داده نمی‌شوند
        val links = all.filter { it.label.contains("کیفیت") }
        if (links.isEmpty()) throw ApiException("لینکی برای این عنوان دریافت نشد", text.take(1500))
        return links
    }
}

private object Json {
    fun objects(node: Any?, out: MutableList<JSONObject> = mutableListOf()): List<JSONObject> {
        when (node) {
            is JSONObject -> {
                out.add(node)
                node.keys().forEach { objects(node.opt(it), out) }
            }
            is JSONArray -> for (i in 0 until node.length()) objects(node.opt(i), out)
        }
        return out
    }

    fun first(o: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val v = o.opt(key)
            if (v is String && v.isNotBlank() && v != "null") return v.trim()
            if (v is Number) return v.toString()
        }
        return ""
    }

    private val episodeInName = Regex("قسمت\\s*([0-9۰-۹]+)")

    fun numberInName(name: String): Int? {
        val digits = episodeInName.find(name)?.groupValues?.get(1) ?: return null
        return digits.map { it.digitToIntOrNull() ?: return null }.joinToString("").toIntOrNull()
    }

    /** آدرس‌های پایه‌ی تصاویر: کلید -> آدرس */
    fun cdn(root: Any): Map<String, String> {
        val map = mutableMapOf<String, String>()
        objects(root).forEach { o ->
            when (val c = o.opt("cdn")) {
                is String -> map["default"] = c
                is JSONObject -> c.keys().forEach { k -> map[k.lowercase()] = c.optString(k) }
            }
        }
        return map.filterValues { it.startsWith("http") }
    }

    private fun image(name: String, cdn: Map<String, String>, kind: String): String? {
        if (name.isEmpty()) return null
        if (name.startsWith("http")) return name
        val base = cdn.entries.firstOrNull { it.key.contains(kind) }?.value
            ?: cdn["default"] ?: cdn.values.firstOrNull() ?: return null
        return base.trimEnd('/') + "/" + name.trimStart('/')
    }

    fun title(o: JSONObject, cdn: Map<String, String>, series: Boolean): Title? {
        val id = first(o, "id")
        val name = first(o, "name_fa", "title_fa", "persian_name", "fa_name", "name", "title")
        val poster = first(o, "poster", "poster_path", "image")
        val backdrop = first(o, "backdrop", "backdrop_path", "cover", "banner")
        if (id.isEmpty() || name.isEmpty() || (poster.isEmpty() && backdrop.isEmpty())) return null
        return Title(
            id = id,
            name = name,
            isSeries = series,
            poster = image(poster.ifEmpty { backdrop }, cdn, "poster"),
            backdrop = image(backdrop, cdn, "backdrop"),
            overview = first(o, "overview_fa", "description_fa", "story_fa", "overview", "description", "story"),
            year = first(o, "year", "release_date").take(4),
            rating = first(o, "imdb_rate", "imdb_rating", "imdbRating", "rate", "rating", "vote_average")
        )
    }

    fun links(root: Any): List<MediaLink> {
        val out = mutableListOf<MediaLink>()
        fun walk(node: Any?, key: String, parent: JSONObject?) {
            when (node) {
                is JSONObject -> node.keys().forEach { walk(node.opt(it), it, node) }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i), key, parent)
                is String -> {
                    val path = node.substringBefore('?').lowercase()
                    val isAsset = listOf(".jpg", ".jpeg", ".png", ".webp", ".srt", ".vtt").any { path.endsWith(it) }
                    if (node.startsWith("http") && !isAsset && key != "cdn") {
                        val label = parent?.let { first(it, "quality", "resolution", "label", "title", "name") } ?: ""
                        out.add(MediaLink(label.ifEmpty { key }, node))
                    }
                }
            }
        }
        walk(root, "link", null)
        return out.distinctBy { it.url }
    }
}