package com.iptvplayer.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** F-STUDIO dublaj sunucusu (Colab) ayarları. */
data class DubConfig(
    val pairCode: String = "",
    val url: String = "",
    val password: String = "",
    val voice: String = "",
) {
    val isComplete get() = (pairCode.isNotBlank() || url.isNotBlank()) && password.isNotBlank() && voice.isNotBlank()
}

data class DubVoice(val slug: String, val name: String, val ready: Boolean)

data class VoiceSample(val id: String, val seconds: Double, val score: Int, val warnings: List<String>, val note: String)

data class VoiceProfile(
    val slug: String,
    val name: String,
    val minutes: Double,
    val referenceId: String?,
    val samples: List<VoiceSample>,
    val added: VoiceSample? = null,
)

data class DubStatus(
    val id: String,
    val duration: Double,
    val chunkSec: Double,
    val chunks: Int,
    val ready: Set<Int>,
    val workingOn: Int?,
    val error: String?,
    val done: Boolean,
)

/** Colab'daki F-STUDIO sunucusuyla konuşur. Tüm çağrılar engelleyicidir; IO iş parçacığında çağırın. */
class DubClient(private val cfg: DubConfig) {

    @Volatile
    private var base: String? = null

    val password get() = cfg.password

    /** Sunucu adresi: elle girilmişse o, yoksa eşleşme koduyla ntfy.sh üzerinden bulunur. */
    fun baseUrl(): String {
        base?.let { return it }
        val b = if (cfg.url.isNotBlank()) cfg.url.trim().trimEnd('/') else resolvePairCode()
        base = b
        return b
    }

    private fun resolvePairCode(): String {
        val code = cfg.pairCode.trim().lowercase()
        if (code.isEmpty()) throw IOException("Eşleşme kodu ya da sunucu adresi girilmemiş.")
        val text = get("https://ntfy.sh/fstudio-${URLEncoder.encode(code, "UTF-8")}/json?poll=1&since=48h", auth = false)
        val url = text.lineSequence().filter { it.isNotBlank() }
            .mapNotNull { runCatching { JSONObject(it) }.getOrNull() }
            .filter { it.optString("event") == "message" }
            .map { it.optString("message").trim() }
            .lastOrNull { it.startsWith("https://") }
        return url?.trimEnd('/')
            ?: throw IOException("Bu eşleşme koduyla açık sunucu bulunamadı. Colab'da 2. hücre çalışıyor mu?")
    }

    fun voices(): List<DubVoice> {
        val arr = JSONArray(get("${baseUrl()}/api/voices"))
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            DubVoice(o.getString("slug"), o.getString("name"), o.optBoolean("ready"))
        }
    }

    fun profile(slug: String): VoiceProfile = parseProfile(get("${baseUrl()}/api/voices/${enc(slug)}"))

    fun createProfile(name: String): VoiceProfile =
        parseProfile(post("${baseUrl()}/api/voices", JSONObject().put("name", name).put("consent", true)))

    fun uploadSample(slug: String, wav: java.io.File, note: String): VoiceProfile =
        parseProfile(request("POST", "${baseUrl()}/api/voices/${enc(slug)}/samples?ext=wav&note=${enc(note)}",
            null, true, wav.readBytes(), "audio/wav"))

    fun deleteSample(slug: String, id: String): VoiceProfile =
        parseProfile(request("DELETE", "${baseUrl()}/api/voices/${enc(slug)}/samples/${enc(id)}", null, true))

    fun setReference(slug: String, id: String): VoiceProfile =
        parseProfile(request("POST", "${baseUrl()}/api/voices/${enc(slug)}/reference/${enc(id)}", null, true))

    fun sampleUrl(slug: String, id: String) = "${baseUrl()}/api/voices/${enc(slug)}/samples/${enc(id)}.wav"

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun parseSample(o: JSONObject): VoiceSample {
        val w = o.optJSONArray("warnings") ?: JSONArray()
        return VoiceSample(o.getString("id"), o.optDouble("seconds"), o.optInt("score"),
            List(w.length()) { w.getString(it) }, o.optString("note"))
    }

    private fun parseProfile(text: String): VoiceProfile {
        val o = JSONObject(text)
        val arr = o.getJSONArray("samples")
        return VoiceProfile(
            slug = o.getString("slug"), name = o.getString("name"), minutes = o.optDouble("minutes"),
            referenceId = if (o.isNull("reference_id")) null else o.getString("reference_id"),
            samples = List(arr.length()) { parseSample(arr.getJSONObject(it)) },
            added = o.optJSONObject("added")?.let { parseSample(it) },
        )
    }

    fun start(url: String, userAgent: String?, referrer: String?, positionSec: Double): DubStatus {
        val body = JSONObject().put("url", url).put("voice", cfg.voice).put("position", positionSec)
        userAgent?.let { body.put("user_agent", it) }
        referrer?.let { body.put("referrer", it) }
        return parse(post("${baseUrl()}/api/dub/start", body))
    }

    fun status(id: String): DubStatus = parse(get("${baseUrl()}/api/dub/$id"))

    fun seek(id: String, positionSec: Double): DubStatus =
        parse(post("${baseUrl()}/api/dub/$id/seek", JSONObject().put("position", positionSec)))

    fun chunkUrl(id: String, k: Int) = "${baseUrl()}/api/dub/$id/chunk/$k"

    private fun parse(text: String): DubStatus {
        val o = JSONObject(text)
        val r = o.getJSONArray("ready")
        return DubStatus(
            id = o.getString("id"),
            duration = o.getDouble("duration"),
            chunkSec = o.getDouble("chunk_sec"),
            chunks = o.getInt("chunks"),
            ready = (0 until r.length()).map { r.getInt(it) }.toSet(),
            workingOn = if (o.isNull("working_on")) null else o.getInt("working_on"),
            error = if (o.isNull("error")) null else o.getString("error"),
            done = o.optBoolean("done"),
        )
    }

    private fun get(url: String, auth: Boolean = true) = request("GET", url, null, auth)
    private fun post(url: String, body: JSONObject) = request("POST", url, body.toString(), true)

    private fun request(
        method: String, url: String, body: String?, auth: Boolean,
        raw: ByteArray? = null, rawType: String? = null,
    ): String {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 120_000
            if (auth) c.setRequestProperty("X-Api-Key", cfg.password)
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray()) }
            } else if (raw != null) {
                c.doOutput = true
                c.setFixedLengthStreamingMode(raw.size)
                c.setRequestProperty("Content-Type", rawType ?: "application/octet-stream")
                c.outputStream.use { it.write(raw) }
            }
            val code = try {
                c.responseCode
            } catch (e: IOException) {
                base = null
                throw IOException("Dublaj sunucusuna ulaşılamadı. Colab açık mı? (${e.message})")
            }
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (code == 401) throw IOException("Dublaj sunucusu şifresi hatalı.")
            if (code !in 200..299) {
                if (code == 502 || code == 530 || code == 404 && text.isBlank()) base = null
                val detail = runCatching { JSONObject(text).optString("detail") }.getOrNull()?.ifBlank { null }
                throw IOException(detail ?: "Sunucu hatası (HTTP $code)")
            }
            return text
        } finally {
            c.disconnect()
        }
    }
}
