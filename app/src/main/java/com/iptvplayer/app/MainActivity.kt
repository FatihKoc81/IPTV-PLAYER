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
        return super.dispatchKeyEvent(event)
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
