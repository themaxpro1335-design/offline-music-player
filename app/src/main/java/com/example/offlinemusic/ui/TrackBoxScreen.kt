package com.example.offlinemusic.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.offlinemusic.data.local.entity.SongEntity
import com.example.offlinemusic.data.cloud.ExternalTrack
import com.example.offlinemusic.data.cloud.CloudSong
import com.example.offlinemusic.data.cloud.CloudAlbum
import com.example.offlinemusic.data.cloud.CloudPublication
import com.example.offlinemusic.data.cloud.CloudAlbumCoverEditor
import com.example.offlinemusic.data.cloud.CloudAlbumTrackCover
import com.example.offlinemusic.data.cloud.TrackBoxCloudApi
import com.example.offlinemusic.data.repository.AlbumDraft
import com.example.offlinemusic.data.repository.AlbumTrackDraft
import com.example.offlinemusic.data.repository.SongDraft
import com.example.offlinemusic.ui.theme.TrackBoxTheme
import java.io.File

private val Night = Color(0xFF0B0B0D)
private val Panel = Color(0xEB16181F)
private val Ice = Color(0xFFFFCC00)
private val Blue = Color(0xFFFFB800)
private val Muted = Color(0xFF9A9AA2)
private val GoldLine = Color(0x55FFCC00)

@Composable
fun TrackBoxApp(viewModel: TrackBoxViewModel = viewModel()) {
    var classicTheme by remember { mutableStateOf(false) }
    TrackBoxTheme(classic = classicTheme) {
        TrackBoxMain(viewModel, classicTheme) { classicTheme = it }
    }
}

@Composable
private fun TrackBoxMain(vm: TrackBoxViewModel, classic: Boolean, onTheme: (Boolean) -> Unit) {
    val songs by vm.songs.collectAsStateWithLifecycle()
    val cloudSongs by vm.cloudSongs.collectAsStateWithLifecycle()
    val externalSearchResults by vm.externalSearchResults.collectAsStateWithLifecycle()
    val cloudAlbums by vm.cloudAlbums.collectAsStateWithLifecycle()
    val myPublications by vm.myPublications.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val playbackState by vm.playbackState.collectAsStateWithLifecycle()
    val waveGenre by vm.waveGenre.collectAsStateWithLifecycle()
    val waveOfflineOnly by vm.waveOfflineOnly.collectAsStateWithLifecycle()
    val waveOfflineStatus by vm.waveOfflineStatus.collectAsStateWithLifecycle()
    val waveMode by vm.waveMode.collectAsStateWithLifecycle()
    val networkUnavailable by vm.networkUnavailable.collectAsStateWithLifecycle()
    val russianBoyRelease by vm.russianBoyRelease.collectAsStateWithLifecycle()
    val hasUnplayedRussianBoyRelease by vm.hasUnplayedRussianBoyRelease.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf("Главная") }
    var selectedSong by remember { mutableStateOf<SongEntity?>(null) }
    var overflowSong by remember { mutableStateOf<SongEntity?>(null) }
    var fullPlayer by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showThemeDialog by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { if (tab == "Общий каталог") vm.refreshCloudCatalog() }
    LaunchedEffect(query, tab) { if (tab == "Поиск") { delay(450); vm.searchExternal(query) } }
    LaunchedEffect(message) {
        if (!message.isNullOrBlank()) {
            delay(3_000)
            vm.dismissMessage()
        }
    }
    LaunchedEffect(playbackState.mediaId, playbackState.metadataTitle, songs, cloudSongs) {
        vm.playerSongForMediaId(playbackState.mediaId)?.let { selectedSong = it }
    }

    Box(Modifier.fillMaxSize().background(Night)) {
        WinterBackdrop()
        if (fullPlayer && selectedSong != null) {
            FullPlayer(
                song = selectedSong!!,
                playing = playbackState.isPlaying,
                shuffled = playbackState.shuffle,
                repeating = playbackState.repeat,
                onClose = { fullPlayer = false },
                onPlay = vm::togglePlayback,
                onPrevious = { vm.previousTrack() },
                onNext = { vm.nextTrack() },
                onShuffle = { vm.setShuffle(!playbackState.shuffle) },
                onRepeat = { vm.setRepeat(!playbackState.repeat) },
                onFavorite = { vm.toggleFavorite(selectedSong!!) },
                isFavorite = favorites.any { it.songId == selectedSong!!.songId },
                positionMs = playbackState.positionMs,
                durationMs = playbackState.durationMs,
                onDownload = { vm.downloadCurrentCloudSong(selectedSong!!) },
                canDownload = vm.canDownloadSong(selectedSong!!),
                displayTitle = playbackState.metadataTitle?.takeIf { it.isNotBlank() } ?: selectedSong!!.title,
                displayArtist = playbackState.metadataArtist?.takeIf { it.isNotBlank() } ?: selectedSong!!.artistName,
                liveRadio = playbackState.liveRadio
            )
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
                Header(onSearch = { tab = "Поиск" }, onSettings = { vm.scanDeviceAudio(); showThemeDialog = true })
                if (networkUnavailable) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(top = 7.dp, bottom = 5.dp),
                        color = Color(0xFF28231A),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66FFCC00))
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Нет подключения к интернету", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Онлайн-воспроизведение приостановлено", color = Muted, fontSize = 10.sp)
                            }
                            TextButton(onClick = vm::activateOfflineWave) {
                                Text("Включить офлайн-волну", color = Ice, fontSize = 11.sp)
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                when (tab) {
                    "Главная" -> HomeScreen(
                        songs = songs,
                        favorites = favorites,
                        onAll = { tab = "Все песни" },
                        onFavorites = { tab = "Избранное" },
                        onPlaylist = { tab = "Плейлисты" },
                        onWave = { vm.playWave(waveGenre, waveOfflineOnly, true) },
                        waveGenre = waveGenre,
                        waveOfflineOnly = waveOfflineOnly,
                        offlineMode = waveOfflineStatus,
                        currentSong = selectedSong,
                        playing = playbackState.isPlaying,
                        onToggleWave = {
                            if (playbackState.mediaId == null) vm.playWave(waveGenre, waveOfflineOnly, true)
                            else vm.togglePlayback()
                        },
                        onChooseWave = { genre, offline, mode -> vm.playWave(genre, offline, true, mode) },
                        waveMode = waveMode,
                        onWaveModeChange = { mode -> vm.playWave(waveGenre, waveOfflineOnly, true, mode) },
                        onResetWave = vm::resetWave,
                        onFavoriteWave = { selectedSong?.let(vm::toggleFavorite) },
                        onPlay = { song -> selectedSong = song; vm.playSong(song) },
                        onFavorite = vm::toggleFavorite,
                        onMenu = { overflowSong = it },
                        newRelease = russianBoyRelease,
                        onPlayNewRelease = { release ->
                            val firstTrack = if (release.isAlbum) cloudSongs.firstOrNull { it.albumId == release.album?.id }
                                else release.song
                            firstTrack?.let { selectedSong = vm.asCloudPlayerSong(it) }
                            vm.playRussianBoyRelease(release)
                        },
                        onDismissNewRelease = vm::dismissRussianBoyRelease
                    )
                    "Все песни" -> SongLibrary(
                        title = "Все песни",
                        songs = songs,
                        favorites = favorites,
                        onPlay = { selectedSong = it; vm.playSong(it) },
                        onFavorite = vm::toggleFavorite,
                        onDelete = vm::deleteLocalSong
                    )
                    "Избранное" -> SongLibrary(
                        title = "Избранное",
                        songs = favorites,
                        favorites = favorites,
                        onPlay = { selectedSong = it; vm.playFavorites() },
                        onFavorite = vm::toggleFavorite,
                        onDelete = vm::deleteLocalSong
                    )
                    "Плейлисты" -> PlaylistScreen(playlists.map { it.title }, vm)
                    "Общий каталог" -> CloudCatalogScreen(
                        cloudSongs, cloudAlbums, vm::refreshCloudCatalog, vm::downloadCloudSong,
                        onPlaySong = { selectedSong = vm.asCloudPlayerSong(it); vm.playCloudSong(it) },
                        onPlayAlbum = { album ->
                            cloudSongs.firstOrNull { it.albumId == album.id }?.let { selectedSong = vm.asCloudPlayerSong(it) }
                            vm.playCloudAlbum(album)
                        },
                        onDownloadAlbum = vm::downloadCloudAlbum
                    )
                    "Профиль" -> ProfileScreen(
                        sessionId = session.artistId,
                        nickname = session.nickname.orEmpty(),
                        songs = songs,
                        favoritesCount = favorites.size,
                        playlistCount = playlists.size,
                        classic = classic,
                        onTheme = onTheme,
                        vm = vm
                    )
                    "Поиск" -> SearchScreen(
                        query = query,
                        onQuery = { query = it },
                        externalTracks = externalSearchResults,
                        onPlayExternal = vm::playExternalTrack,
                        songs = songs.filter { it.title.contains(query, true) || it.artistName.contains(query, true) },
                        favorites = favorites,
                        onPlay = { selectedSong = it; vm.playSong(it) },
                        onFavorite = vm::toggleFavorite,
                        onDelete = vm::deleteLocalSong
                    )
                    else -> SongLibrary("Все песни", songs, favorites, { selectedSong = it; vm.playSong(it) }, vm::toggleFavorite, vm::deleteLocalSong)
                }
                }
                Spacer(Modifier.height(8.dp))
                if (selectedSong != null) MiniPlayer(
                    song = selectedSong!!,
                    playing = playbackState.isPlaying,
                    progress = if (playbackState.durationMs > 0L) (playbackState.positionMs.toFloat() / playbackState.durationMs).coerceIn(0f, 1f) else 0f,
                    positionMs = playbackState.positionMs, durationMs = playbackState.durationMs,
                    shuffled = playbackState.shuffle, repeating = playbackState.repeat,
                    favorite = favorites.any { it.songId == selectedSong!!.songId },
                    onOpen = { fullPlayer = true }, onPlay = vm::togglePlayback,
                    onPrevious = vm::previousTrack, onNext = vm::nextTrack,
                    onShuffle = { vm.setShuffle(!playbackState.shuffle) }, onRepeat = { vm.setRepeat(!playbackState.repeat) },
                    onFavorite = { vm.toggleFavorite(selectedSong!!) },
                    onSeek = vm::seekTo,
                    onDownload = { vm.downloadCurrentCloudSong(selectedSong!!) },
                    displayTitle = playbackState.metadataTitle?.takeIf { it.isNotBlank() } ?: selectedSong!!.title,
                    displayArtist = playbackState.metadataArtist?.takeIf { it.isNotBlank() } ?: selectedSong!!.artistName,
                    liveRadio = playbackState.liveRadio
                )
                BottomNavigation(tab, hasUnplayedRussianBoyRelease) { tab = it }
            }
        }
        if (overflowSong != null) {
            val item = overflowSong!!
            AlertDialog(
                onDismissRequest = { overflowSong = null },
                title = { TrackMenuHeader(item.title, item.artistName, item.coverPath, item.originalAuthorName.takeIf { item.isCoverOrReupload }) },
                text = { Text("Действия с треком", color = Muted) },
                confirmButton = {
                    Row {
                        TextButton(onClick = { overflowSong = null; vm.toggleFavorite(item) }) { Text("В избранное", color = Ice) }
                        if (item.audioPath.startsWith("http://") || item.audioPath.startsWith("https://")) {
                            TextButton(onClick = { overflowSong = null; vm.downloadCurrentCloudSong(item) }) { Text("Скачать", color = Ice) }
                        }
                    }
                },
                dismissButton = { TextButton(onClick = { overflowSong = null }) { Text("Закрыть", color = Muted) } }
            )
        }
        if (showThemeDialog) { AlertDialog(onDismissRequest = { showThemeDialog = false }, title = { Text("Оформление TrackBox") }, text = { Column { TextButton(onClick = { onTheme(false); showThemeDialog = false }) { Text("Чёрно-золотая тема", color = Ice) }; TextButton(onClick = { onTheme(true); showThemeDialog = false }) { Text("Классическая жёлтая тема", color = Ice) } } }, confirmButton = { TextButton(onClick = { showThemeDialog = false }) { Text("Закрыть") } }) }
        if (!message.isNullOrBlank()) {
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 76.dp, start = 18.dp, end = 18.dp),
                color = Color(0xFF173B65),
                shape = RoundedCornerShape(14.dp),
                shadowElevation = 8.dp
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(message.orEmpty(), color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    IconButton(onClick = vm::dismissMessage) { Icon(Icons.Default.Close, null, tint = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun WinterBackdrop() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF0B0B0D))

        val silhouette = Color(0x381A2639) // #1A2639 at approximately 22% opacity.
        fun pine(cx: Float, base: Float, height: Float, width: Float) {
            for (tier in 0..2) {
                val top = base - height * (0.94f - tier * 0.27f)
                val bottom = base - height * (0.60f - tier * 0.20f)
                val half = width * (0.25f + tier * 0.12f)
                val shape = androidx.compose.ui.graphics.Path().apply {
                    moveTo(cx, top)
                    lineTo(cx - half, bottom)
                    lineTo(cx + half, bottom)
                    close()
                }
                drawPath(shape, silhouette)
            }
        }

        // Distant tree line and darker foreground trees stay low behind the content.
        for (i in 0..14) {
            val x = size.width * i / 14f
            pine(x, size.height * .91f, size.height * (.17f + (i % 3) * .025f), size.width * .095f)
        }
        for (i in 0..9) {
            val x = size.width * i / 9f + size.width * .025f
            pine(x, size.height * 1.01f, size.height * (.25f + (i % 2) * .035f), size.width * .14f)
        }

        // Small wooden cabin silhouette: no white roof or bright outlines.
        val cabin = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * .68f, size.height * .91f)
            lineTo(size.width * .81f, size.height * .81f)
            lineTo(size.width * .94f, size.height * .91f)
            lineTo(size.width * .94f, size.height * 1.01f)
            lineTo(size.width * .68f, size.height * 1.01f)
            close()
        }
        drawPath(cabin, silhouette)
        val roof = androidx.compose.ui.graphics.Path().apply {
            moveTo(size.width * .66f, size.height * .92f)
            lineTo(size.width * .81f, size.height * .79f)
            lineTo(size.width * .96f, size.height * .92f)
            close()
        }
        drawPath(roof, silhouette)
        val windowGlow = Color(0x59FFCC00) // Warm window light at approximately 35%.
        drawRoundRect(windowGlow, androidx.compose.ui.geometry.Offset(size.width * .72f, size.height * .93f),
            androidx.compose.ui.geometry.Size(size.width * .025f, size.height * .018f), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
        drawRoundRect(windowGlow, androidx.compose.ui.geometry.Offset(size.width * .86f, size.height * .93f),
            androidx.compose.ui.geometry.Size(size.width * .025f, size.height * .018f), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
    }
    FallingSnow(Modifier.fillMaxSize())
}

@Composable
private fun FallingSnow(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "winter-snow")
    val far by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(19000, easing = LinearEasing), RepeatMode.Restart), label = "far-snow")
    val middle by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(14500, easing = LinearEasing), RepeatMode.Restart), label = "middle-snow")
    val near by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart), label = "near-snow")
    Canvas(modifier) {
        fun layer(progress: Float, count: Int, radius: Float, drift: Float) {
            for (i in 0 until count) {
                val baseX = ((i * 47 + 13) % 101) / 100f * size.width
                val phase = (i % 17) / 17f
                val yProgress = (progress + phase) % 1f
                val x = baseX + kotlin.math.sin((yProgress * 6.28318f + phase) * 1.6f) * drift
                drawCircle(Color(0xFFEAF4FF).copy(alpha = .20f), radius,
                    androidx.compose.ui.geometry.Offset(x, yProgress * size.height))
            }
        }
        layer(far, 17, 1.0.dp.toPx(), 4.dp.toPx())
        layer(middle, 12, 1.35.dp.toPx(), 7.dp.toPx())
        layer(near, 7, 1.7.dp.toPx(), 10.dp.toPx())
    }
}
@Composable
private fun Header(onSearch:()->Unit,onSettings:()->Unit) {
 Row(Modifier.fillMaxWidth().height(72.dp),verticalAlignment=Alignment.CenterVertically) {
  Canvas(Modifier.size(34.dp)) { listOf(.42f,.72f,1f,.62f,.86f).forEachIndexed { i,h -> drawRoundRect(Color(0xFFFFCC00),androidx.compose.ui.geometry.Offset(size.width*i*.21f,size.height*(1-h)/2),androidx.compose.ui.geometry.Size(size.width*.13f,size.height*h),androidx.compose.ui.geometry.CornerRadius(5f)) } }
  Column(Modifier.weight(1f).padding(start=8.dp)) { Text("ТрекБокс",color=Color.White,fontSize=22.sp,fontWeight=FontWeight.Bold); Text("Офлайн • Моя музыка",color=Muted,fontSize=10.sp) }
  IconButton(onClick=onSearch,modifier=Modifier.size(40.dp)) { Icon(Icons.Default.Search,"Поиск",tint=Color.White,modifier=Modifier.size(21.dp)) }
  IconButton(onClick=onSettings,modifier=Modifier.size(40.dp)) { Icon(Icons.Default.Settings,"Настройки",tint=Color.White,modifier=Modifier.size(21.dp)) }
 }
}
@Composable
private fun HomeScreen(
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    onAll: () -> Unit,
    onFavorites: () -> Unit,
    onPlaylist: () -> Unit,
    onWave: () -> Unit,
    waveGenre: String?,
    waveOfflineOnly: Boolean,
    offlineMode: Boolean,
    waveMode: String,
    onWaveModeChange: (String) -> Unit,
    currentSong: SongEntity?,
    playing: Boolean,
    onToggleWave: () -> Unit,
    onChooseWave: (String?, Boolean, String) -> Unit,
    onResetWave: () -> Unit,
    onFavoriteWave: () -> Unit,
    onPlay: (SongEntity) -> Unit,
    onFavorite: (SongEntity) -> Unit,
    onMenu: (SongEntity) -> Unit,
    newRelease: CloudRelease?,
    onPlayNewRelease: (CloudRelease) -> Unit,
    onDismissNewRelease: () -> Unit
) {
 var page by remember { mutableIntStateOf(0) }
 var showWaveSettings by remember { mutableStateOf(false) }
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
  if (newRelease != null) {
   item(key = "russian-boy-release") {
    RussianBoyReleaseCard(newRelease, onPlay = { onPlayNewRelease(newRelease) }, onDismiss = onDismissNewRelease)
   }
  }
  item {
   MyWaveCard(
    genre = waveGenre,
    offlineMode = offlineMode,
    waveMode = waveMode,
    onWaveModeChange = onWaveModeChange,
    currentSong = currentSong,
    playing = playing,
    onPlayPause = onToggleWave,
    onShake = onWave,
    onChooseGenre = { showWaveSettings = true },
    onReset = onResetWave,
    onFavorite = onFavoriteWave,
    isFavorite = currentSong != null && favorites.any {
        it.songId == currentSong.songId ||
            (it.title.equals(currentSong.title, true) && it.artistName.equals(currentSong.artistName, true))
    }
   )
  }
  item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Моя музыка",color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text("Все  ›",color=Ice,modifier=Modifier.clickable(onClick=onAll))} }
  item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){MusicTile("♫","Все песни",songs.size.toString()+" треков",onAll,Modifier.weight(1f));MusicTile("♡","Избранное",favorites.size.toString()+" треков",onFavorites,Modifier.weight(1f))} }
  item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Недавно добавленные",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text("Все  ›",color=Ice,modifier=Modifier.clickable(onClick=onAll))} }
  if(songs.isEmpty()) item { EmptyCard("♫","Музыка пока не найдена","Добавь песни через Профиль или выбери аудиофайл.") }
  item { LazyRow(horizontalArrangement=Arrangement.spacedBy(11.dp)){items(songs.take(12),key={it.songId}){song->
   Column(Modifier.width(112.dp)){Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp)).background(Color(0xFF302817))){
    if(song.coverPath!=null)AsyncImage(File(song.coverPath),null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop) else Icon(Icons.Default.MusicNote,null,tint=Ice,modifier=Modifier.align(Alignment.Center).size(38.dp))
    FilledIconButton(onClick={onPlay(song)},modifier=Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp),colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color.White,contentColor=Color.Black)){Icon(Icons.Default.PlayArrow,null)}
   };Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f).clickable{onPlay(song)}.padding(top=5.dp)){Text(song.title,color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1);Text(song.artistName,color=Muted,fontSize=10.sp,maxLines=1)};IconButton(onClick={onMenu(song)},modifier=Modifier.size(27.dp)){Icon(Icons.Default.MoreVert,null,tint=Muted)}}}
  }}}
 }
 if (showWaveSettings) {
  WaveGenreSheet(
   selectedGenre = waveGenre,
   offlineOnly = waveOfflineOnly,
   selectedMode = waveMode,
   onSelect = { genre, offline, mode -> showWaveSettings = false; onChooseWave(genre, offline, mode) },
   onDismiss = { showWaveSettings = false }
  )
 }
}
@Composable
private fun MyWaveCard(
    genre: String?,
    offlineMode: Boolean,
    waveMode: String,
    onWaveModeChange: (String) -> Unit,
    currentSong: SongEntity?,
    playing: Boolean,
    onPlayPause: () -> Unit,
    onShake: () -> Unit,
    onChooseGenre: () -> Unit,
    onReset: () -> Unit,
    onFavorite: () -> Unit,
    isFavorite: Boolean
) {
    val transition = rememberInfiniteTransition(label = "wave-glow")
    val pulse by transition.animateFloat(
        initialValue = .88f, targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(2400, easing = androidx.compose.animation.core.FastOutSlowInEasing), RepeatMode.Reverse),
        label = "wave-pulse"
    )
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(25.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF17130F), Color(0xFF101116), Night)))
            .padding(horizontal = 13.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf("Музыка", "Радио", "Всё вместе").forEach { mode ->
                FilterChip(
                    selected = waveMode == mode,
                    onClick = { onWaveModeChange(mode) },
                    label = { Text(mode, fontSize = 10.sp, maxLines = 1) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ice, selectedLabelColor = Night)
                )
            }
        }
        if (offlineMode) Text("Офлайн-режим • Играем скачанное", color = Ice, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(genre ?: "Все жанры", color = Ice, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
            if (genre != null) {
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(25.dp).clip(CircleShape).background(Ice).clickable(onClick = onReset), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Close, "Сбросить жанр", tint = Night, modifier = Modifier.size(16.dp))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(238.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(250.dp).blur(42.dp)) {
                val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
                drawCircle(Brush.radialGradient(listOf(Color(0xCCFFCC00), Color(0x88FF7A00), Color.Transparent)), radius = size.minDimension * .43f * pulse, center = center)
                drawCircle(Brush.radialGradient(listOf(Color(0x66FF3D28), Color.Transparent)), radius = size.minDimension * .48f, center = androidx.compose.ui.geometry.Offset(size.width * .72f, size.height * .32f))
                drawCircle(Brush.radialGradient(listOf(Color(0x5577A9C9), Color.Transparent)), radius = size.minDimension * .34f, center = androidx.compose.ui.geometry.Offset(size.width * .28f, size.height * .72f))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Моя волна", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(15.dp))
                Box(Modifier.size(94.dp).shadow(18.dp, CircleShape).clip(CircleShape).background(Ice).clickable(onClick = onPlayPause), contentAlignment = Alignment.Center) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (playing) "Пауза" else "Слушать волну", tint = Color.Black, modifier = Modifier.size(48.dp))
                }
            }
        }
        Surface(
            Modifier.fillMaxWidth().padding(horizontal = 3.dp),
            color = Color(0xCC242428), shape = RoundedCornerShape(40.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x22FFFFFF))
        ) {
            Row(Modifier.height(66.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF302817)), contentAlignment = Alignment.Center) {
                    val cover = currentSong?.coverPath
                    if (!cover.isNullOrBlank()) {
                        AsyncImage(model = if (cover.startsWith("http")) cover else File(cover), contentDescription = "Обложка текущего трека",
                            modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    } else Icon(Icons.Default.MusicNote, null, tint = Ice)
                }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(currentSong?.title ?: "Выбери жанр и слушай", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text(currentSong?.artistName ?: "TrackBox • Моя волна", color = Muted, fontSize = 11.sp, maxLines = 1)
                }
                IconButton(onClick = onFavorite) {
                    Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "В избранное", tint = if (isFavorite) Ice else Color.White)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 17.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            WaveAction(Icons.Default.Shuffle, "Встряхнуть\nволну", onShake)
            WaveAction(Icons.Default.Tune, "Выбрать\nжанр", onChooseGenre)
            WaveAction(Icons.Default.Replay, "Назад к\nпривычному", onReset)
        }
    }
}

@Composable
private fun WaveAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(Modifier.width(94.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Ice, modifier = Modifier.size(31.dp))
        Text(label, color = Color.White, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WaveGenreSheet(
    selectedGenre: String?,
    offlineOnly: Boolean,
    selectedMode: String,
    onSelect: (String?, Boolean, String) -> Unit,
    onDismiss: () -> Unit
) {
    var offline by remember(offlineOnly) { mutableStateOf(offlineOnly) }
    var mode by remember(selectedMode) { mutableStateOf(selectedMode) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color(0xFF111216), contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp)) {
            Text("Настроить мою волну", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("Выбери настроение — TrackBox соберёт очередь из всех исполнителей.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 5.dp))
            Text("Режим волны", color = Ice, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Музыка", "Радио", "Всё вместе").forEach { item ->
                    FilterChip(
                        selected = mode == item,
                        onClick = { mode = item },
                        label = { Text(item, fontSize = 10.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ice, selectedLabelColor = Night)
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Источник музыки", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(if (offline) "Только песни, сохранённые на устройстве" else when (mode) {
                        "Радио" -> "Живые жанровые радиостанции"
                        "Всё вместе" -> "3–4 песни, затем радиостанция"
                        else -> "Общий каталог + моя музыка + внешние источники"
                    }, color = Muted, fontSize = 10.sp)
                }
                Switch(checked = offline, onCheckedChange = { offline = it }, colors = SwitchDefaults.colors(checkedThumbColor = Night, checkedTrackColor = Ice))
            }
            Text("Жанры", color = Ice, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 9.dp))
            val genres = listOf("Шансон", "Поп", "Рэп / Хип-хоп", "Рок", "Электроника", "Фонк", "Лирика", "Дворовая", "Инструментал", "Другое")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = selectedGenre == null, onClick = { onSelect(null, offline, mode) }, label = { Text("Все жанры") },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ice, selectedLabelColor = Night))
                genres.forEach { genre ->
                    FilterChip(selected = selectedGenre == genre, onClick = { onSelect(genre, offline, mode) }, label = { Text(genre) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ice, selectedLabelColor = Night))
                }
            }
            Button(onClick = { onSelect(selectedGenre, offline, mode) }, modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ice, contentColor = Night)) {
                Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(7.dp)); Text("Запустить волну", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RussianBoyReleaseCard(
    release: CloudRelease,
    onPlay: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        onClick = onPlay,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(19.dp),
        color = Color(0xEB16181F),
        border = androidx.compose.foundation.BorderStroke(1.dp, Brush.linearGradient(listOf(Color(0xFFFFE29A), Color(0xAAFFBF45), Color(0x553F83A5)))),
        shadowElevation = 12.dp
    ) {
        Row(
            Modifier.background(Brush.linearGradient(listOf(Color(0xEB16181F), Color(0xEB12141A))))
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(42.dp).shadow(10.dp, CircleShape).background(Color(0x44FFCC55), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, null, tint = Color(0xFFFFD77A), modifier = Modifier.size(25.dp))
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    if (release.isAlbum) "У Russian Boy новый альбом!" else "У Russian Boy новая песня!",
                    color = Color(0xFFFFE3A0), fontSize = 13.sp, fontWeight = FontWeight.Bold
                )
                Text(release.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("Нажми, чтобы слушать", color = Color(0xFFB9C7D2), fontSize = 10.sp)
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, "Скрыть новинку", tint = Color(0xFFD5DCE2), modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun MusicTile(icon:String,title:String,subtitle:String,onClick:()->Unit,modifier:Modifier=Modifier) {
 Surface(modifier.height(91.dp).clickable(onClick=onClick),color=Panel,shape=RoundedCornerShape(17.dp),border=androidx.compose.foundation.BorderStroke(0.8.dp,Brush.linearGradient(listOf(Color(0x77FFCC66),Color(0x334A7BA8)))),shadowElevation=8.dp){Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xEB16181F),Color(0xEB12141A))),RoundedCornerShape(17.dp)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){Text(icon,color=Ice,fontSize=27.sp,fontWeight=FontWeight.Bold);Column(Modifier.weight(1f).padding(start=9.dp)){Text(title,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(subtitle,color=Muted,fontSize=10.sp)};Text("›",color=Ice,fontSize=23.sp)}}
}

@Composable
private fun SongLibrary(
    title: String,
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    onPlay: (SongEntity) -> Unit,
    onFavorite: (SongEntity) -> Unit,
    onDelete: (SongEntity) -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(songs.size.toString() + " треков", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        if (songs.isEmpty()) EmptyCard("♫", "Здесь пока пусто", "Добавь музыку через Профиль.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(songs, key = { it.songId }) { song ->
                SongRow(song, favorites.any { it.songId == song.songId }, { onPlay(song) }, { onFavorite(song) }, { onDelete(song) })
            }
        }
    }
}

@Composable
private fun SearchScreen(
    query: String,
    onQuery: (String) -> Unit,
    externalTracks: List<ExternalTrack>,
    onPlayExternal: (ExternalTrack) -> Unit,
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    onPlay: (SongEntity) -> Unit,
    onFavorite: (SongEntity) -> Unit,
    onDelete: (SongEntity) -> Unit = {}
) {
    Column(Modifier.fillMaxSize()) {
        Text("Поиск музыки", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 10.dp),
            placeholder = { Text("Название песни или исполнитель…", color = Muted) },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = Ice) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                focusedBorderColor = Ice, unfocusedBorderColor = Color(0x664A7BA8),
                cursorColor = Ice
            )
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(externalTracks, key = { it.id }) { track ->
                Surface(color = Panel, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable { onPlayExternal(track) }) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!track.coverUrl.isNullOrBlank()) AsyncImage(track.coverUrl, null, Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else Icon(Icons.Default.Public, null, tint = Ice, modifier = Modifier.size(48.dp).padding(10.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${track.artist} • ${track.provider}", color = Muted, fontSize = 11.sp, maxLines = 1)
                        }
                        Icon(Icons.Default.PlayArrow, "Слушать", tint = Ice)
                    }
                }
            }
            items(songs, key = { it.songId }) { song ->
                SongRow(song, favorites.any { it.songId == song.songId }, { onPlay(song) }, { onFavorite(song) }, { onDelete(song) })
            }
        }
    }
}

@Composable
private fun TrackMenuHeader(title: String, artist: String, coverPath: String?, originalAuthor: String?) {
    Row(
        Modifier.widthIn(min = 220.dp, max = 290.dp).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!coverPath.isNullOrBlank()) {
            AsyncImage(
                model = coverModel(coverPath),
                contentDescription = "Обложка песни",
                modifier = Modifier.size(60.dp).clip(RoundedCornerShape(12.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            Box(
                Modifier.size(60.dp).clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF4A3510), Color(0xFF11141D)))),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.MusicNote, null, tint = Ice, modifier = Modifier.size(28.dp)) }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2)
            Text(artist, color = Muted, fontSize = 11.sp, maxLines = 1)
            if (!originalAuthor.isNullOrBlank()) Text("Оригинал: $originalAuthor", color = Ice, fontSize = 9.sp, maxLines = 1)
        }
    }
}

private fun coverModel(path: String): Any =
    if (path.startsWith("https://") || path.startsWith("http://")) path else File(path)

@Composable
private fun SongRow(song: SongEntity, favorite: Boolean, onPlay: () -> Unit, onFavorite: () -> Unit, onDelete: () -> Unit = {}) {
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Surface(
        color = Panel,
        shape = RoundedCornerShape(15.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, Brush.linearGradient(listOf(Color(0x66FFCC66), Color(0x334A7BA8)))), shadowElevation = 7.dp
    ) {
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xEB16181F), Color(0xEB12141A))), RoundedCornerShape(16.dp)).clickable(onClick = onPlay).padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (song.coverPath != null) {
                AsyncImage(model = File(song.coverPath), contentDescription = "Обложка",
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)) .background(Brush.verticalGradient(listOf(Color(0xFF3A2B0D), Color(0xFF17140D)))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MusicNote, null, tint = Ice)
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(song.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(song.artistName, color = Muted, fontSize = 11.sp, maxLines = 1)
                if (song.isCoverOrReupload) {
                    Text("Перезалив • " + (song.originalAuthorName ?: "автор не указан"), color = Ice, fontSize = 9.sp, maxLines = 1)
                }
            }
            IconButton(onClick = onFavorite) {
                Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null,
                    tint = if (favorite) Color(0xFFFF78A7) else Muted)
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Default.MoreVert, null, tint = Muted) }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    TrackMenuHeader(song.title, song.artistName, song.coverPath, song.originalAuthorName.takeIf { song.isCoverOrReupload })
                    Divider(color = GoldLine)
                    DropdownMenuItem(text = { Text("Удалить с устройства") }, leadingIcon = { Icon(Icons.Default.Delete, null) }, onClick = {
                        menuExpanded = false
                        confirmDelete = true
                    })
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить песню?") },
        text = { Text("«${song.title}» и её локальные файлы будут удалены с устройства. В общем каталоге песня останется.") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Удалить", color = Color(0xFFFF7777)) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } }
    )
}

@Composable
private fun MiniPlayer(
    song: SongEntity, playing: Boolean, onOpen: () -> Unit, onPlay: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit, progress: Float,
    positionMs: Long, durationMs: Long, shuffled: Boolean, repeating: Boolean,
    favorite: Boolean, onShuffle: () -> Unit, onRepeat: () -> Unit,
    onFavorite: () -> Unit, onSeek: (Long) -> Unit, onDownload: () -> Unit,
    displayTitle: String, displayArtist: String, liveRadio: Boolean
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxWidth().padding(bottom = 7.dp).clickable(onClick = onOpen),
        color = Color(0xEB16181F), shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, Brush.linearGradient(listOf(Color(0x88FFCC66), Color(0x334A7BA8)))), shadowElevation = 12.dp) {
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xEB16181F),Color(0xEB12141A))),RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.coverPath != null) AsyncImage(coverModel(song.coverPath), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                else Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3A2B0D),Color(0xFF17140D)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Ice) }
                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    Text(displayTitle, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    Text(displayArtist, color = Muted, fontSize = 10.sp, maxLines = 1)
                }
                IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Ice) }
                Box {
                    IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.MoreVert, null, tint = Muted) }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        TrackMenuHeader(song.title, song.artistName, song.coverPath, song.originalAuthorName.takeIf { song.isCoverOrReupload })
                        if (song.audioPath.startsWith("http://") || song.audioPath.startsWith("https://")) {
                            DropdownMenuItem(
                                text = { Text("Скачать в офлайн") },
                                leadingIcon = { Icon(Icons.Default.Download, null) },
                                onClick = { menuExpanded = false; onDownload() }
                            )
                        }
                    }
                }
            }
            if (!liveRadio) {
                Slider(value = progress.coerceIn(0f, 1f), onValueChange = { if (durationMs > 0L) onSeek((durationMs * it).toLong()) },
                    modifier = Modifier.fillMaxWidth().height(25.dp),
                    colors = SliderDefaults.colors(thumbColor = Ice, activeTrackColor = Ice, inactiveTrackColor = Color(0xFF49433A)))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(positionMs), color = Muted, fontSize = 9.sp)
                    Text(formatDuration(durationMs), color = Muted, fontSize = 9.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onShuffle, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Shuffle, null, tint = if (shuffled) Ice else Muted) }
                IconButton(onClick = onPrevious, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(25.dp)) }
                FilledIconButton(onClick = onPlay, modifier = Modifier.size(47.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ice, contentColor = Color.Black)) {
                    Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(27.dp))
                }
                IconButton(onClick = onNext, modifier = Modifier.size(40.dp)) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(25.dp)) }
                IconButton(onClick = onRepeat, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.Repeat, null, tint = if (repeating) Ice else Muted) }
            }
        }
    }
}

@Composable
private fun FullPlayer(
    song: SongEntity,
    playing: Boolean,
    shuffled: Boolean,
    repeating: Boolean,
    onClose: () -> Unit,
    onPlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onFavorite: () -> Unit,
    isFavorite: Boolean,
    positionMs: Long,
    durationMs: Long,
    onDownload: () -> Unit,
    canDownload: Boolean,
    displayTitle: String,
    displayArtist: String,
    liveRadio: Boolean
) {
    var lyricsTab by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF12345A), Night, Color.Black)))) {
        if (song.coverPath != null) {
            AsyncImage(coverModel(song.coverPath), null, Modifier.fillMaxSize().blur(22.dp), alpha = .18f)
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Default.KeyboardArrowDown, "Назад", tint = Color.White) }
                Spacer(Modifier.weight(1f))
                Text("СЕЙЧАС ИГРАЕТ", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onFavorite) { Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = if (isFavorite) Color(0xFFFF78A7) else Color.White) }
            }
            Spacer(Modifier.weight(.7f))
            if (!lyricsTab) {
                if (song.coverPath != null) {
                    AsyncImage(coverModel(song.coverPath), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(Color(0xFF3A2B0D), Color(0xFF11141D)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = Ice, modifier = Modifier.size(120.dp))
                    }
                }
                Spacer(Modifier.height(26.dp))
                Text(displayTitle, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(displayArtist, color = Muted, fontSize = 15.sp)
                if (song.isCoverOrReupload && !song.originalAuthorName.isNullOrBlank()) {
                    Text("Оригинальный автор: ${song.originalAuthorName}", color = Ice, fontSize = 11.sp)
                }
                if (canDownload) {
                    FilledTonalButton(onClick = onDownload, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF332A16), contentColor = Ice)) {
                        Icon(Icons.Default.Download, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Скачать в офлайн")
                    }
                }
                Spacer(Modifier.height(24.dp))
                if (!liveRadio) {
                    LinearProgressIndicator(progress = { if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = Ice, trackColor = Color(0x5538BDF8))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(positionMs), color = Muted, fontSize = 10.sp)
                        Text(formatDuration(durationMs), color = Muted, fontSize = 10.sp)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onShuffle) { Icon(Icons.Default.Shuffle, null, tint = if (shuffled) Ice else Muted) }
                    IconButton(onClick = onPrevious) { Icon(Icons.Default.SkipPrevious, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
                    FilledIconButton(onClick = onPlay, modifier = Modifier.size(66.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Ice, contentColor = Night)) {
                        Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, modifier = Modifier.size(36.dp))
                    }
                    IconButton(onClick = onNext) { Icon(Icons.Default.SkipNext, null, tint = Color.White, modifier = Modifier.size(36.dp)) }
                    IconButton(onClick = onRepeat) { Icon(Icons.Default.Repeat, null, tint = if (repeating) Ice else Muted) }
                }
            } else {
                Text("Текст песни", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                Text(song.lyrics?.takeIf { it.isNotBlank() } ?: "Текст песни пока не добавлен.", color = Color(0xFFE5F3FF), fontSize = 16.sp, lineHeight = 25.sp)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(bottom = 22.dp), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = { lyricsTab = false }) { Text("Плеер", color = if (!lyricsTab) Ice else Muted) }
                TextButton(onClick = { lyricsTab = true }) { Text("Текст песни", color = if (lyricsTab) Ice else Muted) }
            }
        }
    }
}

@Composable
private fun BottomNavigation(selected: String, newReleaseBadge: Boolean, onSelect: (String) -> Unit) {
 val tabs=listOf(Triple("Главная",Icons.Default.Home,"Главная"),Triple("Общий каталог",Icons.Default.CloudDownload,"Общий каталог"),Triple("Плейлисты",Icons.Default.QueueMusic,"Плейлисты"),Triple("Избранное",Icons.Default.Favorite,"Избранное"),Triple("Профиль",Icons.Default.Person,"Профиль"))
 Surface(Modifier.fillMaxWidth().padding(bottom=5.dp),color=Color(0xF21A1918),shape=RoundedCornerShape(28.dp),border=androidx.compose.foundation.BorderStroke(1.dp,GoldLine),shadowElevation=8.dp) {
  Row(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=5.dp)) {
   tabs.forEach { (label,icon,key) ->
    val active=selected==key
    Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).clickable{onSelect(key)}.padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally) {
     Box(Modifier.size(25.dp), contentAlignment=Alignment.Center) {
      Icon(icon,null,tint=if(active)Ice else Muted,modifier=Modifier.size(21.dp))
      if (label=="Общий каталог" && newReleaseBadge) {
       Box(Modifier.align(Alignment.TopEnd).size(8.dp).shadow(7.dp,CircleShape).background(Color(0xFFFFD76A),CircleShape))
      }
     }
     Text(label,color=if(active)Ice else Muted,fontSize=9.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)
    }
   }
  }
 }
}

@Composable
private fun ArtistMiniAvatar(path: String?, label: String, api: TrackBoxCloudApi) {
    Box(
        Modifier.size(24.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Ice, Color(0xFF8A5A00)))),
        contentAlignment = Alignment.Center
    ) {
        if (!path.isNullOrBlank()) {
            AsyncImage(
                model = api.publicUrl("covers", path),
                contentDescription = "Аватар исполнителя",
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop
            )
        } else {
            Text(label.firstOrNull()?.uppercaseChar()?.toString() ?: "♪", color = Night, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun CloudCatalogScreen(
    songs: List<CloudSong>,
    albums: List<CloudAlbum>,
    onRefresh: () -> Unit,
    onDownload: (CloudSong) -> Unit,
    onPlaySong: (CloudSong) -> Unit,
    onPlayAlbum: (CloudAlbum) -> Unit,
    onDownloadAlbum: (CloudAlbum) -> Unit
) {
    val api = remember { TrackBoxCloudApi() }
    var selectedAlbum by remember { mutableStateOf<CloudAlbum?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Общий каталог", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("Музыка сообщества TrackBox", color = Muted, fontSize = 11.sp)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, "Обновить каталог", tint = Ice) }
        }
        if (albums.isNotEmpty()) {
            Text("Альбомы • ${albums.size}", color = Ice, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp, bottom = 7.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                items(albums, key = { it.id }) { album ->
                    Surface(color = Panel, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine), modifier = Modifier.width(145.dp).clickable { selectedAlbum = album }) {
                        Column(Modifier.padding(10.dp)) {
                            if (album.coverPath != null) AsyncImage(api.publicUrl("covers", album.coverPath), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            else Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3A2B0D),Color(0xFF17140D)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.Album, null, tint = Ice, modifier = Modifier.size(34.dp)) }
                            Text(album.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtistMiniAvatar(album.avatarPath, album.artistNickname.ifBlank { album.artistName }, api)
                                Text(album.artistName, color = Muted, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
                            }
                            FilledTonalButton(
                                onClick = { onPlayAlbum(album) },
                                modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF332A16), contentColor = Ice),
                                contentPadding = PaddingValues(horizontal = 7.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Text("Слушать", fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Песни", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${songs.size} треков", color = Muted, fontSize = 11.sp)
        }
        if (songs.isEmpty()) {
            EmptyCard("♫", "Пока нет опубликованных песен", "Загляни позже — новые треки появятся здесь.")
        } else LazyColumn(verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
            items(songs, key = { it.id }) { song ->
                var menuExpanded by remember { mutableStateOf(false) }
                Surface(color = Panel, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (song.coverPath != null) AsyncImage(api.publicUrl("covers", song.coverPath), null, Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF3A2B0D),Color(0xFF17140D)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Ice, modifier = Modifier.size(27.dp)) }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp).clickable { onPlaySong(song) }) {
                            Text(song.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ArtistMiniAvatar(song.avatarPath, song.artistNickname.ifBlank { song.artistName }, api)
                                Text(song.artistName, color = Muted, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(start = 5.dp))
                            }
                            if (song.isReupload && !song.originalAuthor.isNullOrBlank()) Text("Оригинал: ${song.originalAuthor}", color = Ice, fontSize = 9.sp, maxLines = 1)
                        }
                        IconButton(onClick = { onPlaySong(song) }, modifier = Modifier.size(38.dp)) { Icon(Icons.Default.PlayArrow, "Слушать онлайн", tint = Ice) }
                        Box {
                            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.MoreVert, "Меню трека", tint = Muted) }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                TrackMenuHeader(song.title, song.artistName, song.coverPath?.let { api.publicUrl("covers", it) }, song.originalAuthor.takeIf { song.isReupload })
                                DropdownMenuItem(
                                    text = { Text("Скачать в офлайн") },
                                    leadingIcon = { Icon(Icons.Default.Download, null) },
                                    onClick = { menuExpanded = false; onDownload(song) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val album = selectedAlbum
    if (album != null) {
        val albumTracks = songs.filter { it.albumId == album.id }.sortedBy { it.createdAtMillis }
        AlertDialog(
            onDismissRequest = { selectedAlbum = null },
            title = {
                Column {
                    Text(album.title, color = Color.White, fontWeight = FontWeight.Bold)
                    Text("${albumTracks.size} треков • ${album.artistName}", color = Muted, fontSize = 11.sp)
                }
            },
            text = {
                if (albumTracks.isEmpty()) Text("В этом альбоме пока нет опубликованных песен.", color = Muted)
                else LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 390.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    items(albumTracks, key = { it.id }) { track ->
                        Surface(color = Panel, shape = RoundedCornerShape(12.dp)) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(track.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                    Text(track.artistName, color = Muted, fontSize = 10.sp, maxLines = 1)
                                }
                                IconButton(onClick = { onPlaySong(track) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.PlayArrow, "Слушать онлайн", tint = Ice) }
                                IconButton(onClick = { onDownload(track) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Download, "Скачать в офлайн", tint = Ice) }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onDownloadAlbum(album) }, enabled = albumTracks.isNotEmpty()) {
                        Icon(Icons.Default.Download, null, tint = Ice)
                        Text("Скачать весь альбом", color = Ice)
                    }
                    TextButton(onClick = { selectedAlbum = null }) { Text("Закрыть", color = Muted) }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedAlbum = null; onPlayAlbum(album) }, enabled = albumTracks.isNotEmpty()) {
                    Icon(Icons.Default.PlayArrow, null, tint = Ice)
                    Text("Слушать альбом", color = Ice)
                }
            }
        )
    }
}

@Composable
private fun PlaylistScreen(names: List<String>, vm: TrackBoxViewModel) {
    var showCreate by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Плейлисты", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Button(onClick = { showCreate = true }, colors = ButtonDefaults.buttonColors(containerColor = Ice, contentColor = Night)) {
                Icon(Icons.Default.Add, null); Text("Создать")
            }
        }
        if (names.isEmpty()) EmptyCard("▤", "Плейлистов пока нет", "Создай свою первую подборку.")
        names.forEach { name ->
            Surface(Modifier.fillMaxWidth().padding(top = 9.dp), color = Panel, shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.QueueMusic, null, tint = Ice)
                    Text(name, color = Color.White, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    }
    if (showCreate) AlertDialog(
        onDismissRequest = { showCreate = false },
        title = { Text("Новый плейлист") },
        text = { OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Название") }, singleLine = true) },
        confirmButton = { TextButton(onClick = { if (title.isNotBlank()) { vm.createPlaylist(title); title = ""; showCreate = false } }) { Text("Создать") } },
        dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Отмена") } }
    )
}

@Composable
private fun ProfileScreen(
    sessionId: Long?,
    nickname: String,
    songs: List<SongEntity>,
    favoritesCount: Int,
    playlistCount: Int,
    classic: Boolean,
    onTheme: (Boolean) -> Unit,
    vm: TrackBoxViewModel
) {
    var performer by remember { mutableStateOf("") }
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var isRegister by remember { mutableStateOf(true) }
    var uploadSong by remember { mutableStateOf(false) }
    var uploadAlbum by remember { mutableStateOf(false) }
    val performerName by vm.performerName.collectAsStateWithLifecycle()
    val avatarPath by vm.avatarPath.collectAsStateWithLifecycle()
    val uploadProgress by vm.uploadProgress.collectAsStateWithLifecycle()
    val cloudApi = remember { TrackBoxCloudApi() }
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.updateAvatar(uri)
    }
    val myPublications by vm.myPublications.collectAsStateWithLifecycle()
    val albumCoverEditor by vm.albumCoverEditor.collectAsStateWithLifecycle()
    var selectedAlbumTrackCovers by remember(albumCoverEditor?.id) { mutableStateOf<Map<String, Uri>>(emptyMap()) }
    var publicationToDelete by remember { mutableStateOf<CloudPublication?>(null) }
    var publicationToEditGenre by remember { mutableStateOf<CloudPublication?>(null) }
    LaunchedEffect(sessionId) {
        vm.loadPerformerName(sessionId)
        vm.loadMyPublications()
        if (sessionId != null) vm.loadArtistProfile()
    }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            item { Text("Профиль", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            if (uploadProgress != null) {
                item {
                    Surface(
                        color = Panel,
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Ice, strokeWidth = 2.dp)
                                Text(uploadProgress.orEmpty(), color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(start = 10.dp))
                            }
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth().padding(top = 9.dp),
                                color = Ice,
                                trackColor = Color(0x553A3425)
                            )
                        }
                    }
                }
            }
            item {
                Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                            Box(
                                Modifier.fillMaxSize().clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(Ice, Color(0xFF8A5A00)))),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!avatarPath.isNullOrBlank()) {
                                    AsyncImage(
                                        model = cloudApi.publicUrl("covers", avatarPath!!),
                                        contentDescription = "Аватар исполнителя",
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                                    )
                                } else {
                                    Text(
                                        nickname.firstOrNull()?.uppercaseChar()?.toString() ?: "T",
                                        color = Night, fontSize = 34.sp, fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (sessionId != null) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).size(29.dp).clip(CircleShape)
                                        .background(Color(0xFF24211A))
                                        .clickable { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.CameraAlt, "Изменить аватар", tint = Ice, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(if (sessionId != null) performerName ?: nickname else "Мой ТрекБокс", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(if (sessionId != null) "Аккаунт исполнителя" else "Личный офлайн-плеер", color = Muted, fontSize = 12.sp)
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatCard("Всего песен", songs.size.toString(), Modifier.weight(1f))
                    StatCard("В избранном", favoritesCount.toString(), Modifier.weight(1f))
                    StatCard("Плейлисты", playlistCount.toString(), Modifier.weight(1f))
                }
            }
            if (sessionId == null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = Color(0xEB16181F),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text(if (isRegister) "Регистрация исполнителя" else "Вход исполнителя", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            OutlinedTextField(value = performer, onValueChange = { performer = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                label = { Text("Имя исполнителя / группы") }, singleLine = true)
                            OutlinedTextField(value = login, onValueChange = { login = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                label = { Text("Псевдоним") }, singleLine = true)
                            OutlinedTextField(value = password, onValueChange = { password = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                label = { Text("Пароль") }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                            Button(
                                onClick = { if (isRegister) vm.register(performer, login, password) else vm.login(login, password) },
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Ice, contentColor = Night)
                            ) { Text(if (isRegister) "Создать аккаунт" else "Войти") }
                            TextButton(onClick = { isRegister = !isRegister }) {
                                Text(if (isRegister) "Уже есть аккаунт? Войти" else "Создать новый аккаунт", color = Ice)
                            }
                            Text("Аккаунт TrackBox • пароль от 8 символов. Публикации будут доступны в общем каталоге.", color = Muted, fontSize = 11.sp)
                        }
                    }
                }
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { uploadSong = true }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Ice, contentColor = Night)) { Text("Выложить песню") }
                        OutlinedButton(onClick = { uploadAlbum = true }, modifier = Modifier.weight(1f)) { Text("Выложить альбом", color = Ice) }
                    }
                }
                item {
                    Column(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Мои публикации", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            IconButton(onClick = vm::loadMyPublications) { Icon(Icons.Default.Refresh, null, tint = Ice) }
                        }
                        if (myPublications.isEmpty()) Text("Пока нет опубликованных песен и альбомов.", color = Muted, fontSize = 12.sp)
                        else myPublications.forEach { publication ->
                            Surface(Modifier.fillMaxWidth().padding(bottom = 7.dp), color = Panel, shape = RoundedCornerShape(13.dp), border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine)) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(if (publication.isAlbum) Icons.Default.Album else Icons.Default.MusicNote, null, tint = Ice)
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                                        Text(publication.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text((if (publication.isAlbum) "Альбом" else "Песня") + " • " + publication.genre, color = Muted, fontSize = 10.sp)
                                    }
                                    IconButton(onClick = { publicationToEditGenre = publication }) {
                                        Icon(Icons.Default.Tune, "Изменить жанр", tint = Ice)
                                    }
                                    if (publication.isAlbum) {
                                        IconButton(onClick = { vm.loadAlbumCoverEditor(publication.id) }) {
                                            Icon(Icons.Default.Edit, "Изменить обложки треков", tint = Ice)
                                        }
                                    }
                                    IconButton(onClick = { publicationToDelete = publication }) { Icon(Icons.Default.Delete, "Удалить публикацию", tint = Color(0xFFFF7777)) }
                                }
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(onClick = vm::logout, modifier = Modifier.fillMaxWidth()) { Text("Выйти из аккаунта", color = Muted) }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Классическая жёлтая тема", color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
                    Switch(checked = classic, onCheckedChange = onTheme, colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFFFFCC00)))
                }
            }
            item { Text("ТрекБокс • офлайн-плеер", color = Muted, fontSize = 10.sp) }
        }
    }

    if (publicationToDelete != null) AlertDialog(
        onDismissRequest = { publicationToDelete = null },
        title = { Text("Удалить публикацию?") },
        text = { Text("Точно удалить из общего доступа? «${publicationToDelete!!.title}»") },
        confirmButton = { TextButton(onClick = { val item = publicationToDelete!!; publicationToDelete = null; vm.deleteCloudPublication(item) }) { Text("Удалить", color = Color(0xFFFF7777)) } },
        dismissButton = { TextButton(onClick = { publicationToDelete = null }) { Text("Отмена") } }
    )
    if (publicationToEditGenre != null) {
        GenreEditDialog(
            publication = publicationToEditGenre!!,
            onClose = { publicationToEditGenre = null },
            onSave = { genre ->
                val item = publicationToEditGenre!!
                publicationToEditGenre = null
                vm.updatePublicationGenre(item, genre)
            }
        )
    }
    albumCoverEditor?.let { editor ->
        AlbumCoverEditDialog(
            editor = editor,
            cloudApi = cloudApi,
            selectedCovers = selectedAlbumTrackCovers,
            onSelectCover = { songId, uri -> selectedAlbumTrackCovers = selectedAlbumTrackCovers + (songId to uri) },
            onSave = { vm.saveAlbumTrackCovers(editor.id, selectedAlbumTrackCovers) },
            onClose = vm::closeAlbumCoverEditor
        )
    }
    if (uploadSong && sessionId != null) SongUploadDialog(sessionId, vm) { uploadSong = false }
    if (uploadAlbum && sessionId != null) AlbumUploadDialog(sessionId, nickname, vm) { uploadAlbum = false }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier, color = Panel, shape = RoundedCornerShape(13.dp)) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = Ice, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Muted, fontSize = 9.sp, maxLines = 1)
        }
    }
}

@Composable
private fun CoverPickerCard(cover: Uri?, onPick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF2A2110), Color(0xFF11141D))))
            .clickable(onClick = onPick), contentAlignment = Alignment.Center) {
            if (cover != null) AsyncImage(model = cover, contentDescription = "Предпросмотр обложки",
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Album, null, tint = Ice, modifier = Modifier.size(54.dp))
                Text("Выбрать обложку", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text("Квадратное изображение", color = Muted, fontSize = 11.sp)
            }
        }
        OutlinedButton(onClick = onPick, modifier = Modifier.fillMaxWidth().padding(top = 7.dp)) {
            Icon(Icons.Default.Image, null); Spacer(Modifier.width(6.dp)); Text(if (cover == null) "Выбрать обложку" else "Заменить")
        }
    }
}

@Composable
private fun SongUploadDialog(artistId: Long, vm: TrackBoxViewModel, onClose: () -> Unit) {
    var audio by remember { mutableStateOf<Uri?>(null) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var lyrics by remember { mutableStateOf("") }
    var original by remember { mutableStateOf("") }
    var reupload by remember { mutableStateOf(false) }
    var genre by remember { mutableStateOf("Другое") }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { audio = it }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { cover = it }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Выложить песню") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                OutlinedButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.AudioFile, null); Text(if (audio == null) "Выбрать аудиофайл" else "Аудиофайл выбран")
                }
                OutlinedTextField(title, { title = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Название песни") })
                OutlinedTextField(lyrics, { lyrics = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Текст песни (необязательно)") }, minLines = 3)
                Text("Жанр песни", color = Ice, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                GenreChips(genre) { genre = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Авторская", color = Color.White)
                    Spacer(Modifier.width(5.dp))
                    Switch(checked = reupload, onCheckedChange = { reupload = it })
                    Text("Перезалив", color = Color.White)
                }
                if (reupload) OutlinedTextField(original, { original = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя оригинального автора *") })
                CoverPickerCard(cover = cover, onPick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (audio != null && title.isNotBlank() && (!reupload || original.isNotBlank())) {
                    vm.addSong(artistId, SongDraft(title, audio!!, lyrics, reupload, original.takeIf { reupload }, cover, genre))
                    onClose()
                }
            }) { Text("Опубликовать", color = Ice) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}


private fun formatDuration(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    return (totalSeconds / 60L).toString() + ":" + (totalSeconds % 60L).toString().padStart(2, '0')
}

private data class AlbumTrackForm(val audio: Uri? = null, val title: String = "", val lyrics: String = "", val cover: Uri? = null)

@Composable
private fun AlbumUploadDialog(artistId: Long, nickname: String, vm: TrackBoxViewModel, onClose: () -> Unit) {
    var albumTitle by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf(nickname) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var genre by remember { mutableStateOf("Другое") }
    val tracks = remember { mutableStateListOf<AlbumTrackForm>() }
    var pickIndex by remember { mutableIntStateOf(-1) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { cover = it }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && pickIndex in tracks.indices) tracks[pickIndex] = tracks[pickIndex].copy(audio = uri)
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Выложить альбом") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 500.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                OutlinedTextField(albumTitle, { albumTitle = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Название альбома") })
                OutlinedTextField(artist, { artist = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Исполнитель") })
                CoverPickerCard(cover = cover, onPick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
                Text("Жанр альбома и всех его треков", color = Ice, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp))
                GenreChips(genre) { genre = it }
                tracks.forEachIndexed { index, track ->
                    key(index) {
                        AlbumTrackFormCard(
                            index = index,
                            track = track,
                            onPickAudio = { pickIndex = index; audioPicker.launch(arrayOf("audio/*")) },
                            onChange = { tracks[index] = it }
                        )
                    }
                }
                TextButton(onClick = { tracks.add(AlbumTrackForm()) }) { Icon(Icons.Default.Add, null); Text("Добавить трек в альбом") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (albumTitle.isNotBlank() && tracks.isNotEmpty() && tracks.all { it.audio != null && it.title.isNotBlank() }) {
                    vm.addAlbum(artistId, AlbumDraft(albumTitle, artist, cover, tracks.map { AlbumTrackDraft(it.title, it.audio!!, it.lyrics, coverUri = it.cover) }, genre))
                    onClose()
                }
            }) { Text("Опубликовать альбом", color = Ice) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
    )
}

@Composable
private fun AlbumTrackFormCard(
    index: Int,
    track: AlbumTrackForm,
    onPickAudio: () -> Unit,
    onChange: (AlbumTrackForm) -> Unit
) {
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onChange(track.copy(cover = uri))
    }
    Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Column(Modifier.padding(9.dp)) {
            Text("Трек " + (index + 1), color = Ice, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onPickAudio, modifier = Modifier.fillMaxWidth()) {
                Text(if (track.audio == null) "Выбрать аудио" else "Аудио выбрано")
            }
            OutlinedTextField(track.title, { onChange(track.copy(title = it)) }, modifier = Modifier.fillMaxWidth(), label = { Text("Название песни") })
            OutlinedTextField(track.lyrics, { onChange(track.copy(lyrics = it)) }, modifier = Modifier.fillMaxWidth(), label = { Text("Текст песни") }, minLines = 2)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (track.cover != null) {
                    AsyncImage(
                        model = track.cover,
                        contentDescription = "Предпросмотр обложки трека",
                        modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                } else {
                    Box(Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF28231A)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = Muted)
                    }
                }
                OutlinedButton(
                    onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.padding(start = 10.dp)
                ) {
                    Icon(Icons.Default.Image, null)
                    Spacer(Modifier.width(5.dp))
                    Text(if (track.cover == null) "Обложка трека" else "Заменить")
                }
            }
        }
    }
}

@Composable
private fun AlbumCoverEditDialog(
    editor: CloudAlbumCoverEditor,
    cloudApi: TrackBoxCloudApi,
    selectedCovers: Map<String, Uri>,
    onSelectCover: (String, Uri) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Column {
                Text("Изменить обложки", color = Color.White, fontWeight = FontWeight.Bold)
                Text(editor.title, color = Muted, fontSize = 12.sp)
            }
        },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 470.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text("Общая обложка альбома", color = Ice, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (!editor.coverPath.isNullOrBlank()) {
                    AsyncImage(
                        model = cloudApi.publicUrl("covers", editor.coverPath),
                        contentDescription = "Общая обложка альбома",
                        modifier = Modifier.fillMaxWidth().height(116.dp).padding(top = 5.dp).clip(RoundedCornerShape(12.dp)),
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop
                    )
                }
                Text("Индивидуальные обложки песен", color = Ice, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 13.dp, bottom = 7.dp))
                if (editor.tracks.isEmpty()) Text("В альбоме пока нет треков.", color = Muted)
                editor.tracks.forEach { track ->
                    AlbumCoverEditTrackRow(
                        track = track,
                        fallbackCoverPath = editor.coverPath,
                        cloudApi = cloudApi,
                        selectedCover = selectedCovers[track.id],
                        onSelect = { onSelectCover(track.id, it) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = selectedCovers.isNotEmpty()) { Text("Сохранить обложки", color = Ice) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена", color = Muted) } }
    )
}

@Composable
private fun AlbumCoverEditTrackRow(
    track: CloudAlbumTrackCover,
    fallbackCoverPath: String?,
    cloudApi: TrackBoxCloudApi,
    selectedCover: Uri?,
    onSelect: (Uri) -> Unit
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSelect(uri)
    }
    val currentCover: Any? = selectedCover
        ?: (track.coverPath ?: fallbackCoverPath)?.let { cloudApi.publicUrl("covers", it) }
    Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 7.dp)) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (currentCover != null) {
                AsyncImage(
                    model = currentCover,
                    contentDescription = "Обложка песни ${track.title}",
                    modifier = Modifier.size(52.dp).clip(RoundedCornerShape(9.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
            } else {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF28231A)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MusicNote, null, tint = Muted)
                }
            }
            Text(track.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            IconButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Icons.Default.Edit, "Выбрать обложку песни", tint = Ice)
            }
        }
    }
}

@Composable
private fun GenreChips(selected: String, onSelected: (String) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        items(TrackBoxGenres) { genre ->
            FilterChip(
                selected = selected == genre,
                onClick = { onSelected(genre) },
                label = { Text(genre, fontSize = 11.sp) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Ice, selectedLabelColor = Night)
            )
        }
    }
}

@Composable
private fun GenreEditDialog(publication: CloudPublication, onClose: () -> Unit, onSave: (String) -> Unit) {
    var selected by remember(publication.id) { mutableStateOf(publication.genre) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Жанр публикации", color = Color.White) },
        text = {
            Column {
                Text(publication.title, color = Muted, fontSize = 12.sp)
                TrackBoxGenres.forEach { genre ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { selected = genre }.padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selected == genre, onClick = { selected = genre }, colors = RadioButtonDefaults.colors(selectedColor = Ice))
                        Text(genre, color = Color.White, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(selected) }) { Text("Сохранить", color = Ice) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена", color = Muted) } }
    )
}

@Composable
private fun EmptyCard(icon: String, title: String, description: String) {
    Surface(color = Panel, shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(icon, color = Ice, fontSize = 34.sp)
            Text(title, color = Color.White, fontWeight = FontWeight.Bold)
            Text(description, color = Muted, fontSize = 12.sp)
        }
    }
}
