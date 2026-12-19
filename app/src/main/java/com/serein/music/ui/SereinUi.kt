package com.serein.music.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.navigation.compose.*
import com.serein.music.data.*
import java.util.Locale

private val Ink = Color(0xFF0A0C10)
private val Lime = Color(0xFFD0F576)
private val Violet = Color(0xFF7964E8)

@Composable fun SereinRoot(vm: MusicViewModel = hiltViewModel()) {
    val choice by vm.settings.theme.collectAsStateWithLifecycle(initialValue = "System")
    val dark = when (choice) { "Dark" -> true; "Light" -> false; else -> isSystemInDarkTheme() }
    val colors = if (dark) darkColorScheme(primary = Lime, background = Ink, surface = Color(0xFF171A20), secondary = Color(0xFFB6A8FF)) else lightColorScheme(primary = Color(0xFF416B10), background = Color(0xFFFAFAF7), surface = Color.White, secondary = Color(0xFF6650A4))
    MaterialTheme(colorScheme = colors) { Surface(Modifier.fillMaxSize()) { MainShell(vm) } }
}

@Composable private fun MainShell(vm: MusicViewModel) {
    val nav = rememberNavController()
    val back by nav.currentBackStackEntryAsState()
    val route = back?.destination?.route ?: "home"
    val tracks by vm.dao.tracks().collectAsStateWithLifecycle(initialValue = emptyList())
    val playlists by vm.dao.playlists().collectAsStateWithLifecycle(initialValue = emptyList())
    val downloads by vm.dao.downloads().collectAsStateWithLifecycle(initialValue = emptyList())
    val current = tracks.firstOrNull { it.id == vm.currentId } ?: vm.results.firstOrNull { it.id == vm.currentId }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) { vm.message?.let { snackbar.showSnackbar(it); vm.clearMessage() } }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (route !in listOf("player", "queue") && !route.startsWith("track/")) {
                Column {
                    if (current != null) MiniPlayer(current, vm.isPlaying, { nav.navigate("player") }, vm::toggle)
                    NavigationBar {
                        listOf(Triple("home", "Home", Icons.Default.Home), Triple("search", "Search", Icons.Default.Search), Triple("library", "Library", Icons.Default.LibraryMusic), Triple("settings", "Settings", Icons.Default.Settings)).forEach { (dest,label,icon) ->
                            NavigationBarItem(selected = route == dest, onClick = { nav.navigate(dest) { popUpTo("home") { saveState = true }; launchSingleTop = true; restoreState = true } }, icon = { Icon(icon, label) }, label = { Text(label) })
                        }
                    }
                }
            }
        }
    ) { inner ->
        NavHost(navController = nav, startDestination = "home", modifier = Modifier.padding(inner)) {
            composable("home") { HomeScreen(tracks, { nav.navigate("search") }, { nav.navigate("library") }, { t -> nav.navigate("track/${Uri.encode(t.id)}") }, { t -> vm.play(t, tracks.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }) }) }
            composable("search") { SearchScreen(vm, tracks, { t -> nav.navigate("track/${Uri.encode(t.id)}") }) }
            composable("library") { LibraryScreen(vm, tracks, playlists, { nav.navigate("collection/$it") }, { nav.navigate("playlist/$it") }, { t -> nav.navigate("track/${Uri.encode(t.id)}") }) }
            composable("collection/{kind}") { entry ->
                val kind = entry.arguments?.getString("kind") ?: ""
                val list = when (kind) { "Liked" -> tracks.filter { it.favorite }; "Downloads" -> tracks.filter { it.localPath != null }; "Local" -> tracks.filter { it.source == "Local" }; "History" -> tracks.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }; else -> emptyList() }
                TrackListScreen(kind, list, vm, { nav.popBackStack() }, { nav.navigate("track/${Uri.encode(it.id)}") })
            }
            composable("playlist/{id}") { entry ->
                val id = entry.arguments?.getString("id")?.toLongOrNull() ?: 0L
                val list by remember(id) { vm.dao.playlistTracks(id) }.collectAsStateWithLifecycle(initialValue = emptyList())
                val p = playlists.firstOrNull { it.id == id }
                PlaylistScreen(p, list, vm, { nav.popBackStack() }, { nav.navigate("track/${Uri.encode(it.id)}") })
            }
            composable("track/{id}") { entry ->
                val id = entry.arguments?.getString("id")
                val track = tracks.firstOrNull { it.id == id } ?: vm.results.firstOrNull { it.id == id }
                if (track != null) TrackDetails(track, playlists, downloads.firstOrNull { it.trackId == id }, vm) { nav.popBackStack() }
                else EmptyPage("Track no longer available") { nav.popBackStack() }
            }
            composable("player") { if (current != null) PlayerScreen(current, vm, { nav.popBackStack() }, { nav.navigate("queue") }, { nav.navigate("track/${Uri.encode(current.id)}") }) else EmptyPage("Nothing playing") { nav.popBackStack() } }
            composable("queue") { QueueScreen(vm) { nav.popBackStack() } }
            composable("settings") { SettingsScreen(vm, downloads, tracks) }
        }
    }
}

@Composable private fun Header(title: String, subtitle: String? = null, back: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back != null) IconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold); if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
@Composable private fun Art(size: Int = 56) {
    Box(Modifier.size(size.dp).background(Brush.linearGradient(listOf(Violet, Color(0xFF243F45), Color(0xFF8FAD54))), RoundedCornerShape((size / 6).dp)), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.MusicNote, null, Modifier.size((size * .42f).dp), tint = Color.White.copy(alpha = .9f))
    }
}
@Composable private fun TrackRow(t: Track, onClick: () -> Unit, onMore: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Art(); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f)) { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold); Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        IconButton(onClick = onMore) { Icon(Icons.Default.MoreVert, "Track details") }
    }
}
@Composable private fun HomeScreen(tracks: List<Track>, search: () -> Unit, library: () -> Unit, details: (Track) -> Unit, play: (Track) -> Unit) {
    val recent = tracks.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }.take(12)
    LazyColumn {
        item { Header("Serein", "A little more room for music.") }
        item {
            Column(Modifier.padding(20.dp).fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF5946A9), Color(0xFF1B3842))), RoundedCornerShape(28.dp)).padding(24.dp)) {
                Text("LISTEN OPENLY", color = Lime, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Spacer(Modifier.height(12.dp)); Text("Find something\nunexpected.", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(20.dp)); Button(onClick = search, colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color.Black)) { Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text("Explore music") }
            }
        }
        item { Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text("Recently played", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold); TextButton(onClick = library) { Text("Your library") } } }
        if (recent.isEmpty()) item { Text("Your listening history will appear here.", Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(recent, key = { it.id }) { t -> TrackRow(t, { play(t) }, { details(t) }) }
    }
}
@Composable private fun SearchScreen(vm: MusicViewModel, saved: List<Track>, details: (Track) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val actual = vm.results.map { t -> saved.firstOrNull { it.id == t.id } ?: t }
    LazyColumn {
        item { Header("Search", "Music from Wikimedia Commons") }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Artist, song, or genre") }, leadingIcon = { Icon(Icons.Default.Search, null) })
                Spacer(Modifier.width(8.dp)); Button(onClick = { vm.search(query) }, enabled = query.isNotBlank() && !vm.loading) { Text("Go") }
            }
        }
        if (vm.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(20.dp)) }
        if (!vm.loading && actual.isEmpty()) item { Text("Search for recordings. Availability and license details come from the source.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(actual, key = { it.id }) { t -> TrackRow(t, { vm.play(t, actual) }, { details(t) }) }
    }
}
@Composable private fun LibraryScreen(vm: MusicViewModel, tracks: List<Track>, playlists: List<Playlist>, collection: (String) -> Unit, openPlaylist: (Long) -> Unit, details: (Track) -> Unit) {
    var showCreate by remember { mutableStateOf(false) }; var name by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }
    if (showCreate) AlertDialog(onDismissRequest = { showCreate = false }, title = { Text("Create playlist") }, text = { OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true) }, confirmButton = { TextButton(onClick = { vm.createPlaylist(name); name = ""; showCreate = false }, enabled = name.isNotBlank()) { Text("Create") } }, dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Cancel") } })
    LazyColumn {
        item { Header("Your library", "Made personal, kept on your device.") }
        item { Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { FilledTonalButton(onClick = { showCreate = true }) { Icon(Icons.Default.Add, null); Text(" Playlist") }; OutlinedButton(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Import audio") } } }
        items(listOf("Liked" to Icons.Default.Favorite, "Downloads" to Icons.Default.DownloadDone, "History" to Icons.Default.History, "Local" to Icons.Default.PhoneAndroid)) { (label,icon) ->
            ListItem(headlineContent = { Text(label) }, leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) }, trailingContent = { Icon(Icons.Default.ChevronRight, null) }, modifier = Modifier.clickable { collection(label) })
        }
        item { Text("Playlists", Modifier.padding(20.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        if (playlists.isEmpty()) item { Text("Create a playlist to collect your favorites.", Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(playlists, key = { it.id }) { p -> ListItem(headlineContent = { Text(p.name) }, supportingContent = { Text("Personal playlist") }, leadingContent = { Art(48) }, trailingContent = { Icon(Icons.Default.ChevronRight, null) }, modifier = Modifier.clickable { openPlaylist(p.id) }) }
    }
}
@Composable private fun TrackListScreen(title: String, tracks: List<Track>, vm: MusicViewModel, back: () -> Unit, details: (Track) -> Unit) {
    LazyColumn { item { Header(title, "${tracks.size} tracks", back) }; if (tracks.isEmpty()) item { Text("Nothing here yet.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }; items(tracks, key = { it.id }) { t -> TrackRow(t, { vm.play(t, tracks) }, { details(t) }) } }
}
@Composable private fun PlaylistScreen(p: Playlist?, tracks: List<Track>, vm: MusicViewModel, back: () -> Unit, details: (Track) -> Unit) {
    if (p == null) { EmptyPage("Playlist not found", back); return }
    LazyColumn {
        item { Header(p.name, "${tracks.size} tracks", back) }
        item { Row(Modifier.padding(horizontal = 20.dp)) { if (tracks.isNotEmpty()) Button(onClick = { vm.play(tracks.first(), tracks) }) { Text("Play all") }; TextButton(onClick = { vm.deletePlaylist(p); back() }) { Text("Delete playlist") } } }
        if (tracks.isEmpty()) item { Text("Add tracks from their details page.", Modifier.padding(24.dp)) }
        items(tracks, key = { it.id }) { t -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { TrackRow(t, { vm.play(t, tracks) }, { details(t) }) }; IconButton(onClick = { vm.removeFromPlaylist(p.id, t) }) { Icon(Icons.Default.RemoveCircleOutline, "Remove from playlist") } } }
    }
}
@Composable private fun TrackDetails(t: Track, playlists: List<Playlist>, download: DownloadRecord?, vm: MusicViewModel, back: () -> Unit) {
    var choose by remember { mutableStateOf(false) }
    val context = LocalContext.current
    if (choose) AlertDialog(onDismissRequest = { choose = false }, title = { Text("Add to playlist") }, text = { Column { if (playlists.isEmpty()) Text("Create a playlist in your library first."); playlists.forEach { p -> TextButton(onClick = { vm.addToPlaylist(p, t); choose = false }) { Text(p.name) } } } }, confirmButton = { TextButton(onClick = { choose = false }) { Text("Done") } })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header("Track details", back = back)
        Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { Art(180) }
        Text(t.title, Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(t.artist, Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = { vm.play(t) }) { Icon(Icons.Default.PlayArrow, null); Text(" Play") }
            IconButton(onClick = { vm.favorite(t) }) { Icon(if (t.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, if (t.favorite) "Unlike" else "Like") }
            IconButton(onClick = { vm.addQueue(t) }) { Icon(Icons.Default.QueueMusic, "Add to queue") }
            IconButton(onClick = { choose = true }) { Icon(Icons.Default.PlaylistAdd, "Add to playlist") }
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("Offline", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        when {
            t.source == "Local" -> Text("This file is provided by your device. Its availability depends on the original location.", Modifier.padding(24.dp))
            t.localPath != null -> { Text("Available offline", Modifier.padding(horizontal = 24.dp, vertical = 8.dp)); TextButton(onClick = { vm.deleteDownload(t) }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Delete download") } }
            download?.status in listOf("Queued", "Downloading") -> { Text("${download?.status} · ${download?.progress ?: 0}%", Modifier.padding(24.dp)); TextButton(onClick = { vm.cancelDownload(t) }) { Text("Cancel download") } }
            t.canDownload -> { Button(onClick = { vm.download(t) }, modifier = Modifier.padding(24.dp)) { Icon(Icons.Default.Download, null); Text(if (download?.status == "Failed") " Retry download" else " Download") }; if (download?.status == "Failed") Text(download.error, Modifier.padding(horizontal = 24.dp), color = MaterialTheme.colorScheme.error) }
            else -> Text("Download unavailable: license or attribution information could not be verified.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Text("Source & attribution", Modifier.padding(horizontal = 24.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(listOf(t.source, t.license, t.attribution).filter { it.isNotBlank() }.joinToString("\n\n"), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium)
        if (t.pageUrl.startsWith("https://commons.wikimedia.org/")) TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(t.pageUrl))) }, modifier = Modifier.padding(horizontal = 16.dp)) { Text("Open source and full license details") }
    }
}
@Composable private fun MiniPlayer(t: Track, playing: Boolean, open: () -> Unit, toggle: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 8.dp), shape = RoundedCornerShape(14.dp), tonalElevation = 6.dp) {
        Row(Modifier.clickable(onClick = open).padding(8.dp), verticalAlignment = Alignment.CenterVertically) { Art(46); Spacer(Modifier.width(12.dp)); Column(Modifier.weight(1f)) { Text(t.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold); Text(t.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }; IconButton(onClick = toggle) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (playing) "Pause" else "Play") } }
    }
}
@Composable private fun PlayerScreen(t: Track, vm: MusicViewModel, back: () -> Unit, queue: () -> Unit, details: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF55418D), MaterialTheme.colorScheme.background))).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = back) { Icon(Icons.Default.KeyboardArrowDown, "Close player") }; Spacer(Modifier.weight(1f)); Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp); Spacer(Modifier.weight(1f)); IconButton(onClick = details) { Icon(Icons.Default.MoreVert, "Track details") } }
        Spacer(Modifier.height(30.dp)); Art(260); Spacer(Modifier.height(32.dp))
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(t.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text(t.artist, color = MaterialTheme.colorScheme.onSurfaceVariant) }; IconButton(onClick = { vm.favorite(t) }) { Icon(if (t.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favorite") } }
        Spacer(Modifier.height(16.dp))
        Slider(value = vm.position.coerceAtMost(vm.duration).toFloat(), onValueChange = { vm.seek(it.toLong()) }, valueRange = 0f..vm.duration.coerceAtLeast(1).toFloat())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(time(vm.position), style = MaterialTheme.typography.labelSmall); Text("-${time((vm.duration - vm.position).coerceAtLeast(0))}", style = MaterialTheme.typography.labelSmall) }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = vm::toggleShuffle) { Icon(Icons.Default.Shuffle, "Shuffle", tint = if (vm.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
            IconButton(onClick = vm::previous) { Icon(Icons.Default.SkipPrevious, "Previous", Modifier.size(36.dp)) }
            FilledIconButton(onClick = vm::toggle, modifier = Modifier.size(72.dp)) { Icon(if (vm.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (vm.isPlaying) "Pause" else "Play", Modifier.size(42.dp)) }
            IconButton(onClick = vm::next) { Icon(Icons.Default.SkipNext, "Next", Modifier.size(36.dp)) }
            IconButton(onClick = vm::toggleRepeat) { Icon(if (vm.repeat == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat", tint = if (vm.repeat != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface) }
        }
        Spacer(Modifier.height(28.dp)); OutlinedButton(onClick = queue) { Icon(Icons.Default.QueueMusic, null); Text("  View queue") }; Spacer(Modifier.height(24.dp))
    }
}
private fun time(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60) }
@Composable private fun QueueScreen(vm: MusicViewModel, back: () -> Unit) {
    LazyColumn { item { Header("Playing queue", "${vm.queue.size} tracks", back) }; items(vm.queue.size) { index -> val item = vm.queue[index]; ListItem(headlineContent = { Text(item.mediaMetadata.title?.toString() ?: "Track") }, supportingContent = { Text(item.mediaMetadata.artist?.toString().orEmpty()) }, leadingContent = { Art(48) }, trailingContent = { IconButton(onClick = { vm.removeQueue(index) }) { Icon(Icons.Default.Close, "Remove from queue") } }, modifier = Modifier.clickable { vm.player?.seekToDefaultPosition(index); vm.player?.play() }) } }
}
@Composable private fun SettingsScreen(vm: MusicViewModel, downloads: List<DownloadRecord>, tracks: List<Track>) {
    val theme by vm.settings.theme.collectAsStateWithLifecycle(initialValue = "System")
    val wifi by vm.settings.wifiOnly.collectAsStateWithLifecycle(initialValue = true)
    LazyColumn {
        item { Header("Settings", "Make Serein yours.") }
        item { Text("Appearance", Modifier.padding(horizontal = 20.dp, vertical = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        item { Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("System", "Light", "Dark").forEach { FilterChip(selected = theme == it, onClick = { vm.setTheme(it) }, label = { Text(it) }) } } }
        item { ListItem(headlineContent = { Text("Wi-Fi-only downloads") }, supportingContent = { Text("Uses unmetered networks; applies to new downloads.") }, trailingContent = { Switch(checked = wifi, onCheckedChange = vm::setWifi) }) }
        item { HorizontalDivider(); Text("Download center", Modifier.padding(20.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        if (downloads.isEmpty()) item { Text("No downloads yet.", Modifier.padding(horizontal = 20.dp)) }
        items(downloads, key = { it.trackId }) { d ->
            val track = tracks.firstOrNull { it.id == d.trackId }
            ListItem(headlineContent = { Text(track?.title ?: "Track") }, supportingContent = { Text("${d.status} · ${d.progress}% ${d.error}") }, trailingContent = { if (track != null) IconButton(onClick = { if (track.localPath != null) vm.deleteDownload(track) else vm.cancelDownload(track) }) { Icon(Icons.Default.Close, "Remove download") } })
        }
        item { HorizontalDivider(Modifier.padding(vertical = 12.dp)); Text("About Serein", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Text("Independent music player · 0.1.0\nStreaming and downloading use your internet connection. Source licenses and attribution are shown in track details.", Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
@Composable private fun EmptyPage(text: String, back: () -> Unit) { Column { Header(text, back = back) } }
