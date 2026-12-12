package com.example.carhub

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.OndemandVideo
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.carhub.video.VideoRequests
import com.google.common.util.concurrent.MoreExecutors

class MainActivity : ComponentActivity() {

    private var controller by mutableStateOf<MediaController?>(null)
    private var tab by mutableIntStateOf(0)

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
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.OndemandVideo, null) }, label = { Text("YouTube") })
                            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.Radio, null) }, label = { Text("Radio") })
                            NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Default.Apps, null) }, label = { Text("Apps") })
                        }
                    }
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) {
                        when (tab) {
                            0 -> YouTubeTab()
                            1 -> RadioTab(controller)
                            else -> AppsTab()
                        }
                    }
                }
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
        sendToCar(url)
    }

    fun sendToCar(url: String) {
        VideoRequests.send(url)
        val msg = if (VideoRequests.carScreenOpen) "Playing on the car screen"
        else "Saved. Open Car Hub Video on the car screen to watch"
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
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
        CookieManager.getInstance().flush()
        super.onStop()
    }
}

/** YouTube on the phone. Same sign-in is used on the car screen. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun YouTubeTab() {
    val activity = LocalContext.current as MainActivity
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }

    BackHandler(enabled = canGoBack) { webView?.goBack() }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                    webChromeClient = WebChromeClient()
                    webViewClient = object : WebViewClient() {
                        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                            canGoBack = view.canGoBack()
                        }
                    }
                    loadUrl(VideoRequests.HOME)
                    webView = this
                }
            },
            onRelease = { it.destroy() }
        )
        ExtendedFloatingActionButton(
            onClick = {
                val url = webView?.url ?: VideoRequests.HOME
                webView?.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null)
                activity.sendToCar(url)
            },
            icon = { Icon(Icons.Default.DirectionsCar, null) },
            text = { Text("Play on car") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        )
    }
}

@Composable
private fun RadioTab(controller: MediaController?) {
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

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Car Hub radio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("Also plays in Android Auto (as Car Hub) while driving.", style = MaterialTheme.typography.bodySmall)
        }
        if (nowPlaying != null) item {
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Now playing: $nowPlaying", Modifier.weight(1f))
                    IconButton(onClick = { controller?.let { if (it.isPlaying) it.pause() else it.play() } }) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                    }
                }
            }
        }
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
    }
}

@Composable
private fun AppsTab() {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp)) {
        item {
            Text("Entertainment apps", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
        }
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
