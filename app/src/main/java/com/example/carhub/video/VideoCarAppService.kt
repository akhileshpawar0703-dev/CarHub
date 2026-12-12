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
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner

/**
 * "Car Hub Video" on the car screen: YouTube's mobile site drawn onto the
 * car display, usable ONLY while parked (see ParkedGuard).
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
                VideoRequests.listen { url -> presentation?.load(url) }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                VideoRequests.listen(null)
                guard.stop()
                release()
            }
        })
    }

    override fun onGetTemplate(): Template {
        val strip = ActionStrip.Builder()
            .addAction(
                Action.Builder().setTitle("Home")
                    .setOnClickListener { presentation?.load(VideoRequests.HOME) }.build()
            )
            .addAction(
                Action.Builder().setTitle("Back")
                    .setOnClickListener { presentation?.goBack() }.build()
            )
            .addAction(
                Action.Builder().setTitle(if (guard.parked) "Parked ✓" else "Locked")
                    .setOnClickListener { }.build()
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
        presentation = VideoPresentation(carContext, vd).also {
            it.show()
            it.setLocked(!guard.parked, status)
            it.load(VideoRequests.pending ?: VideoRequests.HOME)
        }
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) = release()

    override fun onClick(x: Float, y: Float) {
        presentation?.tap(x, y)
    }

    override fun onScroll(distanceX: Float, distanceY: Float) {
        presentation?.scroll(distanceX, distanceY)
    }

    private fun release() {
        presentation?.destroy()
        presentation = null
        virtualDisplay?.release()
        virtualDisplay = null
    }
}

private class VideoPresentation(context: Context, vd: VirtualDisplay) :
    Presentation(context, vd.display) {

    private lateinit var web: WebView
    private lateinit var lockView: TextView
    private var locked = true

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(context)
        web = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            setBackgroundColor(Color.BLACK)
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
            web.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null)
            web.onPause()
            lockView.visibility = View.VISIBLE
        } else {
            web.onResume()
            lockView.visibility = View.GONE
        }
    }

    fun load(url: String) {
        if (::web.isInitialized) web.loadUrl(url)
    }

    fun goBack() {
        if (::web.isInitialized && web.canGoBack()) web.goBack()
    }

    fun tap(x: Float, y: Float) {
        if (locked || !::web.isInitialized) return
        val t = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(t, t + 50, MotionEvent.ACTION_UP, x, y, 0)
        web.dispatchTouchEvent(down)
        web.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
    }

    fun scroll(dx: Float, dy: Float) {
        if (locked || !::web.isInitialized) return
        web.evaluateJavascript("window.scrollBy(${dx.toInt()}, ${dy.toInt()})", null)
    }

    fun destroy() {
        if (::web.isInitialized) {
            web.stopLoading()
            web.destroy()
        }
        dismiss()
    }
}
