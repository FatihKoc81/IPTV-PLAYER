package com.iptvplayer.app.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iptvplayer.app.ui.tvCard
import kotlinx.coroutines.delay

/** Oynatıcı ekranının durumu (aktivite günceller, arayüz okur). */
class ControlsState {
    var visible by mutableStateOf(true)
    var playing by mutableStateOf(false)
    var buffering by mutableStateOf(false)
    var live by mutableStateOf(false)
    var position by mutableLongStateOf(0L)
    var duration by mutableLongStateOf(0L)
    var title by mutableStateOf("")
    var subtitle by mutableStateOf("")
    var chips by mutableStateOf<List<String>>(emptyList())
    var hasPrev by mutableStateOf(false)
    var hasNext by mutableStateOf(false)
    var speed by mutableFloatStateOf(1f)
    var zoom by mutableStateOf(false)
    /** Çift dokunma geri bildirimi: -1 sol, 1 sağ, 0 yok */
    var seekSide by mutableStateOf(0)
    var seekText by mutableStateOf("")
    var seekTick by mutableLongStateOf(0L)
    var lastInteraction by mutableLongStateOf(System.currentTimeMillis())
    fun touch() { lastInteraction = System.currentTimeMillis() }
}

interface ControlsActions {
    fun playPause()
    fun seekBy(ms: Long)
    fun seekTo(ms: Long)
    fun prev()
    fun next()
    fun cycleSpeed()
    fun toggleZoom()
}

private fun fmt(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
fun PlayerControls(st: ControlsState, act: ControlsActions) {
    val playFocus = remember { FocusRequester() }

    // Oynarken 4 sn dokunulmazsa gizle
    LaunchedEffect(st.visible, st.lastInteraction, st.playing) {
        if (st.visible && st.playing) {
            delay(4000)
            if (System.currentTimeMillis() - st.lastInteraction >= 3900) st.visible = false
        }
    }
    LaunchedEffect(st.seekTick) { if (st.seekSide != 0) { delay(700); st.seekSide = 0 } }
    LaunchedEffect(st.visible) { if (st.visible) runCatching { playFocus.requestFocus() } }

    BoxWithConstraints(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(
                onTap = { st.visible = !st.visible; st.touch() },
                onDoubleTap = { o ->
                    if (!st.live) {
                        if (o.x < size.width / 2f) act.seekBy(-15_000) else act.seekBy(15_000)
                    }
                },
            )
        }
    ) {
        val tv = maxWidth >= 720.dp

        // Çift dokunma göstergesi (sol / sağ yarım daire)
        if (st.seekSide != 0) {
            Box(
                Modifier.fillMaxHeight().width(maxWidth * 0.38f)
                    .align(if (st.seekSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .clip(if (st.seekSide < 0) RoundedCornerShape(topEnd = 400.dp, bottomEnd = 400.dp) else RoundedCornerShape(topStart = 400.dp, bottomStart = 400.dp))
                    .background(Color.White.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (st.seekSide < 0) "◀◀◀" else "▶▶▶", color = Color.White, fontSize = 18.sp)
                    Text(st.seekText, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (st.buffering) CircularProgressIndicator(Modifier.align(Alignment.Center).size(56.dp), color = Color.White, strokeWidth = 4.dp)

        AnimatedVisibility(st.visible, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // Üst: başlık
                Column(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                        .padding(horizontal = if (tv) 48.dp else 18.dp, vertical = if (tv) 30.dp else 16.dp)
                ) {
                    Text(st.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (tv) 28.sp else 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (st.subtitle.isNotBlank()) Text(st.subtitle, color = Color.White.copy(alpha = 0.75f), fontSize = if (tv) 16.sp else 13.sp, maxLines = 1)
                }
                // Alt: zaman çubuğu + düğmeler
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                        .padding(horizontal = if (tv) 48.dp else 14.dp, vertical = if (tv) 24.dp else 10.dp)
                ) {
                    if (st.live) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFFF0033)))
                            Spacer(Modifier.width(6.dp))
                            Text("CANLI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth()) {
                            Text(fmt(st.position), color = Color.White, fontSize = 13.sp)
                            Spacer(Modifier.weight(1f))
                            Text(fmt(st.duration), color = Color.White, fontSize = 13.sp)
                        }
                        SeekBar(st, act)
                    }
                    Spacer(Modifier.height(if (tv) 14.dp else 8.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        // Sol: bilgi etiketleri
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            st.chips.take(if (tv) 3 else 1).forEach { c ->
                                Text(c, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 6.dp))
                            }
                        }
                        // Orta: önceki / oynat / sonraki
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            RoundButton(Icons.Rounded.SkipPrevious, "Önceki", 44.dp, enabled = st.hasPrev) { act.prev(); st.touch() }
                            Box(
                                Modifier.size(if (tv) 64.dp else 58.dp).focusRequester(playFocus)
                                    .tvCard(outline = false, shape = CircleShape) { act.playPause(); st.touch() }
                                    .background(Color.White),
                                contentAlignment = Alignment.Center,
                            ) { Icon(if (st.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Oynat/Duraklat", tint = Color.Black, modifier = Modifier.size(34.dp)) }
                            RoundButton(Icons.Rounded.SkipNext, "Sonraki", 44.dp, enabled = st.hasNext) { act.next(); st.touch() }
                        }
                        // Sağ: hız, ekran oranı
                        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                            Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                if (!st.live) PillIcon(Icons.Rounded.Speed, if (st.speed == 1f) "Hız" else "${st.speed}x") { act.cycleSpeed(); st.touch() }
                                PillIcon(Icons.Rounded.AspectRatio, if (st.zoom) "Doldur" else "Sığdır") { act.toggleZoom(); st.touch() }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, desc: String, size: androidx.compose.ui.unit.Dp, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(size).tvCard(outline = false, shape = CircleShape) { if (enabled) onClick() }
            .background(Color.White.copy(alpha = if (enabled) 0.18f else 0.06f)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = Color.White.copy(alpha = if (enabled) 1f else 0.35f)) }
}

@Composable
private fun PillIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.tvCard(outline = false, shape = CircleShape, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

/** YouTube tarzı ilerleme çubuğu: kırmızı ilerleme, yuvarlak tutamak; dokun/sürükle veya kumandayla 15 sn. */
@Composable
private fun SeekBar(st: ControlsState, act: ControlsActions) {
    var focused by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val frac = dragFraction ?: if (st.duration > 0) (st.position.toFloat() / st.duration).coerceIn(0f, 1f) else 0f
    BoxWithConstraints(
        Modifier.fillMaxWidth().height(28.dp)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionLeft -> { act.seekBy(-15_000); st.touch(); true }
                    Key.DirectionRight -> { act.seekBy(15_000); st.touch(); true }
                    else -> false
                }
            }
            .then(Modifier.tvCard(outline = false, shape = RoundedCornerShape(4.dp)) { })
            .pointerInput(st.duration) {
                detectTapGestures { o -> if (st.duration > 0) { act.seekTo((o.x / size.width * st.duration).toLong()); st.touch() } }
            }
            .pointerInput(st.duration) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> dragFraction = (o.x / size.width).coerceIn(0f, 1f); st.touch() },
                    onHorizontalDrag = { ch, _ -> dragFraction = (ch.position.x / size.width).coerceIn(0f, 1f); st.touch() },
                    onDragEnd = { dragFraction?.let { act.seekTo((it * st.duration).toLong()) }; dragFraction = null },
                    onDragCancel = { dragFraction = null },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val h = if (focused || dragFraction != null) 6.dp else 4.dp
        Box(Modifier.fillMaxWidth().height(h).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)))
        Box(Modifier.fillMaxWidth(frac).height(h).clip(CircleShape).background(Color(0xFFFF0033)))
        val thumb = if (focused || dragFraction != null) 16.dp else 12.dp
        Box(Modifier.offset(x = maxWidth * frac - thumb / 2).size(thumb).clip(CircleShape).background(Color(0xFFFF0033)))
    }
}
