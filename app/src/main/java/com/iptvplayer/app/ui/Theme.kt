package com.iptvplayer.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

val Background = Color(0xFF0A0D14)
val SurfaceColor = Color(0xFF151A24)
val Accent1 = Color(0xFF38BDF8)   // camgöbeği
val Accent2 = Color(0xFF8B5CF6)   // mor
val AccentGradient = Brush.linearGradient(listOf(Accent1, Accent2))
val BackgroundGradient = Brush.verticalGradient(listOf(Color(0xFF111827), Background, Background))
val Muted = Color(0xFF94A3B8)

private val colors = darkColorScheme(
    primary = Accent1,
    onPrimary = Color(0xFF04131C),
    secondary = Accent2,
    background = Background,
    surface = SurfaceColor,
    surfaceVariant = Color(0xFF1E2532),
    onSurface = Color(0xFFE5E7EB),
)

@Composable
fun IptvTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, content = content)
}

/**
 * Hem dokunmatik hem kumanda (D-pad) ile kullanılabilen kart.
 * Odaklanınca büyür ve çerçevesi parlar; TV'de nerede olduğunuzu gösterir.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.tvCard(
    selected: Boolean = false,
    outline: Boolean = true,
    shape: Shape = RoundedCornerShape(16.dp),
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "scale")
    val borderColor = when {
        focused -> MaterialTheme.colorScheme.primary
        selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
        outline -> Color.White.copy(alpha = 0.07f)
        else -> Color.Transparent
    }
    return this
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .onFocusChanged { focused = it.isFocused }
        .border(if (focused) 3.dp else 1.dp, borderColor, shape)
        .clip(shape)
        .combinedClickable(onLongClick = onLongClick, onClick = onClick)
}
