package com.iptvplayer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.iptvplayer.app.ui.App
import com.iptvplayer.app.ui.Background
import com.iptvplayer.app.ui.IptvTheme
import com.iptvplayer.app.ui.MainViewModel

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private var lastBackAt = 0L

    /** Geri tuşu her yerde aynı çalışsın (arama kutusu, menüler, TV kumandası): bir önceki ekrana döner. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK || event.keyCode == android.view.KeyEvent.KEYCODE_ESCAPE) {
            if (event.action == android.view.KeyEvent.ACTION_UP && !event.isCanceled) {
                if (!vm.back()) {
                    val now = System.currentTimeMillis()
                    if (now - lastBackAt < 2500) finish()
                    else {
                        lastBackAt = now
                        android.widget.Toast.makeText(this, "Çıkmak için tekrar Geri'ye bas", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }
            return true
        }
        // Kumanda (2026-11-30): ekranda hiçbir şey seçili değilken ok/OK tuşu boşa gitmesin;
        // aşağı ok ilk sıranın ilk filmine, diğerleri büyük filmin Oynat düğmesine götürür
        // Üst bardan aşağı ok: her zaman büyük filme (ana sayfa) ya da ilk kanala (Canlı TV) iner
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN &&
            com.iptvplayer.app.ui.TvFocus.navFocused && vm.details == null && !vm.searchOpen && com.iptvplayer.app.ui.TvFocus.navDown()) return true
        if (event.action == android.view.KeyEvent.ACTION_DOWN && !com.iptvplayer.app.ui.TvFocus.anyFocus) {
            val down = event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN
            val nav = down || event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP || event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT ||
                event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT || event.keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                event.keyCode == android.view.KeyEvent.KEYCODE_ENTER
            if (nav && com.iptvplayer.app.ui.TvFocus.recover(down)) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Pencere odağı gelince (açılış / geri dönüş) seçici büyük filme
        if (hasFocus && vm.details == null && !vm.searchOpen && !vm.settingsOpen)
            window.decorView.postDelayed({ com.iptvplayer.app.ui.TvFocus.recover(false) }, 250)
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_SEARCH || keyCode == android.view.KeyEvent.KEYCODE_VOICE_ASSIST) {
            vm.startVoiceSearch()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        vm.onPause()
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IptvTheme {
                Surface(Modifier.fillMaxSize(), color = Background) {
                    Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = Background) {
                        App(vm)
                    }
                }
            }
        }
    }
}
