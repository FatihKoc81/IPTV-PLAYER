package com.iptvplayer.app.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.clip
import androidx.compose.material3.FilledIconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.iptvplayer.app.data.ArchiveSource
import com.iptvplayer.app.update.Updater
import androidx.compose.material3.ButtonDefaults
import com.iptvplayer.app.data.Channel
import com.iptvplayer.app.data.M3uParser
import androidx.compose.material3.Switch
import com.iptvplayer.app.data.DubConfig
import com.iptvplayer.app.data.Playlist
import com.iptvplayer.app.player.PlayerActivity

@Composable
fun App(vm: MainViewModel) {
    val open = vm.openPlaylist
    var settingsFromStudio by remember { mutableStateOf(false) }
    if (vm.showStudio) {
        VoiceStudioScreen(vm) { settingsFromStudio = true }
        if (settingsFromStudio) DubSettingsDialog(vm) { settingsFromStudio = false; vm.loadStudio() }
    } else if (open == null) {
        PlaylistsScreen(vm)
    } else {
        BackHandler { vm.close() }
        ChannelsScreen(vm, open)
    }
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

// ---------------------------------------------------------------- Listeler

const val SAMPLE_PLAYLIST = "https://iptv-org.github.io/iptv/countries/tr.m3u"

@Composable
fun Logo(size: Int = 40) {
    Box(
        Modifier.size(size.dp).clip(RoundedCornerShape((size / 3.5f).dp)).background(AccentGradient),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size((size * 0.62f).dp)) }
}

@Composable
private fun PlaylistsScreen(vm: MainViewModel) {
    var showAdd by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Playlist?>(null) }
    val firstFocus = remember { FocusRequester() }

    BoxWithConstraints(Modifier.fillMaxSize().background(BackgroundGradient)) {
        val wide = maxWidth >= 600.dp
        Column(Modifier.fillMaxSize().padding(horizontal = if (wide) 32.dp else 16.dp, vertical = 12.dp)) {
            // Üst çubuk
            Row(verticalAlignment = Alignment.CenterVertically) {
                Logo()
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("IPTV Player", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("Listelerim · v${Updater.currentName}", style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
                }
                IconButton(onClick = { showHelp = true }) { Icon(Icons.Default.Info, "Yardım", tint = Muted) }
                IconButton(onClick = { showSettings = true }) { Icon(Icons.Default.Settings, "Ayarlar", tint = Muted) }
                if (wide) {
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { showAdd = true }, modifier = Modifier.focusRequester(firstFocus)) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Liste Ekle")
                    }
                } else {
                    FilledIconButton(onClick = { showAdd = true }, modifier = Modifier.focusRequester(firstFocus)) {
                        Icon(Icons.Default.Add, "Liste Ekle")
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth().clip(CircleShape)) else Spacer(Modifier.height(4.dp))
            Spacer(Modifier.height(6.dp))
            val myLists = vm.playlists.filterNot { it.source.startsWith("archive:") }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(vertical = 6.dp, horizontal = 4.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                vm.update?.let { u -> item { UpdateCard(u.versionName, u.notes, vm.updateProgress) { vm.downloadAndInstall() } } }
                item { LiveTvCard(vm.countries.firstOrNull { it.code == "TR" }) { vm.openLive() } }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ArchiveCard("🎬", "Filmler", "Binlerce klasik film", Modifier.weight(1f)) { vm.openArchive(ArchiveSource.SOURCE, "Filmler") }
                        ArchiveCard("🎞️", "Diziler", "Klasik TV dizileri", Modifier.weight(1f)) { vm.openArchive(ArchiveSource.SOURCE_SERIES, "Diziler") }
                    }
                }
                item { DubCard(vm.dubConfig) { if (vm.studioConnected) vm.openStudio() else showSettings = true } }
                item {
                    Column(Modifier.padding(top = 8.dp)) {
                        Text("Listelerim", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(if (myLists.isEmpty()) "Kendi M3U listeni ekle (sağ üstteki +)" else "Seçenekler için listeye basılı tut",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                    }
                }
                items(myLists, key = { it.id }) { p ->
                    PlaylistRow(p, onOpen = { vm.open(p) }, onRefresh = { vm.refresh(p) }, onDelete = { toDelete = p })
                }
                if (myLists.isEmpty()) item {
                    OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("M3U listesi ekle")
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    if (showAdd) AddPlaylistDialog(onDismiss = { showAdd = false }) { name, source ->
        showAdd = false
        vm.addPlaylist(name, source)
    }
    if (showHelp) HelpDialog(vm) { showHelp = false }
    if (showSettings) DubSettingsDialog(vm) { showSettings = false }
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

@Composable
private fun UpdateCard(version: String, notes: String, progress: Float?, onInstall: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF14532D), Color(0xFF064E3B))))
            .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⬆️", fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Yeni sürüm hazır: v$version", fontWeight = FontWeight.Bold)
                Text("Şu an: v${Updater.currentName}", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f))
            }
        }
        if (notes.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(notes, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        if (progress != null) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = Color(0xFF22C55E))
            Spacer(Modifier.height(6.dp))
            Text(if (progress >= 1f) "Kurulum ekranı açılıyor…" else "İndiriliyor… %${(progress * 100).toInt()}", style = MaterialTheme.typography.bodySmall)
        } else {
            Button(
                onClick = onInstall, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E), contentColor = Color(0xFF052E16)),
            ) { Text("İndir ve kur", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun ArchiveCard(icon: String, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.tvCard(onClick = onClick)
            .background(Brush.horizontalGradient(listOf(Accent2.copy(alpha = 0.28f), SurfaceColor)))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(icon, fontSize = 26.sp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun LiveTvCard(@Suppress("UNUSED_PARAMETER") tr: com.iptvplayer.app.data.Country?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvCard(onClick = onClick)
            .background(Brush.horizontalGradient(listOf(Accent1.copy(alpha = 0.35f), Color(0xFF0EA5E9).copy(alpha = 0.12f))))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Text("📺", fontSize = 24.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Canlı TV", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("Tüm ülkeler · haber, spor, belgesel, çocuk…", style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("İzle ›", color = Accent1, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DubCard(cfg: DubConfig, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .tvCard(onClick = onClick)
            .background(Brush.horizontalGradient(listOf(Accent2.copy(alpha = 0.35f), Accent1.copy(alpha = 0.18f))))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Text("🎙", fontSize = 22.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Kendi sesinle dublaj", fontWeight = FontWeight.SemiBold)
            Text(
                if (cfg.isComplete) "Hazır · Ses: ${cfg.voice} · Ses Stüdyosu" else "Filmleri kendi sesinle Türkçe izle · Ayarla",
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            Modifier.clip(CircleShape).background(if (cfg.isComplete) Color(0xFF22C55E).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.12f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) { Text(if (cfg.isComplete) "Bağlı" else "Kur", style = MaterialTheme.typography.labelMedium) }
    }
}


@Composable
private fun PlaylistRow(p: Playlist, onOpen: () -> Unit, onRefresh: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().tvCard(onLongClick = { menu = true }, onClick = onOpen)
            .background(MaterialTheme.colorScheme.surface).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(AccentGradient),
            contentAlignment = Alignment.Center,
        ) { Text(p.name.take(1).uppercase(), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = Color.White) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val date = DateFormat.getDateFormat(context).format(p.updatedAt)
            Text("${p.channelCount} kanal · $date", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Text("›", color = Muted, fontSize = 22.sp)
    }
    if (menu) {
        AlertDialog(
            onDismissRequest = { menu = false },
            title = { Text(p.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { menu = false; onOpen() }, modifier = Modifier.fillMaxWidth()) { Text("Aç") }
                    OutlinedButton(onClick = { menu = false; onRefresh() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Refresh, null); Spacer(Modifier.width(8.dp)); Text("Listeyi yenile")
                    }
                    OutlinedButton(onClick = { menu = false; onDelete() }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Delete, null); Spacer(Modifier.width(8.dp)); Text("Sil")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { menu = false }) { Text("Kapat") } },
        )
    }
}

@Composable
private fun AddPlaylistDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onAdd(name, uri.toString())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("M3U Listesi Ekle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Liste adı (isteğe bağlı)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url, onValueChange = { url = it; error = null },
                    label = { Text("M3U adresi (http://...)") }, singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Hazır kaynaklar", style = MaterialTheme.typography.labelLarge, color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onAdd("Film Arşivi", ArchiveSource.SOURCE) }, modifier = Modifier.weight(1f)) { Text("🎬 Filmler") }
                    OutlinedButton(onClick = { onAdd("Türkiye (iptv-org)", SAMPLE_PLAYLIST) }, modifier = Modifier.weight(1f)) { Text("📺 TR TV") }
                }
                OutlinedButton(
                    onClick = {
                        try {
                            picker.launch(arrayOf("*/*"))
                        } catch (e: ActivityNotFoundException) {
                            error = "Bu cihazda dosya seçici yok. Adres girin."
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Cihazdan .m3u dosyası seç") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val u = url.trim()
                if (u.startsWith("http://", true) || u.startsWith("https://", true)) onAdd(name, u)
                else error = "Adres http:// veya https:// ile başlamalı"
            }) { Text("Ekle") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun HelpDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var source by remember { mutableStateOf(vm.updateSource) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        title = { Text("Yardım ve güncelleme") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        "• Kanala uzun bas: menü (izle, dublajlı izle, favori).\n" +
                            "• İzlerken: kumandada YUKARI/AŞAĞI veya CH+/CH−, telefonda yukarı/aşağı kaydır.\n" +
                            "• 🎬 Film arşivi: Internet Archive'daki yasal, telif süresi dolmuş filmler.\n" +
                            "• Dublaj: ⚙ Ayarlar'dan F-STUDIO (Colab) sunucusunu bağla, Ses Stüdyosu'nda sesini kaydet.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item { Text("Sürüm: v${Updater.currentName}", fontWeight = FontWeight.SemiBold) }
                item {
                    OutlinedTextField(source, { source = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Güncelleme kaynağı") },
                        placeholder = { Text("gitlab.com/grup/iptv-player") })
                }
                item {
                    Button(onClick = {
                        if (source.trim() != vm.updateSource) vm.saveUpdateSource(source) else vm.checkUpdate()
                        onDismiss()
                    }, modifier = Modifier.fillMaxWidth(), enabled = !vm.updateChecking) { Text("Güncellemeleri denetle") }
                }
            }
        },
    )
}

// ---------------------------------------------------------------- Kanallar

@Composable
private fun ChannelsScreen(vm: MainViewModel, playlist: Playlist) {
    val context = LocalContext.current
    val groups = remember(vm.channels, vm.broken) { vm.groups() }
    val visible = remember(vm.channels, vm.selectedGroup, vm.query, vm.favorites, vm.sortMode, vm.recent, vm.broken) { vm.visibleChannels() }
    var searching by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    var pickCountry by remember { mutableStateOf(false) }
    if (pickCountry) CountryPicker(vm.countries, onDismiss = { pickCountry = false }) { code ->
        pickCountry = false
        vm.openLive(code)
    }

    val play: (Int) -> Unit = { index ->
        PlayerActivity.start(context, visible, index, dub = vm.shouldAutoDub(visible[index]))
    }

    menuFor?.let { i ->
        val c = visible.getOrNull(i)
        if (c == null) {
            menuFor = null
        } else {
            ChannelMenu(
                c, c.url in vm.favorites,
                onDismiss = { menuFor = null },
                onPlay = { menuFor = null; play(i) },
                onDub = {
                    menuFor = null
                    if (vm.dubConfig.isComplete) PlayerActivity.start(context, visible, i, dub = true)
                    else vm.message = "Önce ⚙ Ayarlar'dan dublaj sunucusunu bağlayın (ana ekran, sağ üst)."
                },
                onFavorite = { menuFor = null; vm.toggleFavorite(c) },
            )
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(BackgroundGradient)) {
        val wide = maxWidth >= 720.dp
        Column(Modifier.fillMaxSize()) {
            // Başlık çubuğu
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.close() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri") }
                if (searching) {
                    val fr = remember { FocusRequester() }
                    OutlinedTextField(
                        value = vm.query, onValueChange = { vm.query = it },
                        placeholder = { Text("Kanal ara") }, singleLine = true,
                        modifier = Modifier.weight(1f).focusRequester(fr),
                    )
                    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
                    IconButton(onClick = { vm.query = ""; searching = false }) { Icon(Icons.Default.Close, "Kapat") }
                } else {
                    val country = vm.liveCountry
                    if (country != null) {
                        Row(
                            Modifier.padding(start = 4.dp).tvCard(outline = false) { pickCountry = true }
                                .background(SurfaceColor).padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(country.flag.ifBlank { "🌐" }, fontSize = 22.sp)
                            Spacer(Modifier.width(8.dp))
                            Text(country.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("  ▾", color = Muted)
                        }
                    }
                    Column(Modifier.weight(1f).padding(start = 8.dp)) {
                        if (country == null) Text(playlist.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${visible.size} " + (when (playlist.source) { ArchiveSource.SOURCE -> "film"; ArchiveSource.SOURCE_SERIES -> "bölüm"; else -> "kanal" }) + " · ${vm.selectedGroup}", style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
                    }
                    IconButton(onClick = { searching = true }) { Icon(Icons.Default.Search, "Ara") }
                    IconButton(onClick = { vm.refresh(playlist) }) { Icon(Icons.Default.Refresh, "Güncelle") }
                }
            }
            if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (vm.isArchive) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item { Text("Sırala:", color = Muted, style = MaterialTheme.typography.bodySmall) }
                    items(SortMode.entries) { m ->
                        val sel = m == vm.sortMode
                        Box(
                            Modifier.tvCard(selected = sel, outline = false, shape = CircleShape) { vm.sortMode = m }
                                .background(if (sel) Accent1.copy(alpha = 0.25f) else SurfaceColor)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) { Text(m.label, style = MaterialTheme.typography.labelLarge, color = if (sel) Accent1 else MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }

            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    LazyColumn(
                        Modifier.width(240.dp).fillMaxHeight(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(groups) { g -> GroupItem(g, g == vm.selectedGroup, Modifier.fillMaxWidth()) { vm.selectedGroup = g } }
                    }
                    ChannelGrid(visible, vm, play, { menuFor = it }, Modifier.weight(1f))
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(groups) { g -> GroupItem(g, g == vm.selectedGroup) { vm.selectedGroup = g } }
                }
                ChannelGrid(visible, vm, play, { menuFor = it }, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun GroupItem(name: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .tvCard(selected = selected, onClick = onClick)
            .background(if (selected) AccentGradient else Brush.linearGradient(listOf(SurfaceColor, SurfaceColor)))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            name, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ChannelGrid(list: List<Channel>, vm: MainViewModel, play: (Int) -> Unit, menu: (Int) -> Unit, modifier: Modifier) {
    if (list.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                if (vm.selectedGroup == MainViewModel.FAVORITES) "Favori yok. Kanala uzun basıp favorilere ekleyin." else "Kanal bulunamadı",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
        return
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (list.firstOrNull()?.url?.startsWith(ArchiveSource.SCHEME) == true) 104.dp else 112.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(list, key = { i, c -> "$i|${c.url}" }) { i, c ->
            ChannelCard(c, c.url in vm.favorites, onClick = { play(i) }, onLongClick = { menu(i) })
        }
    }
}

@Composable
private fun ChannelCard(c: Channel, favorite: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    if (c.url.startsWith(ArchiveSource.SCHEME)) { PosterCard(c, favorite, onClick, onLongClick); return }
    Column(
        Modifier
            .tvCard(onLongClick = onLongClick, onClick = onClick)
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 10f)
                .background(Brush.verticalGradient(listOf(Color(0xFF1F2937), Color(0xFF111827)))),
            contentAlignment = Alignment.Center,
        ) {
            val letter: @Composable () -> Unit = {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(AccentGradient),
                    contentAlignment = Alignment.Center,
                ) { Text(c.name.take(1).uppercase(), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White) }
            }
            if (c.logo != null) {
                SubcomposeAsyncImage(
                    model = c.logo, contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(14.dp),
                    loading = { letter() }, error = { letter() },
                )
            } else letter()
            if (favorite) {
                Icon(
                    Icons.Default.Favorite, "Favori", tint = Color(0xFFFF5370),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(18.dp),
                )
            }
        }
        Text(
            c.name, maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).height(34.dp),
        )
    }
}

@Composable
private fun ChannelMenu(
    c: Channel, favorite: Boolean, onDismiss: () -> Unit,
    onPlay: () -> Unit, onDub: () -> Unit, onFavorite: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(c.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPlay, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("İzle")
                }
                OutlinedButton(onClick = onDub, modifier = Modifier.fillMaxWidth()) { Text("🎙  Dublajlı izle (kendi sesimle)") }
                OutlinedButton(onClick = onFavorite, modifier = Modifier.fillMaxWidth()) {
                    Text(if (favorite) "★  Favorilerden çıkar" else "☆  Favorilere ekle")
                }
                Text(
                    "Dublaj yalnızca film/dizi gibi süresi belli videolarda çalışır, canlı kanallarda çalışmaz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

@Composable
internal fun DubSettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val cur = vm.dubConfig
    var pair by remember { mutableStateOf(cur.pairCode) }
    var url by remember { mutableStateOf(cur.url) }
    var pass by remember { mutableStateOf(cur.password) }
    var voice by remember { mutableStateOf(cur.voice) }
    val config = DubConfig(pair.trim(), url.trim(), pass, voice.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dublaj sunucusu (F-STUDIO)") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(
                        "Google Colab'da F-STUDIO-IPTV not defterini çalıştır. Ekranda çıkan eşleşme kodunu ve şifreni buraya gir.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item {
                    OutlinedTextField(pair, { pair = it }, label = { Text("Eşleşme kodu") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedTextField(url, { url = it }, label = { Text("ya da sunucu adresi (isteğe bağlı)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                }
                item {
                    OutlinedTextField(pass, { pass = it }, label = { Text("Şifre") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth())
                }
                item {
                    OutlinedButton(onClick = { vm.testDub(config) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Bağlan ve sesleri getir")
                    }
                }
                vm.dubTestMessage?.let { m -> item { Text(m, style = MaterialTheme.typography.bodySmall) } }
                item {
                    Button(
                        onClick = { vm.saveDubConfig(config); onDismiss(); vm.openStudio() },
                        enabled = (pair.isNotBlank() || url.isNotBlank()) && pass.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("🎙  Ses Stüdyosu: sesimi kaydet") }
                }
                vm.dubVoices?.let { voices ->
                    items(voices) { v ->
                        GroupItem(
                            v.name + if (v.ready) "" else "  (kayıt yok)", v.slug == voice, Modifier.fillMaxWidth(),
                        ) { voice = v.slug }
                    }
                }
                item {
                    OutlinedTextField(voice, { voice = it }, label = { Text("Ses (profil adı)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth())
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().tvCard(outline = false) { vm.setAutoDubPref(!vm.autoDub) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Yabancı filmleri otomatik dublajla aç")
                            Text("Türkçe olmayan film/diziye dokununca dublajlı başlar", style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        Switch(checked = vm.autoDub, onCheckedChange = { vm.setAutoDubPref(it) })
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { vm.saveDubConfig(config); onDismiss() }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

@Composable
private fun CountryPicker(countries: List<com.iptvplayer.app.data.Country>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val shown = remember(q, countries) {
        countries.filter { q.isBlank() || it.name.contains(q.trim(), true) || it.code.equals(q.trim(), true) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ülke seç") },
        text = {
            Column {
                OutlinedTextField(q, { q = it }, singleLine = true, placeholder = { Text("Ara") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(shown, key = { it.code }) { c ->
                        Row(
                            Modifier.fillMaxWidth().tvCard(outline = false) { onPick(c.code) }
                                .background(SurfaceColor).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(c.flag.ifBlank { "🌐" }, fontSize = 22.sp)
                            Spacer(Modifier.width(12.dp))
                            Text(c.name, Modifier.weight(1f))
                            Text(c.code, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
    )
}

/** Film/dizi afişi: dil rozeti (Türkçe değilse), yıl, puan, izlenme. */
@Composable
private fun PosterCard(c: Channel, favorite: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    Column(Modifier.tvCard(onLongClick = onLongClick, onClick = onClick).background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Brush.verticalGradient(listOf(Color(0xFF1F2937), Color(0xFF0B1220))))) {
            SubcomposeAsyncImage(
                model = c.logo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                error = { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("🎬", fontSize = 32.sp) } },
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
            val lang = c.language
            if (Lang.isForeign(lang)) {
                Row(
                    Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) { Text(Lang.badge(lang!!) + "  🎙", style = MaterialTheme.typography.labelSmall, color = Color.White) }
            } else if (lang == "tr") {
                Text("🇹🇷 Türkçe", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 6.dp, vertical = 3.dp))
            }
            if (favorite) Icon(Icons.Default.Favorite, "Favori", tint = Color(0xFFFF5370),
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                val meta = listOfNotNull(
                    c.year?.toString(),
                    c.rating?.let { "★ %.1f".format(it) },
                ).joinToString(" · ")
                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.labelSmall, color = Color(0xFFFCD34D))
                c.views?.let { Text(formatViews(it), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f)) }
            }
        }
        Text(
            M3uParser.cleanName(c.name).replace(Regex("\\s*\\(\\d{4}\\)$"), ""), maxLines = 2, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).height(34.dp),
        )
    }
}
