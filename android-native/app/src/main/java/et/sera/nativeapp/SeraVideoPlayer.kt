package et.sera.nativeapp

import android.net.Uri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/**
 * A lifecycle-scoped, user-initiated Media3 player.
 * Never autoplay videos in a scrolling feed.
 * Only pass server-authorized HTTPS media URLs.
 */
@Composable
fun SeraVideoPlayer(url: String, modifier: Modifier = Modifier, localPreview: Boolean = false, initialPosition:Long=0L, onPosition:(Long,Long)->Unit={_,_->}, dataSaver:Boolean=false, chapters:List<SeraVideoChapter> = emptyList(), compactPreview:Boolean=false) {
    val context = LocalContext.current
    val allowed = remember(url, localPreview) {
        runCatching { val uri = Uri.parse(url); (uri.scheme == "https" && !uri.host.isNullOrBlank()) || (localPreview && uri.scheme == "content") }.getOrDefault(false)
    }
    if (!allowed) {
        Text("Video unavailable", color = MaterialTheme.colorScheme.error)
        return
    }
    var fullscreen by remember(url) { mutableStateOf(false) }
    var buffering by remember(url) { mutableStateOf(false) }
    var playbackError by remember(url) { mutableStateOf(false) }
    var captionsEnabled by remember(url) { mutableStateOf(true) }
    var muted by remember(url) { mutableStateOf(false) }
    var speed by remember(url) { mutableFloatStateOf(1f) }
    var playing by remember(url) { mutableStateOf(false) }
    val latestPosition by rememberUpdatedState(onPosition)
    val player = remember(context, url, dataSaver) {
        ExoPlayer.Builder(context).setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(if(dataSaver)3000 else 8000,if(dataSaver)12000 else 25000,1500,2500).build()).build().apply {
            if (dataSaver) {
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setMaxVideoSize(640, 360)
                    .setMaxVideoBitrate(500_000)
                    .build()
            }
            setMediaItem(MediaItem.fromUri(url))
            if(initialPosition>0)seekTo(initialPosition)
            volume = if (muted) 0f else 1f
            setPlaybackSpeed(speed)
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled).build()
            playWhenReady = false
            repeatMode = Player.REPEAT_MODE_OFF
            // Defer network and local decoding until the user presses Play.
        }
    }
    LaunchedEffect(player,compactPreview,localPreview){if(compactPreview&&localPreview)player.prepare()}
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) playbackError = false
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
                buffering = false
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(player){while(true){kotlinx.coroutines.delay(2000);if(player.isPlaying)latestPosition(player.currentPosition,player.duration.coerceAtLeast(0))}}
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            latestPosition(player.currentPosition,player.duration.coerceAtLeast(0))
            player.release()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if(!compactPreview){
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { player.prepare(); player.play() }) { Text(if (playbackError) "Retry video" else "Play video") }
            OutlinedButton(onClick = { player.pause() }, enabled = playing) { Text("Pause") }
            OutlinedButton(onClick = { muted = !muted; player.volume = if (muted) 0f else 1f }) {
                Text(if (muted) "Unmute" else "Mute")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Speed", style = MaterialTheme.typography.labelMedium)
            listOf(0.75f, 1f, 1.5f, 2f).forEach { value ->
                FilterChip(selected = speed == value, onClick = {
                    speed = value; player.setPlaybackSpeed(value)
                }, label = { Text("${value}×") })
            }
        }
        TextButton(onClick = {
            captionsEnabled = !captionsEnabled
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !captionsEnabled).build()
        }) { Text(if (captionsEnabled) "Disable captions" else "Enable captions") }
        }
        if (buffering) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (playbackError) Text("Video could not be played. Check your connection or try again.", color = MaterialTheme.colorScheme.error)
        if (!fullscreen) AndroidView(
            factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
            update = { it.player = player },onReset=null,onRelease={it.player=null},
            modifier = Modifier.fillMaxWidth().height(260.dp)
        )
        if(chapters.isNotEmpty()){
            Text(androidx.compose.ui.res.stringResource(R.string.sera_vh_chapters),style=MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                var chapterMenu by remember(url){mutableStateOf(false)}
                Box{
                    OutlinedButton(onClick={chapterMenu=true}){Text(androidx.compose.ui.res.stringResource(R.string.sera_vh_choose_chapter))}
                    DropdownMenu(expanded=chapterMenu,onDismissRequest={chapterMenu=false}){
                        chapters.forEach{chapter->
                            DropdownMenuItem(text={Text(formatSeraChapterTime(chapter.start)+" · "+chapter.title)},onClick={
                                chapterMenu=false;player.seekTo(chapter.start*1000L)
                            })
                        }
                    }
                }
            }
        }
        if(!compactPreview){
            TextButton(onClick = { fullscreen = true }) { Text("Fullscreen video") }
            Text("Playback starts when you press Play.", style = MaterialTheme.typography.bodySmall)
        }
    }
    if (fullscreen) {
        Dialog(onDismissRequest = { fullscreen = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxWidth().heightIn(max=800.dp)) {
                TextButton(onClick = { fullscreen = false }) { Text("Close fullscreen") }
                AndroidView(factory = { ctx -> PlayerView(ctx).apply { useController = true } },
                    update = { it.player = player },onReset=null,onRelease={it.player=null},
                    modifier = Modifier.fillMaxWidth().height(400.dp))
            }
        }
    }
}
