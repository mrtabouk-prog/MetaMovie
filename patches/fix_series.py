from pathlib import Path

p = Path("app/src/main/java/com/metamovie/app/Api.kt")
s = p.read_text(encoding="utf-8")

old = """        val episodes = if (!title.isSeries) emptyList() else all.mapNotNull { o ->
            val id = o.optString("id")
            val number = Json.first(o, "episode_number", "episode", "number").toIntOrNull()
            if (id.isEmpty() || id == title.id || number == null) null
            else Episode(
                id,
                Json.first(o, "season_number", "season").toIntOrNull() ?: 1,
                number,
                Json.first(o, "name_fa", "title_fa", "name", "title")
            )
        }.distinctBy { it.id }.sortedWith(compareBy({ it.season }, { it.number }))
"""
new = """        val episodes = if (!title.isSeries) emptyList() else all.mapNotNull { o ->
            val id = Json.first(o, "id", "episode_id", "episodeId")
            val number = Json.first(
                o, "episode_number", "episodeNumber", "episode_no", "episodeNo",
                "episode_num", "ep_num", "episode", "number", "number_episode"
            ).toIntOrNull()
            val seasonNumber = Json.first(
                o, "season_number", "seasonNumber", "season_no", "seasonNo", "season"
            ).toIntOrNull() ?: 1
            if (id.isEmpty() || id == title.id || number == null || number <= 0 || seasonNumber <= 0) null
            else Episode(
                id, seasonNumber, number,
                Json.first(o, "name_fa", "title_fa", "episode_name", "name", "title")
            )
        }.distinctBy { it.season to it.number }
            .sortedWith(compareBy<Episode>({ it.season }, { it.number }))
"""
if old not in s:
    raise SystemExit("Episode parser source did not match; refusing to patch")
s = s.replace(old, new, 1)

old = """    suspend fun links(id: String, type: String): List<MediaLink> {
        val text = call(
            "/ghost/get/getaffiliatelinks",
            mapOf("id" to id, "type" to type, "ref" to BuildConfig.API_REF, "traffic" to "1", "token" to ""),
            true
        )
        val links = Json.links(parse(text))
        if (links.isEmpty()) throw ApiException("لینکی برای این عنوان دریافت نشد", text.take(1500))
        return links
    }
"""
new = """    suspend fun links(id: String, type: String): List<MediaLink> {
        val params = mapOf("id" to id, "ref" to BuildConfig.API_REF, "traffic" to "1", "token" to "")
        val text = try {
            call("/ghost/get/getaffiliatelinks", params + ("type" to type), true)
        } catch (e: ApiException) {
            // Some provider deployments expose episode links under the series type.
            if (type != "episode" || !e.message.orEmpty().contains("404")) throw e
            call("/ghost/get/getaffiliatelinks", params + ("type" to "series"), true)
        }
        val links = Json.links(parse(text))
        if (links.isEmpty()) throw ApiException("لینکی برای این عنوان دریافت نشد", text.take(1500))
        return links
    }
"""
if old not in s:
    raise SystemExit("Links function source did not match; refusing to patch")
s = s.replace(old, new, 1)

old = """        return out.distinctBy { it.url }
"""
new = """        val allowed = listOf("480", "720", "1080", "hq_1080")
        val filtered = out.mapNotNull { link ->
            val label = link.label.lowercase().replace(" ", "").replace("-", "_")
            val quality = when {
                label.contains("hq_1080") || label.contains("hq1080") -> "hq_1080"
                Regex("(^|[^0-9])1080([^0-9]|$)").containsMatchIn(label) -> "1080"
                Regex("(^|[^0-9])720([^0-9]|$)").containsMatchIn(label) -> "720"
                Regex("(^|[^0-9])480([^0-9]|$)").containsMatchIn(label) -> "480"
                else -> null
            } ?: return@mapNotNull null
            MediaLink(link.label, link.url) to quality
        }
        return filtered.distinctBy { it.second }
            .sortedBy { allowed.indexOf(it.second) }.map { it.first }
"""
if old not in s:
    raise SystemExit("Link filter source did not match; refusing to patch")
s = s.replace(old, new, 1)
p.write_text(s, encoding="utf-8")
