package com.metamovie.app

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Fetches the official paginated movie and series catalogs. Cursor values are
 * committed after every successful page, so WorkManager retries resume safely.
 */
class CatalogArchiveWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("metamovie_catalog_sync", Context.MODE_PRIVATE)
        val initial = readCatalogCache(applicationContext)
        if (initial == null || initial.catalogVersion < 6) return Result.retry()
        var moviePage = prefs.getInt("movie_page", 1)
        var seriesPage = prefs.getInt("series_page", 1)
        var movieLast = prefs.getInt("movie_last", Int.MAX_VALUE)
        var seriesLast = prefs.getInt("series_last", Int.MAX_VALUE)
        return try {
            for (step in 0 until 10) {
                val moviesRemain = moviePage <= movieLast
                val seriesRemain = seriesPage <= seriesLast
                if (!moviesRemain && !seriesRemain) {
                    prefs.edit().putString("status", "دریافت آرشیو کامل شد").apply()
                    return Result.success()
                }
                val kind = when {
                    !moviesRemain -> "series"
                    !seriesRemain -> "movies"
                    moviePage <= seriesPage -> "movies"
                    else -> "series"
                }
                val page = if (kind == "movies") moviePage else seriesPage
                val response = fetchPage(kind, page)
                val old = readCatalogCache(applicationContext)?.films.orEmpty()
                val merged = LinkedHashMap<String, Film>()
                old.forEach { merged["${it.owner}:${it.id}:${it.kind}"] = it }
                response.first.forEach { merged["${it.owner}:${it.id}:${it.kind}"] = it }
                val all = merged.values.toList()
                saveCatalogCache(applicationContext, all, System.currentTimeMillis(), 720)
                if (kind == "movies") {
                    moviePage = page + 1
                    movieLast = response.second
                    prefs.edit().putInt("movie_page", moviePage).putInt("movie_last", movieLast).apply()
                } else {
                    seriesPage = page + 1
                    seriesLast = response.second
                    prefs.edit().putInt("series_page", seriesPage).putInt("series_last", seriesLast).apply()
                }
                prefs.edit().putString(
                    "status",
                    "دریافت پیوسته آرشیو • فیلم‌ها: ${(moviePage - 1).coerceAtLeast(0)} • سریال‌ها: ${(seriesPage - 1).coerceAtLeast(0)} • ${all.size} عنوان ذخیره شد"
                ).apply()
            }
            Result.retry()
        } catch (e: Exception) {
            prefs.edit().putString("status", "توقف موقت دریافت؛ ادامه پس از اتصال دوباره: ${e.message ?: "خطای شبکه"}").apply()
            Result.retry()
        }
    }

    private fun fetchPage(kind: String, page: Int): Pair<List<Film>, Int> {
        val params = listOf(
            "trending" to "6", "genre" to "all", "free" to "1", "country" to "0",
            "persian" to "0", "query" to "", "affiliate" to "1", "imdb" to "", "page" to page.toString()
        ).joinToString("&") { (key, value) ->
            URLEncoder.encode(key, "UTF-8") + "=" + URLEncoder.encode(value, "UTF-8")
        }
        val connection = (URL("https://seeko.film/api/v1/ghost/get/$kind/sort?$params").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 45000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("User-Agent", "MetaMovie-Android/2.0")
        }
        try {
            connection.outputStream.use { it.write(ByteArray(0)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("Upera HTTP $code")
            val root = JSONObject(body)
            if (root.optString("status") != "success") throw IllegalStateException(root.optString("message", "پاسخ نامعتبر آپرا"))
            val data = root.optJSONObject("data") ?: JSONObject()
            val cdn = data.optJSONObject("cdn")
            if (cdn != null) {
                cdnPosterBase = cdn.optString("cdn_poster", cdnPosterBase)
                cdnBackdropBase = cdn.optString("lg_backdrop", cdnBackdropBase)
            }
            val rows = data.optJSONArray(kind) ?: JSONArray()
            val result = ArrayList<Film>()
            for (i in 0 until rows.length()) {
                val item = rows.optJSONObject(i) ?: continue
                val movie = kind == "movies"
                val id = item.optString("id")
                if (id.isBlank() || id == "null") continue
                val title = item.optString("name_fa").takeIf { it.isNotBlank() && it != "null" } ?: item.optString("name")
                result.add(
                    Film(
                        id = id,
                        title = title,
                        originalTitle = item.optString("name"),
                        kind = if (movie) "فیلم" else "سریال",
                        year = item.opt("year")?.toString()?.takeIf { it != "0" && it != "null" } ?: "—",
                        genre = item.optString("genre").replace(",", "، ").ifBlank { "بدون ژانر" },
                        description = item.optString("overview_fa").takeIf { it.isNotBlank() && it != "null" }
                            ?: item.optString("overview").ifBlank { "توضیحی برای این عنوان ثبت نشده است." },
                        rating = item.opt("rate")?.toString()?.takeIf { it != "null" } ?: "—",
                        runtime = item.opt("runtime")?.toString()?.takeIf { it != "null" } ?: "—",
                        posterFile = item.optString("poster"),
                        backdropFile = item.optString("backdrop"),
                        owner = item.optString("owner"),
                        uperaId = item.optString("upera"),
                        seriesId = if (movie) "" else "id:${item.optString("owner").ifBlank { "unknown-owner" }}:$id",
                        season = "",
                        episode = "",
                        dubbed = item.optInt("dubbed") == 1,
                        subtitle = item.optInt("subbed") == 1,
                        country = item.opt("country")?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: "نامشخص"
                    )
                )
            }
            return result to data.optInt("last_page", page)
        } finally {
            connection.disconnect()
        }
    }
}
