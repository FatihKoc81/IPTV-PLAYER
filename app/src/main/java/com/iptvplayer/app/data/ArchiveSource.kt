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
    fun buildM3u(maxItems: Int = 6000): String {
        val q = "mediatype:movies AND collection:(" + GENRES.keys.joinToString(" OR ") + ")"
        val sb = StringBuilder("#EXTM3U\n")
        var page = 1
        var count = 0
        val seen = HashSet<String>()
        while (count < maxItems) {
            val url = "https://archive.org/advancedsearch.php?q=${enc(q)}" +
                "&fl[]=identifier&fl[]=title&fl[]=year&fl[]=collection&sort[]=${enc("downloads desc")}" +
                "&rows=1000&page=$page&output=json"
            val docs = JSONObject(get(url)).getJSONObject("response").getJSONArray("docs")
            if (docs.length() == 0) break
            count += appendDocs(docs, sb, seen, maxItems - count)
            page++
        }
        if (count == 0) throw IOException("Film arşivine ulaşılamadı.")
        return sb.toString()
    }

    /** advancedsearch "docs" dizisini M3U satırlarına çevirir; eklenen sayıyı döndürür. */
    fun appendDocs(docs: JSONArray, sb: StringBuilder, seen: MutableSet<String>, limit: Int): Int {
        var n = 0
        for (i in 0 until docs.length()) {
            if (n >= limit) break
            val d = docs.getJSONObject(i)
            val id = d.optString("identifier")
            if (id.isBlank() || !seen.add(id)) continue
            val title = d.optString("title").ifBlank { id }.replace(',', ' ').replace('\n', ' ').trim()
            val year = d.opt("year")?.toString()?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            val group = genreOf(d.opt("collection"))
            val name = if (year != null) "$title ($year)" else title
            sb.append("#EXTINF:-1 tvg-logo=\"https://archive.org/services/img/$id\" group-title=\"$group\",$name\n")
            sb.append(SCHEME).append(id).append('\n')
            n++
        }
        return n
    }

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
