package com.example.offlinemusic.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import com.example.offlinemusic.data.cloud.CloudSong
import com.example.offlinemusic.data.cloud.CloudAlbum
import com.example.offlinemusic.data.cloud.TrackBoxCloudApi
import com.example.offlinemusic.data.repository.AlbumDraft
import com.example.offlinemusic.data.repository.AlbumTrackDraft
import com.example.offlinemusic.data.repository.SongDraft
import com.example.offlinemusic.ui.theme.TrackBoxTheme
import java.io.File

private val Night = Color(0xFF0B0B0D)
private val Panel = Color(0xFF1C1F2A)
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
    val cloudAlbums by vm.cloudAlbums.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val playbackState by vm.playbackState.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf("Главная") }
    var selectedSong by remember { mutableStateOf<SongEntity?>(null) }
    var fullPlayer by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var showThemeDialog by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { if (tab == "Общий каталог") vm.refreshCloudCatalog() }
    LaunchedEffect(playbackState.mediaId, songs) {
        val activeId = playbackState.mediaId?.toLongOrNull()
        if (activeId != null) songs.firstOrNull { it.songId == activeId }?.let { selectedSong = it }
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
                durationMs = playbackState.durationMs
            )
        } else {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
                Header(onSearch = { tab = "Поиск" }, onSettings = { vm.scanDeviceAudio(); showThemeDialog = true })
                Box(Modifier.weight(1f)) {
                when (tab) {
                    "Главная" -> HomeScreen(
                        songs = songs,
                        favorites = favorites,
                        onAll = { tab = "Все песни" },
                        onFavorites = { tab = "Избранное" },
                        onPlaylist = { tab = "Плейлисты" },
                        onWave = {
                            if (songs.isNotEmpty()) {
                                selectedSong = songs.random()
                                vm.playMyWave()
                            }
                        },
                        onPlay = { song -> selectedSong = song; vm.playSong(song) },
                        onFavorite = vm::toggleFavorite
                    )
                    "Все песни" -> SongLibrary(
                        title = "Все песни",
                        songs = songs,
                        favorites = favorites,
                        onPlay = { selectedSong = it; vm.playSong(it) },
                        onFavorite = vm::toggleFavorite
                    )
                    "Избранное" -> SongLibrary(
                        title = "Избранное",
                        songs = favorites,
                        favorites = favorites,
                        onPlay = { selectedSong = it; vm.playFavorites() },
                        onFavorite = vm::toggleFavorite
                    )
                    "Плейлисты" -> PlaylistScreen(playlists.map { it.title }, vm)
                    "Общий каталог" -> CloudCatalogScreen(cloudSongs, cloudAlbums, vm::refreshCloudCatalog, vm::downloadCloudSong)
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
                        songs = songs.filter { it.title.contains(query, true) || it.artistName.contains(query, true) },
                        favorites = favorites,
                        onPlay = { selectedSong = it; vm.playSong(it) },
                        onFavorite = vm::toggleFavorite
                    )
                    else -> SongLibrary("Все песни", songs, favorites, { selectedSong = it; vm.playSong(it) }, vm::toggleFavorite)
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
                    onFavorite = { vm.toggleFavorite(selectedSong!!) }, onSeek = vm::seekTo
                )
                BottomNavigation(tab) { tab = it }
            }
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
 Canvas(Modifier.fillMaxSize()) { drawRect(Brush.verticalGradient(listOf(Color(0xFF0B0B0D),Color(0xFF151318),Color(0xFF09090B)))); drawCircle(Color(0x12FFCC00),size.width*.72f,androidx.compose.ui.geometry.Offset(size.width*.85f,size.height*.18f)) }
}
@Composable
private fun Header(onSearch:()->Unit,onSettings:()->Unit) {
 Row(Modifier.fillMaxWidth().height(76.dp),verticalAlignment=Alignment.CenterVertically) {
  Canvas(Modifier.size(38.dp)) { listOf(.42f,.72f,1f,.62f,.86f).forEachIndexed { i,h -> drawRoundRect(Color(0xFFFFCC00),androidx.compose.ui.geometry.Offset(size.width*i*.21f,size.height*(1-h)/2),androidx.compose.ui.geometry.Size(size.width*.13f,size.height*h),androidx.compose.ui.geometry.CornerRadius(5f)) } }
  Column(Modifier.weight(1f).padding(start=10.dp)) { Text("ТрекБокс",color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold); Text("Офлайн • Моя музыка",color=Muted,fontSize=11.sp) }
  IconButton(onClick=onSearch) { Icon(Icons.Default.Search,"Поиск",tint=Color.White) }; IconButton(onClick=onSettings) { Icon(Icons.Default.Settings,"Настройки",tint=Color.White) }
 }
}
@Composable
private fun HomeScreen(songs:List<SongEntity>,favorites:List<SongEntity>,onAll:()->Unit,onFavorites:()->Unit,onPlaylist:()->Unit,onWave:()->Unit,onPlay:(SongEntity)->Unit,onFavorite:(SongEntity)->Unit) {
 var page by remember { mutableIntStateOf(0) }
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
  item {
   Column {
    Box(Modifier.fillMaxWidth().height(205.dp).shadow(12.dp,RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1C1F2A),Color(0xFF12141C)))).clickable{onWave()}) {
     Canvas(Modifier.fillMaxSize()) {
      val w=size.width; val h=size.height
      drawCircle(Color(0x18FFE6A0),w*.19f,androidx.compose.ui.geometry.Offset(w*.78f,h*.24f))
      drawCircle(Color(0x22FFE6A0),w*.14f,androidx.compose.ui.geometry.Offset(w*.78f,h*.24f))
      drawCircle(Color(0xFFFFE6B0),w*.085f,androidx.compose.ui.geometry.Offset(w*.78f,h*.24f))
      for(i in 0..14){val x=i*w/14f;val y=h*.68f;val p=androidx.compose.ui.graphics.Path().apply{moveTo(x,y-h*.20f);quadraticTo(x-w*.015f,y-h*.06f,x-w*.055f,y+h*.12f);quadraticTo(x,y+h*.09f,x+w*.055f,y+h*.12f);close()};drawPath(p,Color(0xFF07100D))}
      val house=androidx.compose.ui.graphics.Path().apply{moveTo(w*.70f,h*.78f);lineTo(w*.84f,h*.62f);lineTo(w*.98f,h*.78f);lineTo(w*.98f,h);lineTo(w*.70f,h);close()};drawPath(house,Color(0xFF3B2617))
      drawRect(Color(0xFFFFC45B),androidx.compose.ui.geometry.Offset(w*.75f,h*.83f),androidx.compose.ui.geometry.Size(w*.05f,h*.08f));drawRect(Color(0xFFFFC45B),androidx.compose.ui.geometry.Offset(w*.87f,h*.83f),androidx.compose.ui.geometry.Size(w*.05f,h*.08f))
      val wave=androidx.compose.ui.graphics.Path().apply{moveTo(0f,h*.92f);cubicTo(w*.22f,h*.84f,w*.34f,h*.98f,w*.52f,h*.91f);cubicTo(w*.70f,h*.84f,w*.82f,h*.98f,w,h*.90f)}
      drawPath(wave,Color(0x33FFCC00),style=androidx.compose.ui.graphics.drawscope.Stroke(9.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round))
      drawPath(wave,Brush.horizontalGradient(listOf(Color(0x00FFCC00),Color(0xFFFFD66B),Color(0xFFFFCC00))),style=androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round))
     }
     Column(Modifier.align(Alignment.CenterStart).padding(start=18.dp,end=125.dp)){Text("♡",color=Ice,fontSize=27.sp);Text(if(page==0)"Твоя музыка\nвсегда с тобой" else if(page==1)"Твой ритм.\nТвои моменты" else "Зима звучит\nпо-особенному",color=Color.White,fontSize=23.sp,fontWeight=FontWeight.Bold,lineHeight=27.sp);Text("МОЯ ВОЛНА",color=Ice,fontSize=10.sp,fontWeight=FontWeight.Bold,letterSpacing=1.5.sp)}
    }
    Row(Modifier.fillMaxWidth().padding(top=9.dp),horizontalArrangement=Arrangement.Center){repeat(3){i->Box(Modifier.padding(horizontal=4.dp).size(if(i==page)18.dp else 6.dp,6.dp).clip(CircleShape).background(if(i==page)Ice else Color.DarkGray).clickable{page=i})}}
   }
  }
  item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Моя музыка",color=Color.White,fontSize=19.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text("Все  ›",color=Ice,modifier=Modifier.clickable(onClick=onAll))} }
  item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){MusicTile("♫","Все песни",songs.size.toString()+" треков",onAll,Modifier.weight(1f));MusicTile("♡","Избранное",favorites.size.toString()+" треков",onFavorites,Modifier.weight(1f))} }
  item { Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Недавно добавленные",color=Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold);Spacer(Modifier.weight(1f));Text("Все  ›",color=Ice,modifier=Modifier.clickable(onClick=onAll))} }
  if(songs.isEmpty()) item { EmptyCard("♫","Музыка пока не найдена","Добавь песни через Профиль или выбери аудиофайл.") }
  item { LazyRow(horizontalArrangement=Arrangement.spacedBy(11.dp)){items(songs.take(12),key={it.songId}){song->
   Column(Modifier.width(112.dp)){Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp)).background(Color(0xFF302817))){
    if(song.coverPath!=null)AsyncImage(File(song.coverPath),null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Crop) else Icon(Icons.Default.MusicNote,null,tint=Ice,modifier=Modifier.align(Alignment.Center).size(38.dp))
    FilledIconButton(onClick={onPlay(song)},modifier=Modifier.align(Alignment.BottomEnd).padding(6.dp).size(34.dp),colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color.White,contentColor=Color.Black)){Icon(Icons.Default.PlayArrow,null)}
   };Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f).clickable{onPlay(song)}.padding(top=5.dp)){Text(song.title,color=Color.White,fontSize=12.sp,fontWeight=FontWeight.Bold,maxLines=1);Text(song.artistName,color=Muted,fontSize=10.sp,maxLines=1)};IconButton(onClick={onFavorite(song)},modifier=Modifier.size(27.dp)){Icon(Icons.Default.MoreVert,null,tint=Muted)}}}
  }}}
 }
}
@Composable
private fun MusicTile(icon:String,title:String,subtitle:String,onClick:()->Unit,modifier:Modifier=Modifier) {
 Surface(modifier.height(91.dp).clickable(onClick=onClick),color=Panel,shape=RoundedCornerShape(17.dp),border=androidx.compose.foundation.BorderStroke(0.8.dp,Brush.linearGradient(listOf(Color(0x77FFCC66),Color(0x334A7BA8)))),shadowElevation=8.dp){Row(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1C1F2A),Color(0xFF12141C))),RoundedCornerShape(17.dp)).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){Text(icon,color=Ice,fontSize=27.sp,fontWeight=FontWeight.Bold);Column(Modifier.weight(1f).padding(start=9.dp)){Text(title,color=Color.White,fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(subtitle,color=Muted,fontSize=10.sp)};Text("›",color=Ice,fontSize=23.sp)}}
}

@Composable
private fun SongLibrary(
    title: String,
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    onPlay: (SongEntity) -> Unit,
    onFavorite: (SongEntity) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(songs.size.toString() + " треков", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        if (songs.isEmpty()) EmptyCard("♫", "Здесь пока пусто", "Добавь музыку через Профиль.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(songs, key = { it.songId }) { song ->
                SongRow(song, favorites.any { it.songId == song.songId }, { onPlay(song) }, { onFavorite(song) })
            }
        }
    }
}

@Composable
private fun SearchScreen(
    query: String,
    onQuery: (String) -> Unit,
    songs: List<SongEntity>,
    favorites: List<SongEntity>,
    onPlay: (SongEntity) -> Unit,
    onFavorite: (SongEntity) -> Unit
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
            items(songs, key = { it.songId }) { song ->
                SongRow(song, favorites.any { it.songId == song.songId }, { onPlay(song) }, { onFavorite(song) })
            }
        }
    }
}

@Composable
private fun SongRow(song: SongEntity, favorite: Boolean, onPlay: () -> Unit, onFavorite: () -> Unit) {
    Surface(
        color = Panel,
        shape = RoundedCornerShape(15.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, Brush.linearGradient(listOf(Color(0x66FFCC66), Color(0x334A7BA8)))), shadowElevation = 7.dp
    ) {
        Row(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1C1F2A), Color(0xFF12141C))), RoundedCornerShape(16.dp)).clickable(onClick = onPlay).padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (song.coverPath != null) {
                AsyncImage(model = File(song.coverPath), contentDescription = "Обложка",
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF34445B), Color(0xFF171A22)))), contentAlignment = Alignment.Center) {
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
            Icon(Icons.Default.PlayArrow, null, tint = Ice)
        }
    }
}

@Composable
private fun MiniPlayer(
    song: SongEntity, playing: Boolean, onOpen: () -> Unit, onPlay: () -> Unit,
    onPrevious: () -> Unit, onNext: () -> Unit, progress: Float,
    positionMs: Long, durationMs: Long, shuffled: Boolean, repeating: Boolean,
    favorite: Boolean, onShuffle: () -> Unit, onRepeat: () -> Unit,
    onFavorite: () -> Unit, onSeek: (Long) -> Unit
) {
    Surface(Modifier.fillMaxWidth().padding(bottom = 7.dp).clickable(onClick = onOpen),
        color = Color(0xF8171A22), shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, Brush.linearGradient(listOf(Color(0x88FFCC66), Color(0x334A7BA8)))), shadowElevation = 12.dp) {
        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1C1F2A),Color(0xFF12141C))),RoundedCornerShape(20.dp)).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.coverPath != null) AsyncImage(File(song.coverPath), null, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                else Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF34445B),Color(0xFF171A22)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Ice) }
                Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
                    Text(song.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                    Text(song.artistName, color = Muted, fontSize = 10.sp, maxLines = 1)
                }
                IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null, tint = Ice) }
                IconButton(onClick = onOpen, modifier = Modifier.size(30.dp)) { Icon(Icons.Default.MoreVert, null, tint = Muted) }
            }
            Slider(value = progress.coerceIn(0f, 1f), onValueChange = { if (durationMs > 0L) onSeek((durationMs * it).toLong()) },
                modifier = Modifier.fillMaxWidth().height(25.dp),
                colors = SliderDefaults.colors(thumbColor = Ice, activeTrackColor = Ice, inactiveTrackColor = Color(0xFF49433A)))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(positionMs), color = Muted, fontSize = 9.sp)
                Text(formatDuration(durationMs), color = Muted, fontSize = 9.sp)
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
    durationMs: Long
) {
    var lyricsTab by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF12345A), Night, Color.Black)))) {
        if (song.coverPath != null) {
            AsyncImage(File(song.coverPath), null, Modifier.fillMaxSize().blur(22.dp), alpha = .18f)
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
                    AsyncImage(File(song.coverPath), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(25.dp)))
                } else {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(listOf(Color(0xFF245B8B), Color(0xFF102544)))), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.MusicNote, null, tint = Color(0xFFBDEBFF), modifier = Modifier.size(120.dp))
                    }
                }
                Spacer(Modifier.height(26.dp))
                Text(song.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(song.artistName, color = Muted, fontSize = 15.sp)
                Spacer(Modifier.height(24.dp))
                LinearProgressIndicator(progress = { if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = Ice, trackColor = Color(0x5538BDF8))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDuration(positionMs), color = Muted, fontSize = 10.sp)
                    Text(formatDuration(durationMs), color = Muted, fontSize = 10.sp)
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
private fun BottomNavigation(selected:String,onSelect:(String)->Unit){
 val tabs=listOf(Triple("Главная",Icons.Default.Home,"Главная"),Triple("Общий каталог",Icons.Default.CloudDownload,"Общий каталог"),Triple("Плейлисты",Icons.Default.QueueMusic,"Плейлисты"),Triple("Избранное",Icons.Default.Favorite,"Избранное"),Triple("Профиль",Icons.Default.Person,"Профиль"))
 Surface(Modifier.fillMaxWidth().padding(bottom=5.dp),color=Color(0xF21A1918),shape=RoundedCornerShape(28.dp),border=androidx.compose.foundation.BorderStroke(1.dp,GoldLine),shadowElevation=8.dp){Row(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=5.dp)){tabs.forEach{(label,icon,key)->val active=selected==key;Column(Modifier.weight(1f).clip(RoundedCornerShape(22.dp)).clickable{onSelect(key)}.padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(icon,null,tint=if(active)Ice else Muted,modifier=Modifier.size(21.dp));Text(label,color=if(active)Ice else Muted,fontSize=9.sp,fontWeight=if(active)FontWeight.Bold else FontWeight.Normal)}}}}
}

@Composable
private fun CloudCatalogScreen(
    songs: List<CloudSong>,
    albums: List<CloudAlbum>,
    onRefresh: () -> Unit,
    onDownload: (CloudSong) -> Unit
) {
    val api = remember { TrackBoxCloudApi() }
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
                    Surface(color = Panel, shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine), modifier = Modifier.width(145.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            if (album.coverPath != null) AsyncImage(api.publicUrl("covers", album.coverPath), null, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                            else Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF34445B),Color(0xFF171A22)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.Album, null, tint = Ice, modifier = Modifier.size(34.dp)) }
                            Text(album.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                            Text(album.artistName, color = Muted, fontSize = 10.sp, maxLines = 1)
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
                Surface(color = Panel, shape = RoundedCornerShape(16.dp), border = androidx.compose.foundation.BorderStroke(1.dp, GoldLine), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (song.coverPath != null) AsyncImage(api.publicUrl("covers", song.coverPath), null, Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                        else Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(Brush.verticalGradient(listOf(Color(0xFF34445B),Color(0xFF171A22)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Ice, modifier = Modifier.size(27.dp)) }
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(song.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            Text(song.artistName, color = Muted, fontSize = 11.sp, maxLines = 1)
                            if (song.isReupload && !song.originalAuthor.isNullOrBlank()) Text("Оригинал: ${song.originalAuthor}", color = Ice, fontSize = 9.sp, maxLines = 1)
                        }
                        FilledTonalButton(onClick = { onDownload(song) }, colors = ButtonDefaults.filledTonalButtonColors(containerColor = Color(0xFF332A16), contentColor = Ice), contentPadding = PaddingValues(horizontal = 9.dp, vertical = 7.dp)) {
                            Icon(Icons.Default.Download, null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Скачать в офлайн", fontSize = 9.sp)
                        }
                    }
                }
            }
        }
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
    LaunchedEffect(sessionId) { vm.loadPerformerName(sessionId) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            item { Text("Профиль", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            item {
                Surface(color = Panel, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(68.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Ice, Blue))), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.MusicNote, null, tint = Color.White, modifier = Modifier.size(38.dp))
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
            } else {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { uploadSong = true }, modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Ice, contentColor = Night)) { Text("Выложить песню") }
                        OutlinedButton(onClick = { uploadAlbum = true }, modifier = Modifier.weight(1f)) { Text("Выложить альбом", color = Ice) }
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
private fun SongUploadDialog(artistId: Long, vm: TrackBoxViewModel, onClose: () -> Unit) {
    var audio by remember { mutableStateOf<Uri?>(null) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var lyrics by remember { mutableStateOf("") }
    var original by remember { mutableStateOf("") }
    var reupload by remember { mutableStateOf(false) }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { audio = it }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { cover = it }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Авторская", color = Color.White)
                    Spacer(Modifier.width(5.dp))
                    Switch(checked = reupload, onCheckedChange = { reupload = it })
                    Text("Перезалив", color = Color.White)
                }
                if (reupload) OutlinedTextField(original, { original = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Имя оригинального автора *") })
                OutlinedButton(onClick = { coverPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) { Text(if (cover == null) "Выбрать обложку" else "Обложка выбрана") }
                if (cover != null) AsyncImage(cover, null, Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (audio != null && title.isNotBlank() && (!reupload || original.isNotBlank())) {
                    vm.addSong(artistId, SongDraft(title, audio!!, lyrics, reupload, original.takeIf { reupload }, cover))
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

private data class AlbumTrackForm(val audio: Uri? = null, val title: String = "", val lyrics: String = "")

@Composable
private fun AlbumUploadDialog(artistId: Long, nickname: String, vm: TrackBoxViewModel, onClose: () -> Unit) {
    var albumTitle by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf(nickname) }
    var cover by remember { mutableStateOf<Uri?>(null) }
    val tracks = remember { mutableStateListOf<AlbumTrackForm>() }
    var pickIndex by remember { mutableIntStateOf(-1) }
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { cover = it }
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
                OutlinedButton(onClick = { coverPicker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) { Text(if (cover == null) "Обложка альбома" else "Обложка выбрана") }
                tracks.forEachIndexed { index, track ->
                    Surface(color = Panel, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Column(Modifier.padding(9.dp)) {
                            Text("Трек " + (index + 1), color = Ice, fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = { pickIndex = index; audioPicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                                Text(if (track.audio == null) "Выбрать аудио" else "Аудио выбрано")
                            }
                            OutlinedTextField(track.title, { tracks[index] = track.copy(title = it) }, modifier = Modifier.fillMaxWidth(), label = { Text("Название песни") })
                            OutlinedTextField(track.lyrics, { tracks[index] = track.copy(lyrics = it) }, modifier = Modifier.fillMaxWidth(), label = { Text("Текст песни") }, minLines = 2)
                        }
                    }
                }
                TextButton(onClick = { tracks.add(AlbumTrackForm()) }) { Icon(Icons.Default.Add, null); Text("Добавить трек в альбом") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (albumTitle.isNotBlank() && tracks.isNotEmpty() && tracks.all { it.audio != null && it.title.isNotBlank() }) {
                    vm.addAlbum(artistId, AlbumDraft(albumTitle, artist, cover, tracks.map { AlbumTrackDraft(it.title, it.audio!!, it.lyrics) }))
                    onClose()
                }
            }) { Text("Опубликовать альбом", color = Ice) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Отмена") } }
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
