from pathlib import Path

api = Path("app/src/main/java/com/metamovie/app/Api.kt")
s = api.read_text(encoding="utf-8")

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
new = """        val episodes = if (!title.isSeries) emptyList() else Json.episodes(root)
"""
if old not in s:
    raise SystemExit("Episode parser source did not match; refusing to patch")
s = s.replace(old, new, 1)

needle = """    fun first(o: JSONObject, vararg keys: String): String {"""
helper = """    /**
     * Extract episodes only from explicit episode records. Generic "number"
     * fields are intentionally ignored because nested metadata may contain
     * unrelated numbers and corrupt only some seasons.
     */
    fun episodes(root: Any): List<Episode> {
        val found = mutableListOf<Episode>()

        fun intField(o: JSONObject, vararg keys: String): Int? {
            for (key in keys) {
                val value = o.opt(key)
                val parsed = when (value) {
                    is Number -> value.toInt()
                    is String -> value.trim().toIntOrNull()
                    else -> null
                }
                if (parsed != null) return parsed
            }
            return null
        }

        fun walk(node: Any?, inheritedSeason: Int?, inEpisodeCollection: Boolean) {
            when (node) {
                is JSONObject -> {
                    val ownSeason = intField(
                        node, "season_number", "seasonNumber", "season_no", "seasonNo", "season"
                    ) ?: inheritedSeason
                    val id = first(node, "id", "episode_id", "episodeId")
                    val number = intField(
                        node, "episode_number", "episodeNumber", "episode_no",
                        "episodeNo", "ep_number", "episode"
                    )
                    val hasExplicitEpisodeNumber =
                        node.has("episode_number") || node.has("episodeNumber") ||
                        node.has("episode_no") || node.has("episodeNo") ||
                        node.has("ep_number") || node.has("episode")

                    if ((inEpisodeCollection || hasExplicitEpisodeNumber) &&
                        id.isNotBlank() && number != null && number > 0 &&
                        ownSeason != null && ownSeason > 0
                    ) {
                        val name = first(
                            node, "name_fa", "title_fa", "episode_name_fa",
                            "episode_title_fa", "episode_name", "name", "title"
                        )
                        found.add(Episode(id, ownSeason, number, name))
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val child = node.opt(key)
                        val isEpisodeList = key.equals("episodes", true) ||
                            key.equals("episode_list", true) ||
                            key.equals("series_episodes", true)
                        walk(child, ownSeason, inEpisodeCollection || isEpisodeList)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i), inheritedSeason, inEpisodeCollection)
                    }
                }
            }
        }

        walk(root, null, false)
        return found.distinctBy { it.id }
            .sortedWith(compareBy<Episode> { it.season }.thenBy { it.number }.thenBy { it.id })
    }

"""
if needle not in s:
    raise SystemExit("Could not locate Json.first insertion point")
s = s.replace(needle, helper + needle, 1)

old_links = """    suspend fun links(id: String, type: String): List<MediaLink> {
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
new_links = """    suspend fun links(id: String, type: String): List<MediaLink> {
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
if old_links not in s:
    raise SystemExit("Links function source did not match; refusing to patch")
s = s.replace(old_links, new_links, 1)

old_filter = """        return out.distinctBy { it.url }
"""
new_filter = """        val allowed = listOf("480", "720", "1080", "hq_1080")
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
if old_filter not in s:
    raise SystemExit("Link filter source did not match; refusing to patch")
s = s.replace(old_filter, new_filter, 1)
api.write_text(s, encoding="utf-8")

detail = Path("app/src/main/java/com/metamovie/app/Detail.kt")
d = detail.read_text(encoding="utf-8")
old_label = """                    ) { Text("قسمت ${e.number}", color = Color.White) }"""
new_label = """                    ) {
                        Text(
                            e.name.ifBlank { "قسمت ${e.number}" },
                            color = Color.White
                        )
                    }"""
if old_label not in d:
    raise SystemExit("Episode label source did not match; refusing to patch")
d = d.replace(old_label, new_label, 1)
detail.write_text(d, encoding="utf-8")
