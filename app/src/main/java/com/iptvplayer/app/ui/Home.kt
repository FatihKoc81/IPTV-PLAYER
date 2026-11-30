package com.iptvplayer.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.iptvplayer.app.data.ArchiveSource
import com.iptvplayer.app.data.Channel
import com.iptvplayer.app.data.M3uParser
import com.iptvplayer.app.data.Playlist
import com.iptvplayer.app.player.PlayerActivity
import kotlinx.coroutines.delay

/** Uygulama iskeleti: üstte hap sekmeler (TV ve telefon), altında içerik; detay ve arama üstte açılır. */
@Composable
fun App(vm: MainViewModel) {
    var showSettings by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }

    if (vm.showStudio) {
        VoiceStudioScreen(vm) { showSettings = true }
    } else if (vm.settingsOpen) {
        SettingsScreen(vm, openDubSettings = { showSettings = true }, openHelp = { showHelp = true })
    } else {
        BackHandler(enabled = vm.tab != Tab.HOME || vm.details != null || vm.searchOpen) { vm.back() }
        BoxWithConstraints(Modifier.fillMaxSize().background(Background)) {
            val wide = maxWidth >= 720.dp
            Column(Modifier.fillMaxSize()) {
                TopNav(vm, wide, onSettings = { showSettings = true }, onHelp = { showHelp = true })
                Box(Modifier.weight(1f).fillMaxWidth()) { TabContent(vm, wide) }
            }
            if (vm.searchOpen) SearchOverlay(vm, wide)
            vm.details?.let { DetailsOverlay(vm, it, wide) }
        }
    }

    if (showSettings) DubSettingsDialog(vm) { showSettings = false; if (vm.showStudio) vm.loadStudio() }
    if (showHelp) HelpDialog(vm) { showHelp = false }
    vm.updateMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { vm.updateMessage = null },
            confirmButton = { TextButton(onClick = { vm.updateMessage = null }) { Text("Tamam") } },
            title = { Text("Güncelleme") }, text = { Text(msg) },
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
private fun TabContent(vm: MainViewModel, wide: Boolean) {
    val open = vm.openPlaylist
    when (vm.tab) {
        Tab.HOME -> BrowsePage(vm, Tab.HOME, wide)
        Tab.FILMS, Tab.SERIES -> if (open != null) ChannelsScreen(vm, open) else BrowsePage(vm, vm.tab, wide)
        Tab.LISTS -> if (open != null) ChannelsScreen(vm, open) else MyListPage(vm, wide)
        Tab.LIVE -> if (open != null) ChannelsScreen(vm, open) else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (vm.loading) CircularProgressIndicator(color = Color.White)
            else TextButton(onClick = { vm.selectTab(Tab.LIVE) }) { Text("Tekrar dene") }
        }
    }
}

// ---------------------------------------------------------------- Üst menü

@Composable
private fun TopNav(vm: MainViewModel, wide: Boolean, onSettings: () -> Unit, onHelp: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black, Background)))
            .padding(horizontal = if (wide) 36.dp else 10.dp, vertical = if (wide) 14.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoMenu(vm, wide, onSettings, onHelp)
        if (wide) Spacer(Modifier.weight(1f)) else Spacer(Modifier.width(6.dp))
        LazyRow(
            modifier = if (wide) Modifier else Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            item {
                Box(Modifier.tvCard(outline = false, shape = CircleShape) { vm.searchOpen = true }.padding(8.dp)) {
                    Icon(Icons.Rounded.Search, "Ara", tint = Color.White)
                }
            }
            item {
                Box(Modifier.tvCard(outline = false, shape = CircleShape) { vm.startVoiceSearch() }.padding(8.dp)) {
                    Icon(Icons.Rounded.Mic, "Sesli ara", tint = Color.White)
                }
            }
            items(NAV_TABS) { t ->
                val sel = vm.tab == t || (t == Tab.HOME && vm.tab == Tab.FILMS)
                Text(
                    t.label,
                    color = if (sel) Color.Black else Color.White.copy(alpha = 0.85f),
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    style = if (wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.tvCard(outline = false, shape = CircleShape) { vm.selectTab(t) }
                        .background(if (sel) Color.White.copy(alpha = 0.92f) else Color.Transparent)
                        .padding(horizontal = if (wide) 18.dp else 12.dp, vertical = if (wide) 8.dp else 6.dp),
                )
            }
        }
        if (wide) { Spacer(Modifier.weight(1f)); Spacer(Modifier.width(50.dp)) }
    }
}

/** Üstteki sekmeler (filmler = ana sayfa). */
private val NAV_TABS = listOf(Tab.HOME, Tab.SERIES, Tab.LIVE, Tab.LISTS)

/** Logo: basınca altında menü açılır (güncelleme, liste/hesap ekleme, girişler). */
@Composable
private fun LogoMenu(vm: MainViewModel, wide: Boolean, onSettings: () -> Unit, onHelp: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var add by remember { mutableStateOf<Boolean?>(null) } // true = Xtream, false = M3U
    Box {
        Row(
            Modifier.tvCard(outline = false, shape = RoundedCornerShape(14.dp)) { open = true }.padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(if (wide) 38 else 32)
            Icon(Icons.Rounded.ArrowDropDown, "Menü", tint = Color.White)
        }
        androidx.compose.material3.DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            modifier = Modifier.background(Color(0xFF1C1C1E)).widthIn(min = 280.dp).padding(vertical = 4.dp),
        ) {
            // Menü düğmeleri: yuvarlatılmış, mavi çerçeveli; yalnızca başlık (sahip isteği 2026-11-30)
            val menuShape = RoundedCornerShape(14.dp)
            @Composable
            fun entry(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String, action: () -> Unit) {
                androidx.compose.material3.DropdownMenuItem(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).clip(menuShape)
                        .border(1.5.dp, MenuBlue, menuShape).background(MenuBlue.copy(alpha = 0.08f)),
                    leadingIcon = { Icon(icon, null, tint = MenuBlue) },
                    text = { Text(text, color = Color.White, fontWeight = FontWeight.SemiBold) },
                    onClick = { open = false; action() },
                )
            }
            entry(Icons.Rounded.Home, "Ana Sayfa") { vm.selectTab(Tab.HOME) }
            entry(Icons.Rounded.SystemUpdate, "Güncellemeleri denetle") { vm.checkUpdate() }
            entry(Icons.Rounded.Login, "IPTV hesabı ekle (Xtream Codes)") { add = true }
            entry(Icons.Rounded.PlaylistAdd, "M3U listesi ekle") { add = false }
            entry(Icons.Rounded.ViewList, "Listelerim ve hesaplarım") { vm.selectTab(Tab.LISTS) }
            entry(Icons.Rounded.Mic, "Dublaj sunucusu girişi", onSettings)
            entry(Icons.Rounded.RecordVoiceOver, "Ses Stüdyosu") { vm.openStudio() }
            entry(Icons.Rounded.Settings, "Ayarlar") { vm.settingsOpen = true; vm.settingsPage = null }
            entry(Icons.Rounded.Info, "Yardım", onHelp)
        }
    }
    add?.let { x ->
        AddPlaylistDialog(onDismiss = { add = null }, startXtream = x) { name, source ->
            add = null
            vm.selectTab(Tab.LISTS)
            vm.addPlaylist(name, source)
        }
    }
}

// ---------------------------------------------------------------- Göz atma sayfaları

@Composable
private fun BrowsePage(vm: MainViewModel, kind: Tab, wide: Boolean) {
    val context = LocalContext.current
    val pad = if (wide) 36.dp else 12.dp
    val heroes = remember(vm.allFilms, vm.allSeries, kind) {
        when (kind) {
            Tab.SERIES -> vm.freeSeries.take(8).ifEmpty { vm.allSeries.take(6) }
            Tab.FILMS -> vm.allFilms.drop(3).take(6)
            else -> vm.allFilms.take(8).shuffled()
        }.let { l -> l.filter { it.logo != null }.ifEmpty { l } }
    }
    var heroIndex by remember(heroes) { mutableIntStateOf(0) }
    LaunchedEffect(heroes) { while (heroes.size > 1) { delay(10000); heroIndex = (heroIndex + 1) % heroes.size } }
    val firstFocus = remember { FocusRequester() }
    val open: (Channel) -> Unit = { vm.showDetails(it) }
    fun playLive(list: List<Channel>, i: Int) = PlayerActivity.start(context, list, i)

    if (vm.allFilms.isEmpty() && vm.browseLoading && kind != Tab.HOME) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Accent1)
                Spacer(Modifier.height(12.dp))
                Text("Katalog hazırlanıyor… (ilk seferde biraz sürer)", color = Muted)
            }
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(if (wide) 22.dp else 16.dp)) {
        vm.update?.let { u -> item { Box(Modifier.padding(horizontal = pad)) { UpdateCard(u.versionName, u.notes, vm.updateProgress) { vm.downloadAndInstall() } } } }
        item {
            val hero = heroes.getOrNull(heroIndex)
            Box(Modifier.padding(horizontal = pad)) {
                if (hero != null) HeroCard(hero, wide, firstFocus, dots = heroes.size to heroIndex,
                    onPlay = { if (hero.isSeries) open(hero) else PlayerActivity.start(context, listOf(hero), 0, dub = vm.shouldAutoDub(hero)) },
                    onInfo = { open(hero) })
                else Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 2.4f else 1.1f).clip(RoundedCornerShape(16.dp)).background(SurfaceColor),
                    contentAlignment = Alignment.Center) {
                    if (vm.browseLoading) CircularProgressIndicator(color = Accent1)
                    else TextButton(onClick = { vm.loadCatalog() }) { Text("Filmleri ve dizileri yükle", color = Color.White) }
                }
            }
        }
        if (kind != Tab.SERIES && vm.homeGenres.isNotEmpty()) item {
            LazyRow(contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(vm.homeGenres.map { it.first }) { g -> GenreTile(g, wide) { vm.openGenre(g) } }
            }
        }
        // En yüksek puanlı 1000 film (puana göre sıralı); hemen altında "İzlemeye devam et"
        if (kind != Tab.SERIES && vm.topFilms.size >= 10) item {
            ExpandRow("En yüksek puanlı 1000 film", vm.topFilms, wide, pad, numbered = true,
                onAll = { vm.openAll("En yüksek puanlı filmler", vm.topFilms) }, onOpen = open)
        }
        val recentFilms = vm.recentChannels.filter { it.isVod && !it.isSeries && !it.url.startsWith(ArchiveSource.SCHEME) }
        if (kind == Tab.HOME && recentFilms.isNotEmpty()) item {
            ExpandRow("İzlemeye devam et", recentFilms, wide, pad) { c ->
                if (c.url.startsWith(ArchiveSource.SCHEME) || c.url.startsWith("https://archive.org")) open(c)
                else PlayerActivity.start(context, listOf(c), 0)
            }
        }
        // YouTube'daki resmi tam filmler (Türkçe): en popülerler + türlere göre
        if (kind == Tab.HOME && vm.youtubeFilms.isNotEmpty()) {
            vm.youtubeFilms.groupBy { it.group }.entries.sortedByDescending { it.value.size }.forEach { (g, list) ->
                if (list.size >= 4) item(key = "yt_$g") { ExpandRow("$g · YouTube", list.take(30), wide, pad,
                    onAll = { vm.openAll("YouTube filmleri", vm.youtubeFilms, group = g) }, onOpen = open) }
            }
        }
        // Türkiye'de ücretsiz platformlarda (Filmzie, JustWatch TV, Artiflix…) yasal olarak izlenen filmler
        if (kind != Tab.SERIES && vm.freeFilms.isNotEmpty()) {
            val recent = vm.freeFilms.filter { (it.year ?: 0) >= 2000 }
            item { ExpandRow("Ücretsiz platformlarda yeni filmler", recent.take(30), wide, pad,
                onAll = { vm.openAll("Ücretsiz filmler", recent) }, onOpen = open) }
            item(key = "free_note") { Text("Ücretsiz platform verileri: TMDB ve JustWatch. Filmler hak sahibi platformda açılır.",
                style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.padding(horizontal = pad)) }
        }
        // Türkiye'de ücretsiz izlenebilen diziler (puhutv, JustWatch TV, Crunchyroll, Shahid…): platformda açılır
        if (vm.freeSeries.isNotEmpty()) {
            val tr = vm.freeSeries.filter { it.language == "tr" }
            val recentSeries = vm.freeSeries.filter { (it.year ?: 0) >= 2015 }
            if (kind == Tab.HOME) {
                if (tr.size >= 4) item(key = "fs_tr_home") { ExpandRow("Türk dizileri", tr.take(30), wide, pad,
                    onAll = { vm.openAll("Türk dizileri", tr, inTab = Tab.SERIES) }, onOpen = open) }
            }
            if (kind == Tab.SERIES) {
                item(key = "fs_new") { ExpandRow("Yeni diziler", recentSeries.take(40), wide, pad,
                    onAll = { vm.openAll("Yeni diziler", recentSeries, inTab = Tab.SERIES) }, onOpen = open) }
                if (tr.size >= 4) item(key = "fs_tr") { ExpandRow("Türk dizileri", tr.take(40), wide, pad,
                    onAll = { vm.openAll("Türk dizileri", tr, inTab = Tab.SERIES) }, onOpen = open) }
                vm.freeSeries.groupBy { it.group }.entries.sortedByDescending { it.value.size }.forEach { (g, list) ->
                    if (list.size >= 6) item(key = "fs_$g") { ExpandRow("$g dizileri", list.take(40), wide, pad,
                        onAll = { vm.openAll("Diziler", vm.freeSeries, group = g, inTab = Tab.SERIES) }, onOpen = open) }
                }
            }
        }
        if (kind == Tab.SERIES && vm.allSeries.size >= 10) item {
            ExpandRow("Klasik diziler: en çok izlenen 10", vm.allSeries.take(10), wide, pad, numbered = true,
                onAll = { vm.openAll("Tüm diziler", vm.allSeries, inTab = Tab.SERIES) }, onOpen = open)
        }
        if (kind == Tab.SERIES) {
            vm.allSeries.groupBy { it.group }.entries.sortedBy { it.key }.forEach { (decade, list) ->
                item(key = "s_$decade") { ExpandRow("Klasik · $decade dizileri", list.take(25), wide, pad,
                    onAll = { vm.openAll("Diziler", vm.allSeries, group = decade, inTab = Tab.SERIES) }, onOpen = open) }
            }
        }
        if (kind != Tab.SERIES) {
            // Ana sayfa: tüm film kategorileri sırayla, en aşağıya kadar
            vm.homeGenres.forEach { (genre, list) ->
                item(key = "g_$genre") { ExpandRow(genre, list, wide, pad,
                    onAll = { vm.openAll("Filmler", vm.allFilms, group = genre) }, onOpen = open) }
            }
        }
        if (kind == Tab.HOME && vm.homeMovieChannels.isNotEmpty()) item {
            LiveRow("7/24 film kanalları", vm.homeMovieChannels, wide, pad) { i -> playLive(vm.homeMovieChannels, i) }
        }
    }
    LaunchedEffect(heroes.isNotEmpty()) { runCatching { firstFocus.requestFocus() } }
}

/** Büyük, yuvarlak köşeli tanıtım kartı. */
@Composable
private fun HeroCard(c: Channel, wide: Boolean, focus: FocusRequester, dots: Pair<Int, Int>, onPlay: () -> Unit, onInfo: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 2.45f else 0.82f).clip(RoundedCornerShape(16.dp))) {
        androidx.compose.animation.Crossfade(targetState = if (wide) c.backdrop ?: c.logo else c.logo ?: c.backdrop, label = "hero") { img ->
            SubcomposeAsyncImage(model = img, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                error = { Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF3A3A3A), Color(0xFF111111))))) })
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
        if (wide) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.85f), 0.6f to Color.Transparent)))
        Column(Modifier.align(Alignment.BottomStart).padding(if (wide) 34.dp else 18.dp).widthIn(max = 640.dp)) {
            Text(displayTitle(c), style = (if (wide) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium)
                .copy(fontWeight = FontWeight.Black), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Text(metaLine(c), style = MaterialTheme.typography.bodyMedium, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
            c.description?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.88f), maxLines = if (wide) 3 else 2, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPlay, modifier = Modifier.focusRequester(focus), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.95f), contentColor = Color.Black)) {
                    Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Oynat", fontWeight = FontWeight.Bold)
                }
                Button(onClick = onInfo, shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.25f), contentColor = Color.White)) {
                    Text("Daha Fazla Bilgi", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Row(Modifier.align(if (wide) Alignment.BottomEnd else Alignment.TopEnd).padding(if (wide) 24.dp else 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (Lang.isForeign(c.language)) Badge("🎙 Türkçe dublaj")
            if (dots.second == 0) Badge("🔥 En çok izlenen")
        }
    }
}

@Composable
private fun Badge(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 4.dp))
}

@Composable
private fun GenreTile(name: String, wide: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.width(if (wide) 170.dp else 130.dp).height(if (wide) 78.dp else 60.dp)
            .tvCard(outline = false, shape = RoundedCornerShape(12.dp), onClick = onClick)
            .background(Brush.verticalGradient(listOf(Color(0xFF3B3B3F), Color(0xFF26262A)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.uppercase(java.util.Locale.forLanguageTag("tr")), color = Color.White, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
            style = if (wide) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            letterSpacing = 1.sp, maxLines = 2, modifier = Modifier.padding(8.dp))
    }
}

/** Kart sırası: TV'de odaklanan kart yataya genişler, altında bilgisi görünür. */
@Composable
private fun ExpandRow(title: String, list: List<Channel>, wide: Boolean, pad: Dp, numbered: Boolean = false,
                      onAll: (() -> Unit)? = null, onOpen: (Channel) -> Unit) {
    var focused by remember(list) { mutableIntStateOf(-1) }
    val h = if (wide) 200.dp else 160.dp
    Column {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp))
            if (onAll != null) Text("Tümü ›", color = Color.White, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.tvCard(outline = false, shape = CircleShape, onClick = onAll)
                    .background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 6.dp))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = pad, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(if (numbered) 0.dp else 8.dp),
            verticalAlignment = Alignment.Bottom) {
            itemsIndexed(list) { i, c ->
                val expanded = wide && focused == i
                val w by animateDpAsState(if (expanded) h * 16 / 9 else h * 2 / 3, label = "w")
                Row(verticalAlignment = Alignment.Bottom) {
                    if (numbered) Text(
                        "${i + 1}",
                        style = TextStyle(fontSize = (h.value * 0.72f).sp, fontWeight = FontWeight.Black,
                            drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f), lineHeight = (h.value * 0.72f).sp),
                        color = Color(0xFFB3B3B3), modifier = Modifier.offset(x = 6.dp),
                    )
                    Box(
                        Modifier.width(w).height(h)
                            .onFocusChanged { if (it.hasFocus) focused = i else if (focused == i) focused = -1 }
                            .tvCard(outline = false, shape = RoundedCornerShape(6.dp)) { onOpen(c) }
                            .background(SurfaceColor)
                    ) {
                        SubcomposeAsyncImage(model = if (expanded) c.backdrop ?: c.logo else c.logo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                            error = { Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                                Text(displayTitle(c), color = Color.White, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 4) } })
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.9f))))
                        Text(displayTitle(c), color = Color.White, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = if (expanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodySmall,
                            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp))
                        if (Lang.isForeign(c.language)) Text("🎙", modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
                    }
                    if (numbered) Spacer(Modifier.width(10.dp))
                }
            }
        }
        val f = list.getOrNull(focused)
        AnimatedVisibility(visible = wide && f != null) {
            if (f != null) Column(Modifier.padding(horizontal = pad).widthIn(max = 720.dp)) {
                Text(metaLine(f), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                f.description?.let { Text(it, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun LiveRow(title: String, list: List<Channel>, wide: Boolean, pad: Dp, onPlay: (Int) -> Unit) {
    Column {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = pad, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list) { i, c ->
                Column(Modifier.width(if (wide) 210.dp else 150.dp).tvCard(outline = false, shape = RoundedCornerShape(6.dp)) { onPlay(i) }.background(SurfaceColor)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Brush.verticalGradient(listOf(Color(0xFF2E2E32), Color(0xFF1A1A1D)))),
                        contentAlignment = Alignment.Center) {
                        val name: @Composable () -> Unit = { Text(M3uParser.cleanName(c.name), color = Color.White, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, maxLines = 2, modifier = Modifier.padding(8.dp)) }
                        if (c.logo != null) SubcomposeAsyncImage(model = c.logo, contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(18.dp), loading = { name() }, error = { name() }) else name()
                        Text("CANLI", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(3.dp)).background(Accent1).padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                    Text(M3uParser.cleanName(c.name), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(8.dp))
                }
            }
        }
    }
}

private fun displayTitle(c: Channel) = M3uParser.cleanName(c.name).replace(Regex("\\s*\\(\\d{4}\\)$"), "")

private fun metaLine(c: Channel) = listOfNotNull(
    if (c.isSeries || c.kind == "show") "Dizi" else "Film", c.group.takeIf { it.isNotBlank() }, c.year?.toString(),
    (c.score?.let { "★ %.1f".format(it) } ?: c.rating?.let { "★ %.1f/5".format(it) }), c.language?.let { Lang.badge(it) },
).joinToString("  •  ")

// ---------------------------------------------------------------- Detay

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun DetailsOverlay(vm: MainViewModel, c: Channel, wide: Boolean) {
    val context = LocalContext.current
    val playFocus = remember { FocusRequester() }
    Box(Modifier.fillMaxSize().background(Background)) {
        SubcomposeAsyncImage(model = c.backdrop ?: c.logo, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(if (wide) 2.2f else 1.2f))
        Box(Modifier.fillMaxWidth().aspectRatio(if (wide) 2.2f else 1.2f).background(Brush.verticalGradient(0.2f to Color.Transparent, 1f to Background)))
        if (wide) Box(Modifier.fillMaxWidth().aspectRatio(2.2f).background(Brush.horizontalGradient(0f to Background, 0.65f to Color.Transparent)))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = if (wide) 48.dp else 16.dp, end = if (wide) 48.dp else 16.dp,
            top = if (wide) 70.dp else 200.dp, bottom = 32.dp)) {
            item {
                Column(Modifier.widthIn(max = 720.dp)) {
                    Text(displayTitle(c), style = (if (wide) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineMedium)
                        .copy(fontWeight = FontWeight.Black), color = Color.White)
                    Spacer(Modifier.height(8.dp))
                    c.originalName?.let { Text(M3uParser.cleanName(it), color = Muted, style = MaterialTheme.typography.bodyMedium) }
                    Text(metaLine(c), color = Color.White, fontWeight = FontWeight.SemiBold)
                    c.views?.let { Text(formatViews(it), color = Muted, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(10.dp))
                    c.description?.let { Text(it, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyLarge) }
                    Spacer(Modifier.height(18.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!c.isSeries) {
                            Button(onClick = { PlayerActivity.start(context, listOf(c), 0, dub = vm.shouldAutoDub(c)) }, shape = CircleShape,
                                modifier = Modifier.focusRequester(playFocus),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)) {
                                Icon(Icons.Rounded.PlayArrow, null); Spacer(Modifier.width(4.dp)); Text("Oynat", fontWeight = FontWeight.Bold)
                            }
                            if (Lang.isForeign(c.language) || c.language == null) Button(onClick = { PlayerActivity.start(context, listOf(c), 0, dub = true) }, shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f), contentColor = Color.White)) { Text("🎙  Türkçe dublajlı") }
                        }
                        Button(onClick = { vm.toggleMyList(c) }, shape = CircleShape,
                            modifier = if (c.isSeries) Modifier.focusRequester(playFocus) else Modifier,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f), contentColor = Color.White)) {
                            Icon(if (vm.inMyList(c)) Icons.Rounded.Check else Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("Listem")
                        }
                        Button(onClick = { vm.details = null }, shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.2f), contentColor = Color.White)) {
                            Icon(Icons.Rounded.Close, null); Spacer(Modifier.width(4.dp)); Text("Kapat")
                        }
                    }
                }
            }
            if (c.isSeries) {
                item { Spacer(Modifier.height(24.dp)); Text("Bölümler", style = MaterialTheme.typography.titleLarge, color = Color.White) }
                val eps = vm.episodes
                when {
                    vm.episodesError != null -> item { Text(vm.episodesError!!, color = Muted, modifier = Modifier.padding(top = 10.dp)) }
                    eps == null -> item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent1) } }
                    else -> {
                        var lastSeason: String? = null
                        eps.forEachIndexed { i, ep ->
                            if (ep.group != lastSeason && ep.group != c.name) {
                                lastSeason = ep.group
                                item(key = "season_$i") { Text(ep.group, color = Muted, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp)) }
                            }
                            item(key = "ep_$i") {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                        .tvCard(outline = false, shape = RoundedCornerShape(8.dp)) { PlayerActivity.start(context, eps, i, dub = vm.shouldAutoDub(ep)) }
                                        .background(SurfaceColor).padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("${i + 1}", color = Muted, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(52.dp))
                                    Text(ep.name, color = Color.White, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(c) { runCatching { playFocus.requestFocus() } }
}

// ---------------------------------------------------------------- Arama

@Composable
private fun SearchOverlay(vm: MainViewModel, wide: Boolean) {
    val context = LocalContext.current
    val fr = remember { FocusRequester() }
    val results = remember(vm.searchQuery, vm.allFilms, vm.allSeries) { vm.searchResults() }
    var listening by remember { mutableStateOf(false) }
    val voice = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { r ->
        listening = false
        val text = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) vm.searchQuery = text
    }
    fun listen() {
        val i = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Film, dizi ya da kanal adını söyle")
        try { listening = true; voice.launch(i) } catch (e: Exception) {
            listening = false
            vm.message = "Bu cihazda sesli arama yok. Google uygulamasını yükleyip tekrar dene."
        }
    }
    LaunchedEffect(vm.voiceTick) { if (vm.voiceTick > 0) listen() }
    Column(Modifier.fillMaxSize().background(Background).padding(horizontal = if (wide) 40.dp else 12.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(vm.searchQuery, { vm.searchQuery = it }, singleLine = true, modifier = Modifier.weight(1f).focusRequester(fr),
                placeholder = { Text("Film, dizi ya da kanal ara… ya da 🎤 ile söyle") }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(52.dp).tvCard(outline = false, shape = CircleShape) { listen() }
                    .background(if (listening) Accent1 else Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Mic, "Sesli ara", tint = Color.White) }
            IconButton(onClick = { vm.searchOpen = false }) { Icon(Icons.Rounded.Close, "Kapat", tint = Color.White) }
        }
        Spacer(Modifier.height(12.dp))
        if (vm.searchQuery.trim().length >= 2 && results.isEmpty()) Text("Sonuç yok", color = Muted)
        LazyVerticalGrid(GridCells.Adaptive(if (wide) 150.dp else 104.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(results, key = { it.url }) { c ->
                val vod = c.url.startsWith(ArchiveSource.SCHEME) || c.isSeries
                if (vod) PosterCard(c, false, { vm.searchOpen = false; vm.showDetails(c) }, {})
                else ChannelCard(c, false, { PlayerActivity.start(context, listOf(c), 0) }, {})
            }
        }
    }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
}

// ---------------------------------------------------------------- Listem

@Composable
private fun MyListPage(vm: MainViewModel, wide: Boolean) {
    var showAdd by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Playlist?>(null) }
    val pad = if (wide) 36.dp else 12.dp
    val lists = vm.playlists.filterNot { it.source.startsWith("archive:") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            if (vm.myList.isEmpty()) Text("Listen boş. Bir film ya da dizide \"+ Listem\"e bas.", color = Muted, modifier = Modifier.padding(horizontal = pad, vertical = 8.dp))
            else ExpandRow("Listem", vm.myList, wide, pad) { vm.showDetails(it) }
        }
        item {
            Row(Modifier.padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("M3U listelerim", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("Seçenekler için listeye basılı tut", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Button(onClick = { showAdd = true }, shape = CircleShape) { Icon(Icons.Rounded.Add, null); Spacer(Modifier.width(4.dp)); Text("Ekle") }
            }
        }
        if (vm.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = pad)) }
        items(lists, key = { it.id }) { p ->
            Box(Modifier.padding(horizontal = pad)) { PlaylistRow(p, onOpen = { vm.open(p) }, onRefresh = { vm.refresh(p) }, onDelete = { toDelete = p }) }
        }
        if (lists.isEmpty()) item {
            OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.padding(horizontal = pad)) { Text("M3U listesi ekle") }
        }
    }
    if (showAdd) AddPlaylistDialog(onDismiss = { showAdd = false }) { name, source -> showAdd = false; vm.addPlaylist(name, source) }
    toDelete?.let { p ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Listeyi sil") }, text = { Text("\"${p.name}\" silinsin mi?") },
            confirmButton = { TextButton(onClick = { vm.delete(p); toDelete = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Vazgeç") } },
        )
    }
}
