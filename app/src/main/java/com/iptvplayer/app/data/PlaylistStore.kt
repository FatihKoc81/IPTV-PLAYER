package com.iptvplayer.app.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.zip.GZIPInputStream

/** Listeleri, indirilmiş içeriklerini ve favorileri cihazda saklar. */
class PlaylistStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("iptv", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "playlists").apply { mkdirs() }

    fun playlists(): List<Playlist> {
        val json = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Playlist(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    source = o.getString("source"),
                    updatedAt = o.optLong("updatedAt"),
                    channelCount = o.optInt("count"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun savePlaylists(list: List<Playlist>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject()
                    .put("id", it.id).put("name", it.name).put("source", it.source)
                    .put("updatedAt", it.updatedAt).put("count", it.channelCount)
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, arr.toString()).apply()
    }

    suspend fun add(name: String, source: String): Playlist = withContext(Dispatchers.IO) {
        val text = fetch(source)
        val channels = M3uParser.parse(text)
        if (channels.isEmpty()) throw IOException("Listede hiç kanal bulunamadı. Adresin bir M3U listesi olduğundan emin olun.")
        val p = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifEmpty { guessName(source) },
            source = source.trim(),
            updatedAt = System.currentTimeMillis(),
            channelCount = channels.size,
        )
        file(p.id).writeText(text)
        savePlaylists(playlists() + p)
        p
    }

    suspend fun channels(p: Playlist): List<Channel> = withContext(Dispatchers.IO) {
        val f = file(p.id)
        val text = if (f.exists()) f.readText() else fetch(p.source).also { f.writeText(it) }
        M3uParser.parse(text)
    }

    suspend fun refresh(p: Playlist): Pair<Playlist, List<Channel>> = withContext(Dispatchers.IO) {
        val text = fetch(p.source)
        val channels = M3uParser.parse(text)
        if (channels.isEmpty()) throw IOException("Güncel listede kanal bulunamadı.")
        file(p.id).writeText(text)
        val updated = p.copy(updatedAt = System.currentTimeMillis(), channelCount = channels.size)
        savePlaylists(playlists().map { if (it.id == p.id) updated else it })
        updated to channels
    }

    fun delete(p: Playlist) {
        file(p.id).delete()
        savePlaylists(playlists().filterNot { it.id == p.id })
    }

    fun favorites(): Set<String> = prefs.getStringSet(KEY_FAVORITES, emptySet())!!.toSet()

    fun setFavorites(urls: Set<String>) {
        prefs.edit().putStringSet(KEY_FAVORITES, urls).apply()
    }

    fun updateSource(): String = prefs.getString("update_source", "")!!
    fun setUpdateSource(v: String) = prefs.edit().putString("update_source", v.trim()).apply()

    fun dubConfig() = DubConfig(
        pairCode = prefs.getString("dub_pair", "")!!,
        url = prefs.getString("dub_url", "")!!,
        password = prefs.getString("dub_pass", "")!!,
        voice = prefs.getString("dub_voice", "")!!,
    )

    fun setDubConfig(c: DubConfig) {
        prefs.edit().putString("dub_pair", c.pairCode.trim()).putString("dub_url", c.url.trim())
            .putString("dub_pass", c.password).putString("dub_voice", c.voice.trim()).apply()
    }

    private fun file(id: String) = File(dir, "$id.m3u")

    private fun fetch(source: String): String {
        val src = source.trim()
        if (src == ArchiveSource.SOURCE) return ArchiveSource.buildM3u()
        val input: InputStream = when {
            src.startsWith("http://", true) || src.startsWith("https://", true) -> openHttp(src)
            src.startsWith("content://") || src.startsWith("file://") ->
                context.contentResolver.openInputStream(Uri.parse(src))
                    ?: throw IOException("Dosya açılamadı")
            else -> throw IOException("Geçersiz adres. http:// veya https:// ile başlamalı.")
        }
        return input.use { stream ->
            val buffered = BufferedInputStream(stream)
            buffered.mark(2)
            val b1 = buffered.read()
            val b2 = buffered.read()
            buffered.reset()
            // .m3u.gz gibi sıkıştırılmış listeler
            val real = if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(buffered) else buffered
            real.readBytes().toString(Charsets.UTF_8)
        }
    }

    private fun openHttp(start: String): InputStream {
        var url = start
        repeat(6) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", USER_AGENT)
            val code = c.responseCode
            if (code in 300..399) {
                val location = c.getHeaderField("Location") ?: throw IOException("Yönlendirme hatası")
                url = URL(URL(url), location).toString()
                c.disconnect()
            } else if (code in 200..299) {
                return c.inputStream
            } else {
                c.disconnect()
                throw IOException("Sunucu hata döndürdü (HTTP $code)")
            }
        }
        throw IOException("Çok fazla yönlendirme")
    }

    private fun guessName(source: String): String {
        if (source == ArchiveSource.SOURCE) return "Film Arşivi"
        val last = Uri.parse(source).lastPathSegment?.substringAfterLast('/')
        return last?.substringBeforeLast('.')?.ifBlank { null } ?: Uri.parse(source).host ?: "Liste"
    }

    companion object {
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) IPTVPlayer/1.0"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_FAVORITES = "favorites"
    }
}
