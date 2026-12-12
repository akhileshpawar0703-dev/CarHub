package com.example.carhub

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.widget.Toast
import com.example.carhub.video.VideoRequests
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors

class MainActivity : ComponentActivity() {

    private var controller by mutableStateOf<MediaController?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val perms = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
            .launch(perms.toTypedArray())
        handleShare(intent)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { HubScreen(controller) }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** YouTube app → Share → Car Hub sends the video to the car screen. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        val url = VideoRequests.extractYouTubeUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
        if (url == null) {
            Toast.makeText(this, "That isn't a YouTube link", Toast.LENGTH_SHORT).show()
            return
        }
        VideoRequests.send(url)
        Toast.makeText(this, "Sent to Car Hub Video on the car screen", Toast.LENGTH_LONG).show()
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, CarMediaService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({ controller = future.get() }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        controller?.release()
        controller = null
        super.onStop()
    }
}

@Composable
private fun HubScreen(controller: MediaController?) {
    val context = LocalContext.current
    var nowPlaying by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }

    DisposableEffect(controller) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                isPlaying = player.isPlaying
                nowPlaying = player.mediaMetadata.title?.toString()
            }
        }
        controller?.addListener(listener)
        onDispose { controller?.removeListener(listener) }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Text("Car Hub", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "Radio appears in Android Auto as Car Hub. YouTube appears as Car Hub Video and plays only while parked. Tip: in YouTube, tap Share → Car Hub to send a video to the car.",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(12.dp))
        }

        if (nowPlaying != null) item {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Now playing: $nowPlaying", Modifier.weight(1f))
                    IconButton(onClick = {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                    }
                }
            }
        }

        item { SectionTitle("Car Hub radio") }
        items(MediaCatalog.allTracks) { track ->
            ListItem(
                headlineContent = { Text(track.title) },
                supportingContent = { Text(track.artist) },
                leadingContent = { Icon(Icons.Default.Radio, null) },
                modifier = Modifier.clickable {
                    controller?.run {
                        setMediaItem(MediaCatalog.playable(track))
                        prepare()
                        play()
                    }
                }
            )
        }

        item { SectionTitle("Entertainment apps") }
        items(AppLauncher.apps) { app ->
            val installed = remember(app) { AppLauncher.isInstalled(context, app.packageName) }
            ListItem(
                headlineContent = { Text(app.name) },
                supportingContent = { Text(if (installed) app.note else "Not installed – tap to get it") },
                trailingContent = { Icon(Icons.Default.OpenInNew, null) },
                modifier = Modifier.clickable { AppLauncher.open(context, app) }
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
    )
}
