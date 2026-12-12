package com.example.carhub

import android.Manifest
import android.annotation.SuppressLint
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.carhub.video.VideoRequests

class MainActivity : ComponentActivity() {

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
                            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.Apps, null) }, label = { Text("Apps") })
                        }
                    }
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize()) {
                        when (tab) {
                            0 -> YouTubeTab()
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

    override fun onStop() {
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
