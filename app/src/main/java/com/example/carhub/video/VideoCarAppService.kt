package com.example.carhub.video

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.car.app.AppManager
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * "Car Hub Video" on the car screen: YouTube (same sign-in as the phone tab),
 * usable ONLY while parked (see ParkedGuard).
 */
class VideoCarAppService : CarAppService() {
    override fun createHostValidator(): HostValidator = HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    override fun onCreateSession(): Session = object : Session() {
        override fun onCreateScreen(intent: Intent): Screen = VideoScreen(carContext)
    }
}

private class VideoScreen(carContext: CarContext) : Screen(carContext), SurfaceCallback {

    private var virtualDisplay: VirtualDisplay? = null
    private var presentation: VideoPresentation? = null
    private var status = "Checking you're parked…"
    private var isPlaying = false

    private val guard = ParkedGuard(carContext) { parked, reason ->
        status = reason
        presentation?.setLocked(!parked, reason)
        invalidate()
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                carContext.getCarService(AppManager::class.java).setSurfaceCallback(this@VideoScreen)
                guard.start()
                VideoRequests.listen { url -> open(url) }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                VideoRequests.listen(null)
                guard.stop()
                release()
            }
        })
    }

    private fun open(url: String) {
        VideoRequests.lastCarUrl = url
        presentation?.load(url)
    }

    override fun onGetTemplate(): Template {
        val strip = ActionStrip.Builder()
            .addAction(
                Action.Builder().setTitle("Search").setOnClickListener {
                    if (guard.parked) screenManager.push(SearchScreen(carContext) { q -> open(VideoRequests.searchUrl(q)) })
                }.build()
            )
            .addAction(Action.Builder().setTitle("Home").setOnClickListener { open(VideoRequests.HOME) }.build())
            .addAction(Action.Builder().setTitle("Back").setOnClickListener { presentation?.goBack() }.build())
            .addAction(
                Action.Builder().setTitle(if (isPlaying) "Pause" else "Play").setOnClickListener {
                    if (guard.parked) presentation?.togglePlay()
                }.build()
            )
            .build()
        return NavigationTemplate.Builder().setActionStrip(strip).build()
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        release()
        val surface = container.surface ?: return
        val dm = carContext.getSystemService(DisplayManager::class.java)
        val vd = dm.createVirtualDisplay(
            "CarHubVideo", container.width, container.height, container.dpi,
            surface, DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        )
        virtualDisplay = vd
        presentation = VideoPresentation(
            carContext, vd,
            onUrl = { VideoRequests.lastCarUrl = it },
            onPlayingChanged = { playing ->
                if (playing != isPlaying) { isPlaying = playing; invalidate() }
            }
        ).also {
            it.show()
            it.setLocked(!guard.parked, status)
            it.load(VideoRequests.takePending() ?: VideoRequests.lastCarUrl ?: VideoRequests.HOME)
        }
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) = release()

    override fun onClick(x: Float, y: Float) {
        presentation?.tap(x, y)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        presentation?.scroll(distanceX, distanceY)
    }

    override fun onFling(velocityX: Float, velocityY: Float) {
        presentation?.scroll(-velocityX / 8f, -velocityY / 8f)
    }

    private fun release() {
        presentation?.destroy()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }
}

/** The car's on-screen keyboard (Android Auto only shows it while parked). */
private class SearchScreen(carContext: CarContext, private val onSearch: (String) -> Unit) : Screen(carContext) {
    override fun onGetTemplate(): Template =
        SearchTemplate.Builder(object : SearchTemplate.SearchCallback {
            override fun onSearchSubmitted(searchText: String) {
                if (searchText.isNotBlank()) onSearch(searchText)
                screenManager.pop()
            }
        })
            .setHeaderAction(Action.BACK)
            .setSearchHint("Search YouTube")
            .setShowKeyboardByDefault(true)
            .setItemList(ItemList.Builder().setNoItemsMessage("Type, then press search").build())
            .build()
}

private class VideoPresentation(
    context: Context,
    vd: VirtualDisplay,
    private val onUrl: (String) -> Unit,
    private val onPlayingChanged: (Boolean) -> Unit,
) : Presentation(context, vd.display) {

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var lockView: TextView
    private var fullscreenView: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var locked = true
    private var pendingUrl: String? = null

    private val pollPlaying = object : Runnable {
        override fun run() {
            if (::web.isInitialized) {
                web.evaluateJavascript(
                    "(function(){var v=document.querySelector('video');return !!(v&&!v.paused);})()"
                ) { onPlayingChanged(it == "true") }
                web.postDelayed(this, 1500)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(context)
        web = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            setBackgroundColor(Color.BLACK)
            webViewClient = object : WebViewClient() {
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    onUrl(url)
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    exitFullscreen()
                    fullscreenView = view
                    fullscreenCallback = callback
                    root.addView(view, 1, ViewGroup.LayoutParams(-1, -1))
                }

                override fun onHideCustomView() {
                    fullscreenView?.let { root.removeView(it) }
                    fullscreenView = null
                    fullscreenCallback = null
                }
            }
        }
        lockView = TextView(context).apply {
            setBackgroundColor(Color.BLACK)
            setTextColor(Color.WHITE)
            textSize = 26f
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }
        root.addView(web, ViewGroup.LayoutParams(-1, -1))
        root.addView(lockView, ViewGroup.LayoutParams(-1, -1))
        setContentView(root)
        applyLock()
        pendingUrl?.let { web.loadUrl(it); pendingUrl = null }
        web.post(pollPlaying)
    }

    fun setLocked(lock: Boolean, reason: String) {
        locked = lock
        if (::lockView.isInitialized) {
            lockView.text = "Video works only when parked\n\n$reason"
            applyLock()
        }
    }

    private fun applyLock() {
        if (!::web.isInitialized) return
        if (locked) {
            exitFullscreen()
            web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null)
            web.onPause()
            lockView.visibility = View.VISIBLE
            lockView.bringToFront()
        } else {
            web.onResume()
            lockView.visibility = View.GONE
        }
    }

    private fun exitFullscreen() {
        fullscreenCallback?.onCustomViewHidden()
        fullscreenView?.let { root.removeView(it) }
        fullscreenView = null
        fullscreenCallback = null
    }

    fun load(url: String) {
        if (::web.isInitialized) web.loadUrl(url) else pendingUrl = url
    }

    fun goBack() {
        if (fullscreenView != null) { exitFullscreen(); return }
        if (::web.isInitialized && web.canGoBack()) web.goBack()
    }

    fun togglePlay() {
        if (locked || !::web.isInitialized) return
        web.evaluateJavascript(
            "(function(){var v=document.querySelector('video');if(v){if(v.paused)v.play();else v.pause();}})()",
            null
        )
    }

    fun tap(x: Float, y: Float) {
        if (locked || !::root.isInitialized) return
        val target: View = fullscreenView ?: web
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0)
        target.dispatchTouchEvent(down)
        target.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    fun scroll(dx: Float, dy: Float) {
        if (locked || !::web.isInitialized || fullscreenView != null) return
        web.evaluateJavascript("window.scrollBy(${dx.toInt()}, ${dy.toInt()})", null)
    }

    fun destroy() {
        if (::web.isInitialized) {
            web.removeCallbacks(pollPlaying)
            exitFullscreen()
            web.stopLoading()
            web.destroy()
        }
        CookieManager.getInstance().flush()
        dismiss()
    }
}
