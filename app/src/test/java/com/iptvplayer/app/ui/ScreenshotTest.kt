package com.iptvplayer.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ApplicationProvider
import com.iptvplayer.app.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Uygulama ekranlarının görüntüsünü app/build/shots/ klasörüne PNG olarak kaydeder.
 * Çalıştır:  ./gradlew :app:testDebugUnitTest --tests '*ScreenshotTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
abstract class ScreenshotBase {

    @get:Rule
    val rule = createEmptyComposeRule()

    protected var activity: MainActivity? = null

    protected fun vm() = androidx.lifecycle.ViewModelProvider(activity!!)[MainViewModel::class.java]

    protected fun goTab(t: Tab) {
        vm().selectTab(t)
        rule.waitForIdle()
    }

    protected fun launch() {
        ActivityScenario.launch(MainActivity::class.java).onActivity { activity = it }
        rule.waitForIdle()
    }

    /** Ekranı (ya da açık iletişim kutusunu) yazılımla çizip PNG kaydeder. */
    protected fun save(@Suppress("UNUSED_PARAMETER") node: SemanticsNodeInteraction?, name: String, dialog: Boolean = false) {
        rule.mainClock.advanceTimeBy(1000)
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(500))
        val view: View = if (dialog) topWindow() else activity!!.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        Canvas(bmp).apply { drawColor(android.graphics.Color.BLACK) }
        view.draw(Canvas(bmp))
        val dir = File("build/shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** En üstteki pencere (açık iletişim kutusu). */
    @Suppress("UNCHECKED_CAST")
    protected fun topWindow(): View {
        val cls = Class.forName("android.view.WindowManagerGlobal")
        val wmg = cls.getMethod("getInstance").invoke(null)
        val f = cls.getDeclaredField("mViews").apply { isAccessible = true }
        return (f.get(wmg) as List<View>).last()
    }

    @Suppress("UNCHECKED_CAST")
    protected fun topWindowCount(): String {
        val cls = Class.forName("android.view.WindowManagerGlobal")
        val wmg = cls.getMethod("getInstance").invoke(null)
        val f = cls.getDeclaredField("mViews").apply { isAccessible = true }
        return (f.get(wmg) as List<View>).joinToString { it.javaClass.simpleName + "@" + it.context.javaClass.simpleName }
    }

    private fun SemanticsNodeInteraction.assertExistsCompat() = fetchSemanticsNode()

    protected fun seed() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val m3u = buildString {
            append("#EXTM3U\n")
            val names = listOf(
                "TRT 1" to "Ulusal", "Haber Global" to "Haber", "Belgesel TV" to "Belgesel", "Spor Arena" to "Spor",
                "Çocuk Kanalı" to "Çocuk", "Müzik Kutusu" to "Müzik", "Sinema 1" to "Film", "Anadolu Haber" to "Haber",
                "Doğa Belgesel" to "Belgesel", "Gündem 24" to "Haber", "Film Plus" to "Film", "Yerel TV" to "Ulusal",
            )
            names.forEachIndexed { i, (n, g) ->
                append("#EXTINF:-1 group-title=\"$g\",$n\nhttp://example.invalid/$i.m3u8\n")
            }
        }
        File(ctx.filesDir, "playlists").mkdirs()
        File(ctx.filesDir, "playlists/p1.m3u").writeText(m3u)
        File(ctx.filesDir, "playlists/p2.m3u").writeText(m3u)
        val arr = JSONArray()
            .put(JSONObject().put("id", "p1").put("name", "Ulusal Kanallar").put("source", "http://x/tr.m3u").put("updatedAt", 1795000000000).put("count", 12))
            .put(JSONObject().put("id", "p2").put("name", "Filmler ve Diziler").put("source", "http://x/vod.m3u").put("updatedAt", 1795000000000).put("count", 1840))
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit()
            .putString("playlists", arr.toString())
            .putStringSet("favorites", setOf("http://example.invalid/2.m3u8"))
            .commit()
        val n = com.iptvplayer.app.data.PlaylistStore(ctx).playlists().size
        check(n == 2) { "seed failed: $n -> " + ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).all }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class PhoneEmptyShot : ScreenshotBase() {
    @Test
    fun phoneEmpty() {
        launch()
        save(rule.onRoot(), "1-telefon-bos")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class PhoneListsShot : ScreenshotBase() {
    @Test
    fun phoneLists() {
        seed()
        launch()
        save(rule.onRoot(), "2-telefon-listeler")
        goTab(Tab.LISTS)
        save(rule.onRoot(), "listelerim-" + (if (activity!!.resources.configuration.screenWidthDp > 700) "tv" else "telefon"))
        rule.onNodeWithText("Ulusal Kanallar", useUnmergedTree = true).performClick()
        rule.waitUntil(5000) { runCatching { rule.onAllNodesWithText("TRT 1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty().also { check(it) } }.isSuccess }
        save(rule.onRoot(), "3-telefon-kanallar")
        rule.onNodeWithText("Belgesel TV", useUnmergedTree = true).performTouchInput { longClick() }
        save(null, "4-telefon-kanal-menusu", dialog = true)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class TvListsShot : ScreenshotBase() {
    @Test
    @Config(qualifiers = "w960dp-h540dp-land-xhdpi")
    fun tvLists() {
        seed()
        launch()
        save(rule.onRoot(), "5-tv-listeler")
        goTab(Tab.LISTS)
        save(rule.onRoot(), "listelerim-" + (if (activity!!.resources.configuration.screenWidthDp > 700) "tv" else "telefon"))
        rule.onNodeWithText("Ulusal Kanallar", useUnmergedTree = true).performClick()
        rule.waitUntil(5000) { runCatching { rule.onAllNodesWithText("TRT 1", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty().also { check(it) } }.isSuccess }
        save(rule.onRoot(), "6-tv-kanallar")
    }
}


/** Yerelde çalışan sahte F-STUDIO sunucusu varsa (STUDIO_TEST_URL) Ses Stüdyosu ekranını çeker. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class StudioShot : ScreenshotBase() {
    @Test
    fun studio() {
        val url = System.getenv("STUDIO_TEST_URL")
        org.junit.Assume.assumeTrue(url != null)
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit()
            .putString("dub_url", url).putString("dub_pass", "gizli123").putString("dub_voice", "benim-sesim").commit()
        launch()
        vm().openStudio()
        rule.waitUntil(15000) { rule.onAllNodesWithText("Kayıtların", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        save(rule.onRoot(), "8-ses-studyosu")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class LiveShot : ScreenshotBase() {
    @Test
    fun live() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, "playlists").mkdirs()
        val m3u = buildString {
            append("#EXTM3U\n")
            listOf("TRT 1" to "General", "TRT Haber" to "News", "A Spor" to "Sports", "TRT Belgesel" to "Documentary",
                "TRT Çocuk" to "Kids", "Kral Pop" to "Music", "Show TV" to "Entertainment", "Halk TV" to "News",
                "TRT 1" to "General", "Yerel TV" to "Undefined").forEachIndexed { i, (n, g) ->
                append("#EXTINF:-1 tvg-id=\"${n.replace(" ", "")}.tr@SD\" group-title=\"$g\",$n (720p)\nhttp://example.invalid/$i.m3u8\n")
            }
        }
        File(ctx.filesDir, "playlists/live_tr.m3u").writeText(m3u)
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit()
            .putString("recent", "http://example.invalid/1.m3u8")
            .putString("broken", "http://example.invalid/9.m3u8 " + System.currentTimeMillis()).commit()
        launch()
        save(rule.onRoot(), "9-ana-ekran")
        goTab(Tab.LIVE)
        rule.waitUntil(8000) { rule.onAllNodesWithText("Türkiye", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        save(rule.onRoot(), "10-canli-tv")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h860dp-xxhdpi")
class FilmsShot : ScreenshotBase() {
    @Test
    fun films() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, "playlists").mkdirs()
        val films = listOf(
            arrayOf("Night of the Living Dead", "1968", "Bilim Kurgu & Korku", "2500000", "4.4", "en"),
            arrayOf("His Girl Friday", "1940", "Komedi", "900000", "4.6", "en"),
            arrayOf("Nosferatu", "1922", "Sessiz Film", "1500000", "4.2", ""),
            arrayOf("Metropolis", "1927", "Sessiz Film", "1200000", "4.7", "de"),
            arrayOf("Yeşilçam Klasiği", "1965", "Klasik Filmler", "40000", "4.1", "tr"),
            arrayOf("Detour", "1945", "Kara Film", "300000", "3.9", "en"),
        )
        val m3u = buildString {
            append("#EXTM3U\n")
            films.forEachIndexed { i, f ->
                append("#EXTINF:-1 group-title=\"${f[2]}\" year=\"${f[1]}\" views=\"${f[3]}\" rating=\"${f[4]}\" votes=\"50\"")
                if (f[5].isNotEmpty()) append(" language=\"${f[5]}\"")
                append(",${f[0]} (${f[1]})\narchive://film$i\n")
            }
        }
        File(ctx.filesDir, "playlists/f1.m3u").writeText(m3u)
        val arr = JSONArray().put(JSONObject().put("id", "f1").put("name", "Filmler").put("source", "archive:films").put("updatedAt", 1795000000000).put("count", films.size))
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("playlists", arr.toString()).commit()
        launch()
        goTab(Tab.FILMS)
        rule.waitUntil(8000) { rule.onAllNodesWithText("Sırala:", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        save(rule.onRoot(), "11-filmler")
        goTab(Tab.HOME)
        rule.waitUntil(8000) { rule.onAllNodesWithText("Oynat", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        save(rule.onRoot(), "12-ana-sayfa")
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class TvHomeShot : ScreenshotBase() {
    @Test
    fun tvHome() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, "playlists").mkdirs()
        val m3u = buildString {
            append("#EXTM3U\n")
            for (i in 1..14) append("#EXTINF:-1 group-title=\"${if (i % 2 == 0) "Komedi" else "Kara Film"}\" year=\"${1930 + i}\" views=\"${100000 * (15 - i)}\" rating=\"4.${i % 9}\" votes=\"40\" language=\"en\",Klasik Film $i (${1930 + i})\narchive://f$i\n")
        }
        File(ctx.filesDir, "playlists/f1.m3u").writeText(m3u)
        val arr = JSONArray().put(JSONObject().put("id", "f1").put("name", "Filmler").put("source", "archive:films").put("updatedAt", 1795000000000).put("count", 14))
        ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE).edit().putString("playlists", arr.toString()).commit()
        launch()
        vm().loadHome()
        rule.waitUntil(8000) { rule.onAllNodesWithText("Oynat", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        save(rule.onRoot(), "13-tv-ana-sayfa")
        rule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasText("Bugün en çok izlenen 10 film"))
        save(rule.onRoot(), "14-tv-top10")
    }
}
