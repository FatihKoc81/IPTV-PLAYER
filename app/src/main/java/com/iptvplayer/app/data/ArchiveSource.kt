package com.iptvplayer.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Internet Archive (archive.org) telif süresi dolmuş / kamu malı film arşivi.
 * Liste "archive://<kimlik>" adresleriyle M3U olarak üretilir; gerçek video adresi
 * oynatma anında bulunur (binlerce film için binlerce istek atmamak için).
 */
object ArchiveSource {
    const val SOURCE = "archive:films"
    const val SOURCE_SERIES = "archive:series"
    private const val SERIES_COLLECTIONS = "classic_tv"
    const val SCHEME = "archive://"

    private val GENRES = linkedMapOf(
        "Film_Noir" to "Kara Film",
        "SciFi_Horror" to "Bilim Kurgu & Korku",
        "comedy_films" to "Komedi",
        "classic_cartoons" to "Çizgi Film",
        "silent_films" to "Sessiz Film",
        "feature_films" to "Klasik Filmler",
    )

    fun isArchive(url: String) = url.startsWith(SCHEME)

    /** Arşivdeki filmleri (en çok izlenenden aza) M3U metni olarak döndürür. */
    /** Dizi aramaları: biri boş dönerse sıradaki denenir. */
    private val SERIES_QUERIES = listOf(
        "mediatype:movies AND collection:(classic_tv OR classic_tv_1950s OR classic_tv_1960s OR television)",
        "mediatype:movies AND subject:(\"tv series\" OR \"television series\" OR \"tv show\" OR sitcom)",
        "mediatype:movies AND title:(episode) AND collection:(moviesandfilms OR opensource_movies)",
    )

    fun buildM3u(maxItems: Int = 6000, series: Boolean = false): String {
        if (series) {
            var last: Exception? = null
            for (q in SERIES_QUERIES) {
                try {
                    return buildFor(q, maxItems, true)
                } catch (e: Exception) {
                    last = e
                }
            }
            throw IOException("Dizi arşivi boş geldi ya da ulaşılamadı. (${last?.message})")
        }
        return buildFor("mediatype:movies AND collection:(" + GENRES.keys.joinToString(" OR ") + ") AND NOT collection:($SERIES_COLLECTIONS)", maxItems, false)
    }

    private fun buildFor(q: String, maxItems: Int, series: Boolean): String {
        val sb = StringBuilder("#EXTM3U\n")
        var page = 1
        var count = 0
        val seen = HashSet<String>()
        while (count < maxItems) {
            val url = "https://archive.org/advancedsearch.php?q=${enc(q)}" +
                "&fl[]=identifier&fl[]=title&fl[]=year&fl[]=collection&fl[]=downloads&fl[]=avg_rating&fl[]=num_reviews&fl[]=language" +
                "&sort[]=${enc("downloads desc")}" +
                "&rows=1000&page=$page&output=json"
            val docs = JSONObject(get(url)).getJSONObject("response").getJSONArray("docs")
            if (docs.length() == 0) break
            count += appendDocs(docs, sb, seen, maxItems - count, series)
            page++
        }
        if (count == 0) throw IOException(if (series) "Bu aramada dizi bulunamadı." else "Film arşivine ulaşılamadı.")
        return sb.toString()
    }

    /** advancedsearch "docs" dizisini M3U satırlarına çevirir; eklenen sayıyı döndürür. */
    fun appendDocs(docs: JSONArray, sb: StringBuilder, seen: MutableSet<String>, limit: Int, series: Boolean = false): Int {
        var n = 0
        for (i in 0 until docs.length()) {
            if (n >= limit) break
            val d = docs.getJSONObject(i)
            val id = d.optString("identifier")
            if (id.isBlank() || !seen.add(id)) continue
            val title = d.optString("title").ifBlank { id }.replace(',', ' ').replace('\n', ' ').replace('"', '\'').trim()
            val year = d.opt("year")?.toString()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            val group = if (series) seriesName(title) else genreOf(d.opt("collection"))
            val name = if (year != null && !series) "$title ($year)" else title
            val attrs = StringBuilder()
            attrs.append(" tvg-logo=\"https://archive.org/services/img/$id\" group-title=\"$group\"")
            year?.let { attrs.append(" year=\"$it\"") }
            d.optLong("downloads", -1).takeIf { it >= 0 }?.let { attrs.append(" views=\"$it\"") }
            d.optDouble("avg_rating").takeIf { !it.isNaN() }?.let { attrs.append(" rating=\"$it\"") }
            d.optInt("num_reviews", 0).takeIf { it > 0 }?.let { attrs.append(" votes=\"$it\"") }
            languageCode(d.opt("language"))?.let { attrs.append(" language=\"$it\"") }
            sb.append("#EXTINF:-1").append(attrs).append(",").append(name).append('\n')
            sb.append(SCHEME).append(id).append('\n')
            n++
        }
        return n
    }

    /** "The Lucy Show - Episode 12" -> "The Lucy Show" */
    fun seriesName(title: String): String {
        val t = title.trim()
        val cut = Regex("""\s*[:|]\s+|\s+[-–]\s+|\s+(S\d{1,2}\s*E\d{1,3}|Season\s+\d+|Episode\s+\d+|Ep\.?\s*\d+|#\d+)""", RegexOption.IGNORE_CASE)
            .find(t)?.range?.first
        val name = (if (cut != null && cut > 2) t.substring(0, cut) else t).trim().trimEnd('-', ':', ',').trim()
        return name.ifBlank { "Diğer" }
    }

    /** Arşivin dil alanı -> iki harfli kod ("English", "eng", ["English"] -> "en"). */
    fun languageCode(v: Any?): String? {
        val raw = when (v) {
            is JSONArray -> if (v.length() > 0) v.optString(0) else null
            null -> null
            else -> v.toString()
        }?.trim()?.lowercase() ?: return null
        return LANGS.entries.firstOrNull { (_, names) -> raw in names || names.any { raw.startsWith(it) } }?.key
    }

    private val LANGS = linkedMapOf(
        "tr" to listOf("tr", "tur", "turkish", "türkçe"), "en" to listOf("en", "eng", "english"),
        "fr" to listOf("fr", "fre", "fra", "french"), "de" to listOf("de", "ger", "deu", "german"),
        "it" to listOf("it", "ita", "italian"), "es" to listOf("es", "spa", "spanish"),
        "ru" to listOf("ru", "rus", "russian"), "ja" to listOf("ja", "jpn", "japanese"),
        "zh" to listOf("zh", "chi", "zho", "chinese"), "pt" to listOf("pt", "por", "portuguese"),
        "sv" to listOf("sv", "swe", "swedish"), "nl" to listOf("nl", "dut", "nld", "dutch"),
        "ar" to listOf("ar", "ara", "arabic"), "hi" to listOf("hi", "hin", "hindi"),
    )

    private fun genreOf(c: Any?): String {
        val cols = when (c) {
            is JSONArray -> List(c.length()) { c.optString(it) }
            null -> emptyList()
            else -> listOf(c.toString())
        }
        return GENRES.entries.firstOrNull { it.key in cols }?.value ?: "Klasik Filmler"
    }

    /** archive://kimlik -> oynatılabilir mp4 adresi. */
    fun resolve(url: String): String {
        val id = url.removePrefix(SCHEME)
        return pickFile(id, get("https://archive.org/metadata/${enc(id)}/files"))
    }

    fun pickFile(id: String, json: String): String {
        val files = JSONObject(json).optJSONArray("result") ?: throw IOException("Film bulunamadı.")
        data class F(val name: String, val format: String, val size: Long)
        val list = List(files.length()) { files.getJSONObject(it) }.map {
            F(it.optString("name"), it.optString("format"), it.optString("size").toLongOrNull() ?: 0L)
        }
        val video = list.filter { it.name.endsWith(".mp4", true) || it.name.endsWith(".m4v", true) }
        val best = video.filter { it.format.contains("h.264", true) || it.format.contains("MPEG4", true) }
            .maxByOrNull { it.size }
            ?: video.maxByOrNull { it.size }
            ?: list.filter { it.name.endsWith(".mkv", true) || it.name.endsWith(".webm", true) }.maxByOrNull { it.size }
            ?: throw IOException("Bu filmin oynatılabilir bir video dosyası yok.")
        return "https://archive.org/download/${enc(id)}/" + best.name.split('/').joinToString("/") { enc(it) }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", PlaylistStore.USER_AGENT)
            if (c.responseCode !in 200..299) throw IOException("archive.org hata döndürdü (HTTP ${c.responseCode})")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }
}
