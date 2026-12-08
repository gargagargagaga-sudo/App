package com.example.musicplayer

import android.Manifest
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var future: ListenableFuture<MediaController>? = null
    private val controller = mutableStateOf<MediaController?>(null)

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    PlayerScreen(controller.value)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, PlaybackService::class.java))
        val f = MediaController.Builder(this, token).buildAsync()
        future = f
        f.addListener({
            val c = f.get()
            if (c.mediaItemCount == 0) {
                c.setMediaItems(testPlaylist())
                c.prepare()
            }
            controller.value = c
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStop() {
        controller.value = null
        future?.let { MediaController.releaseFuture(it) }
        future = null
        super.onStop()
    }

    private fun testPlaylist(): List<MediaItem> = (1..3).map { i ->
        MediaItem.Builder()
            .setUri("https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$i.mp3")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Тестов трак $i").build())
            .build()
    }
}

private fun fmt(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
fun PlayerScreen(c: MediaController?) {
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var title by remember { mutableStateOf("") }
    var seeking by remember { mutableStateOf(false) }
    var seekPos by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(c) {
        while (c != null) {
            playing = c.isPlaying
            if (!seeking) pos = c.currentPosition
            dur = c.duration.coerceAtLeast(0L)
            speed = c.playbackParameters.speed
            title = c.mediaMetadata.title?.toString() ?: ""
            delay(500)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(if (title.isEmpty()) "Зареждане..." else title, fontSize = 22.sp)
        Spacer(Modifier.height(24.dp))

        Slider(
            value = (if (seeking) seekPos else pos.toFloat()).coerceIn(0f, maxOf(dur, 1L).toFloat()),
            onValueChange = { seeking = true; seekPos = it },
            onValueChangeFinished = {
                c?.seekTo(seekPos.toLong())
                pos = seekPos.toLong()
                seeking = false
            },
            valueRange = 0f..maxOf(dur, 1L).toFloat()
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(fmt(if (seeking) seekPos.toLong() else pos))
            Text(fmt(dur))
        }
        Spacer(Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { c?.seekToPreviousMediaItem() }) { Text("⏮") }
            Button(onClick = { c?.seekTo((c.currentPosition - 10_000).coerceAtLeast(0)) }) { Text("-10") }
            Button(onClick = { if (playing) c?.pause() else c?.play() }) { Text(if (playing) "⏸" else "▶") }
            Button(onClick = { c?.seekTo(c.currentPosition + 10_000) }) { Text("+10") }
            Button(onClick = { c?.seekToNextMediaItem() }) { Text("⏭") }
        }
        Spacer(Modifier.height(24.dp))

        Text("Скорост: ${speed}x")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.5f, 1f, 1.5f, 2f).forEach { s ->
                OutlinedButton(onClick = { c?.setPlaybackSpeed(s) }) { Text("${s}x") }
            }
        }
    }
}
