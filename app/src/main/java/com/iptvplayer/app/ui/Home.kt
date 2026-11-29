package com.iptvplayer.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.iptvplayer.app.data.ArchiveSource
import com.iptvplayer.app.data.Channel
import com.iptvplayer.app.data.M3uParser
import com.iptvplayer.app.data.Playlist
import com.iptvplayer.app.player.PlayerActivity
import com.iptvplayer.app.update.Updater

private val TAB_ICONS: Map<Tab, ImageVector> = mapOf(
    Tab.HOME to Icons.Rounded.Home,
    Tab.LIVE to Icons.Rounded.LiveTv,
    Tab.FILMS to Icons.Rounded.Movie,
    Tab.SERIES to Icons.Rounded.VideoLibrary,
    Tab.LISTS to Icons.Rounded.ViewList,
)

/** Uygulama iskeleti: telefonda alt menü, TV/tablette sol menü. */
@Composable
fun App(vm: MainViewModel) {
    var showSettings by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }

    if (vm.showStudio) {
        VoiceStudioScreen(vm) { showSettings = true }
    } else {
        BackHandler(enabled = vm.tab != Tab.HOME) { vm.back() }
        BoxWithConstraints(Modifier.fillMaxSize().background(Background)) {
            val wide = maxWidth >= 720.dp
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    SideRail(vm, onSettings = { showSettings = true }, onHelp = { showHelp = true })
                    Box(Modifier.weight(1f).fillMaxHeight()) { TabContent(vm, wide, { showSettings = true }, { showHelp = true }) }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { TabContent(vm, wide, { showSettings = true }, { showHelp = true }) }
                    BottomBar(vm)
                }
            }
        }
    }

    if (showSettings) DubSettingsDialog(vm) { showSettings = false; if (vm.showStudio) vm.loadStudio() }
    if (showHelp) HelpDialog(vm) { showHelp = false }
    vm.updateMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.updateMessage = null },
            confirmButton = { TextButton(onClick = { vm.updateMessage = null }) { Text("Tamam") } },
            title = { Text("Güncelleme") },
            text = { Text(msg) },
        )
    }
    vm.message?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.message = null },
            confirmButton = { TextButton(onClick = { vm.message = null }) { Text("Tamam") } },
            text = { Text(msg) },
        )
    }
}

@Composable
private fun TabContent(vm: MainViewModel, wide: Boolean, openSettings: () -> Unit, openHelp: () -> Unit) {
    val open = vm.openPlaylist
    when (vm.tab) {
        Tab.HOME -> HomeScreen(vm, wide, openSettings, openHelp)
        Tab.LISTS -> if (open != null) ChannelsScreen(vm, open) else MyListsScreen(vm)
        else -> if (open != null) ChannelsScreen(vm, open) else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (vm.loading) CircularProgressIndicator()
            else TextButton(onClick = { vm.selectTab(vm.tab) }) { Text("Tekrar dene") }
        }
    }
}

// ---------------------------------------------------------------- Menüler

@Composable
private fun SideRail(vm: MainViewModel, onSettings: () -> Unit, onHelp: () -> Unit) {
    Column(
        Modifier.width(92.dp).fillMaxHeight().background(Color.Black).padding(vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Logo = Ana Sayfa düğmesi
        Box(
            Modifier.tvCard(selected = vm.tab == Tab.HOME, outline = false, shape = CircleShape) { vm.selectTab(Tab.HOME) }.padding(6.dp),
            contentAlignment = Alignment.Center,
        ) { Logo(48) }
        Text("Ana Sayfa", style = MaterialTheme.typography.labelSmall, color = if (vm.tab == Tab.HOME) Color.White else Muted)
        Spacer(Modifier.height(14.dp))
        Tab.entries.filter { it != Tab.HOME }.forEach { t -> RailItem(t, vm.tab == t) { vm.selectTab(t) } }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onHelp) { Icon(Icons.Rounded.Info, "Yardım", tint = Muted) }
        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Ayarlar", tint = Muted) }
    }
}

@Composable
private fun RailItem(t: Tab, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.width(80.dp).tvCard(selected = selected, outline = false, onClick = onClick)
            .background(if (selected) Color.White.copy(alpha = 0.10f) else Color.Transparent)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(TAB_ICONS.getValue(t), t.label, tint = if (selected) Color.White else Muted, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(4.dp))
        Text(t.label, style = MaterialTheme.typography.labelSmall, color = if (selected) Color.White else Muted, maxLines = 1)
    }
}

@Composable
private fun BottomBar(vm: MainViewModel) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFA0A0A0A))
            .border(width = 1.dp, color = GlassBorder, shape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        Tab.entries.forEach { t ->
            val sel = vm.tab == t
            Column(
                Modifier.weight(1f).tvCard(outline = false, shape = RoundedCornerShape(14.dp)) { vm.selectTab(t) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.clip(CircleShape).background(if (sel) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                        .padding(horizontal = 14.dp, vertical = 3.dp)
                ) { Icon(TAB_ICONS.getValue(t), t.label, tint = if (sel) Color.White else Muted, modifier = Modifier.size(24.dp)) }
                Spacer(Modifier.height(2.dp))
                Text(t.label, style = MaterialTheme.typography.labelSmall, color = if (sel) Color.White else Muted, maxLines = 1,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
            }
        }
    }
}

// ---------------------------------------------------------------- Ana sayfa

@Composable
private fun HomeScreen(vm: MainViewModel, wide: Boolean, openSettings: () -> Unit, openHelp: () -> Unit) {
    val context = LocalContext.current
    val pad = if (wide) 40.dp else 14.dp
    val heroes = remember(vm.homeFilms) { vm.homeFilms.take(6) }
    var heroIndex by remember { mutableStateOf(0) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(heroes) {
        while (heroes.size > 1) { delay(9000); heroIndex = (heroIndex + 1) % heroes.size }
    }

    fun play(list: List<Channel>, i: Int) = PlayerActivity.start(context, list, i, dub = vm.shouldAutoDub(list[i]))

    LazyColumn(Modifier.fillMaxSize().background(Background), contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 26.dp else 20.dp)) {
        item {
            Box {
                val hero = heroes.getOrNull(heroIndex)
                if (hero != null) Billboard(hero, wide, vm.dubConfig.isComplete, firstFocus,
                    onPlay = { PlayerActivity.start(context, listOf(hero), 0, dub = vm.shouldAutoDub(hero)) },
                    onDub = { PlayerActivity.start(context, listOf(hero), 0, dub = true) },
                    dots = heroes.size to heroIndex)
                else WelcomeBillboard(wide, firstFocus, onLive = { vm.selectTab(Tab.LIVE) }, onFilms = { vm.selectTab(Tab.FILMS) })
                // Üst çubuk (afişin üzerinde)
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                        .padding(start = pad, end = pad / 2, top = 10.dp, bottom = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!wide) {
                        Box(Modifier.tvCard(outline = false, shape = CircleShape) { vm.selectTab(Tab.HOME) }) { Logo(30) }
                        Spacer(Modifier.width(10.dp))
                    }
                    Text("IPTV Player", style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.weight(1f))
                    if (!wide) {
                        IconButton(onClick = openHelp) { Icon(Icons.Rounded.Info, "Yardım", tint = Color.White) }
                        IconButton(onClick = openSettings) { Icon(Icons.Rounded.Settings, "Ayarlar", tint = Color.White) }
                    }
                }
            }
        }
        vm.update?.let { u -> item { Box(Modifier.padding(horizontal = pad)) { UpdateCard(u.versionName, u.notes, vm.updateProgress) { vm.downloadAndInstall() } } } }

        if (vm.recentChannels.isNotEmpty()) item {
            Shelf("Kaldığın yerden", pad) {
                itemsIndexed(vm.recentChannels) { i, c ->
                    if (c.url.startsWith(ArchiveSource.SCHEME)) Box(Modifier.width(if (wide) 150.dp else 112.dp)) { PosterCard(c, false, { play(vm.recentChannels, i) }, {}) }
                    else LiveTile(c, wide) { play(vm.recentChannels, i) }
                }
            }
        }
        if (vm.homeFilms.size >= 10) item {
            Shelf("Bugün en çok izlenen 10 film", pad, action = "Tümü ›" to { vm.selectTab(Tab.FILMS) }) {
                itemsIndexed(vm.homeFilms.take(10)) { i, c -> TopTenCard(i + 1, c, wide) { play(vm.homeFilms, i) } }
            }
        }
        item {
            Shelf("Canlı TV", pad, action = "Tümü ›" to { vm.selectTab(Tab.LIVE) }) {
                if (vm.homeLive.isEmpty()) item { PlaceholderTile("📺", "Canlı TV'yi aç") { vm.selectTab(Tab.LIVE) } }
                itemsIndexed(vm.homeLive) { i, c -> LiveTile(c, wide) { play(vm.homeLive, i) } }
            }
        }
        if (vm.homeMovieChannels.isNotEmpty()) item {
            Shelf("7/24 ücretsiz film kanalları", pad) {
                itemsIndexed(vm.homeMovieChannels) { i, c -> LiveTile(c, wide) { play(vm.homeMovieChannels, i) } }
            }
        }
        if (vm.homeFilms.isEmpty()) item {
            Shelf("Filmler", pad) { item { PlaceholderTile("🎬", "Filmleri yükle") { vm.selectTab(Tab.FILMS) } } }
        }
        vm.homeGenres.forEach { (genre, list) ->
            item(key = "g_$genre") {
                Shelf(genre, pad, action = "Tümü ›" to { vm.selectTab(Tab.FILMS) }) {
                    itemsIndexed(list) { i, c -> Box(Modifier.width(if (wide) 150.dp else 112.dp)) { PosterCard(c, c.url in vm.favorites, { play(list, i) }, {}) } }
                }
            }
        }
        item {
            Shelf("Diziler", pad, action = "Tümü ›" to { vm.selectTab(Tab.SERIES) }) {
                if (vm.homeSeries.isEmpty()) item { PlaceholderTile("🎞️", "Dizileri yükle") { vm.selectTab(Tab.SERIES) } }
                itemsIndexed(vm.homeSeries) { i, c -> Box(Modifier.width(if (wide) 150.dp else 112.dp)) { PosterCard(c.copy(name = c.group), false, { play(vm.homeSeries, i) }, {}) } }
            }
        }
        item { Box(Modifier.padding(horizontal = pad)) { DubCard(vm.dubConfig) { if (vm.studioConnected) vm.openStudio() else openSettings() } } }
    }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
}

/** Kenardan kenara öne çıkan film (afiş + bilgiler + düğmeler). */
@Composable
private fun Billboard(c: Channel, wide: Boolean, dubReady: Boolean, focus: FocusRequester, onPlay: () -> Unit, onDub: () -> Unit, dots: Pair<Int, Int>) {
    Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 2.35f else 0.78f)) {
        androidx.compose.animation.Crossfade(targetState = c.logo, label = "hero") { img ->
            SubcomposeAsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                error = { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3F0D12), Color(0xFF0A0A0A))))) })
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Background)))
        if (wide) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.55f to Color.Transparent)))
        Column(
            Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter)
                .padding(horizontal = if (wide) 40.dp else 20.dp, vertical = if (wide) 30.dp else 16.dp).widthIn(max = 620.dp),
            horizontalAlignment = if (wide) Alignment.Start else Alignment.CenterHorizontally,
        ) {
            Text(M3uParser.cleanName(c.name).replace(Regex("\\s*\\(\\d{4}\\)$"), ""),
                style = (if (wide) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium).copy(fontWeight = FontWeight.Black),
                color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                textAlign = if (wide) androidx.compose.ui.text.style.TextAlign.Start else androidx.compose.ui.text.style.TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                c.rating?.let { Text("★ %.1f".format(it), color = Color(0xFF46D369), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium) }
                c.year?.let { Text("$it", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium) }
                Text(c.group, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                c.language?.takeIf { Lang.isForeign(it) }?.let {
                    Text(Lang.badge(it), color = Color.White, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 1.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlay, modifier = Modifier.focusRequester(focus), shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                    Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Oynat", fontWeight = FontWeight.Bold)
                }
                if (Lang.isForeign(c.language)) {
                    Button(onClick = onDub, shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0x996D6D6E), contentColor = Color.White)) {
                        Text(if (dubReady) "🎙  Türkçe dublaj" else "🎙  Dublaj", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (dots.first > 1) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(dots.first) { i ->
                        Box(Modifier.size(width = if (i == dots.second) 18.dp else 6.dp, height = 3.dp).clip(CircleShape)
                            .background(if (i == dots.second) Color.White else Color.White.copy(alpha = 0.35f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeBillboard(wide: Boolean, focus: FocusRequester, onLive: () -> Unit, onFilms: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().aspectRatio(if (wide) 2.6f else 0.95f)
            .background(Brush.linearGradient(listOf(Color(0xFF5B0B12), Color(0xFF1A0507), Background)))
    ) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Background)))
        Column(Modifier.align(Alignment.BottomStart).padding(if (wide) 40.dp else 22.dp)) {
            Text("Canlı TV, filmler ve kendi sesinle dublaj", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black), color = Color.White)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onLive, modifier = Modifier.focusRequester(focus), shape = RoundedCornerShape(6.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                    Icon(Icons.Rounded.LiveTv, null); Spacer(Modifier.width(6.dp)); Text("Canlı TV", fontWeight = FontWeight.Bold)
                }
                Button(onClick = onFilms, shape = RoundedCornerShape(6.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0x996D6D6E), contentColor = Color.White)) {
                    Icon(Icons.Rounded.Movie, null); Spacer(Modifier.width(6.dp)); Text("Filmler")
                }
            }
        }
    }
}

@Composable
private fun Shelf(
    title: String, pad: androidx.compose.ui.unit.Dp, action: Pair<String, () -> Unit>? = null,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    Column {
        Row(Modifier.padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, modifier = Modifier.weight(1f))
            action?.let { (label, go) -> TextButton(onClick = go) { Text(label, color = Muted) } }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = pad, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** "En çok izlenen 10": büyük numara + afiş. */
@Composable
private fun TopTenCard(rank: Int, c: Channel, wide: Boolean, onClick: () -> Unit) {
    val h = if (wide) 210.dp else 160.dp
    Row(Modifier.height(h), verticalAlignment = Alignment.Bottom) {
        Text(
            "$rank",
            style = androidx.compose.ui.text.TextStyle(
                fontSize = if (wide) 150.sp else 112.sp, fontWeight = FontWeight.Black, color = Color(0xFF1C1C1C),
                drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f),
                lineHeight = if (wide) 150.sp else 112.sp,
            ),
            color = Color(0xFF9A9A9A),
            modifier = Modifier.padding(end = 0.dp),
        )
        Box(Modifier.width(h * 2 / 3).offset(x = (-14).dp)) { PosterCard(c, false, onClick, {}, showTitle = false) }
    }
}

@Composable
private fun LiveTile(c: Channel, wide: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.width(if (wide) 200.dp else 150.dp).tvCard(outline = false, shape = RoundedCornerShape(6.dp), onClick = onClick).background(SurfaceColor)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Brush.verticalGradient(listOf(Color(0xFF2A2A2A), Color(0xFF1A1A1A)))),
            contentAlignment = Alignment.Center) {
            val letter: @Composable () -> Unit = {
                Text(M3uParser.cleanName(c.name), fontWeight = FontWeight.Black, color = Color.White, maxLines = 2,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(10.dp))
            }
            if (c.logo != null) SubcomposeAsyncImage(model = c.logo, contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(18.dp), loading = { letter() }, error = { letter() })
            else letter()
            Text("CANLI", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(3.dp)).background(Accent1).padding(horizontal = 5.dp, vertical = 1.dp))
        }
        Text(M3uParser.cleanName(c.name), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.85f), modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

@Composable
private fun PlaceholderTile(icon: String, label: String, onClick: () -> Unit) {
    Column(
        Modifier.width(150.dp).height(120.dp).tvCard(outline = false, shape = RoundedCornerShape(6.dp), onClick = onClick).background(SurfaceColor).padding(12.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(icon, fontSize = 30.sp)
        Spacer(Modifier.height(8.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- Listelerim

@Composable
private fun MyListsScreen(vm: MainViewModel) {
    var showAdd by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Playlist?>(null) }
    val lists = vm.playlists.filterNot { it.source.startsWith("archive:") }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Listelerim", style = MaterialTheme.typography.headlineMedium)
                Text("Kendi M3U listelerin · seçenekler için basılı tut", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
            Button(onClick = { showAdd = true }) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(6.dp)); Text("Ekle") }
        }
        Spacer(Modifier.height(10.dp))
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape))
        Spacer(Modifier.height(10.dp))
        if (lists.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("📂", fontSize = 44.sp)
                Spacer(Modifier.height(10.dp))
                Text("Henüz kendi listen yok", style = MaterialTheme.typography.titleMedium)
                Text("M3U adresini ya da dosyasını ekleyebilirsin.", color = Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = { showAdd = true }) { Text("M3U listesi ekle") }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(4.dp)) {
                items(lists, key = { it.id }) { p ->
                    PlaylistRow(p, onOpen = { vm.open(p) }, onRefresh = { vm.refresh(p) }, onDelete = { toDelete = p })
                }
            }
        }
    }
    if (showAdd) AddPlaylistDialog(onDismiss = { showAdd = false }) { name, source ->
        showAdd = false
        vm.addPlaylist(name, source)
    }
    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Listeyi sil") },
            text = { Text("\"${p.name}\" silinsin mi?") },
            confirmButton = { TextButton(onClick = { vm.delete(p); toDelete = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Vazgeç") } },
        )
    }
}
