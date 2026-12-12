package com.example.carhub.video

import android.net.Uri

/** Passes links between the phone screen and the car screen. */
object VideoRequests {
    const val HOME = "https://m.youtube.com"

    /** Last page shown on the car, so it comes back after search or reconnect. */
    var lastCarUrl: String? = null

    var pending: String? = null
        private set
    private var listener: ((String) -> Unit)? = null

    /** True while the car screen is open. */
    val carScreenOpen: Boolean get() = listener != null

    fun send(url: String) {
        val l = listener
        if (l != null) l(url) else pending = url
    }

    fun takePending(): String? = pending.also { pending = null }

    fun listen(l: ((String) -> Unit)?) {
        listener = l
        if (l != null) pending?.let { pending = null; l(it) }
    }

    fun searchUrl(query: String): String =
        "https://m.youtube.com/results?search_query=" + Uri.encode(query.trim())

    /** Pulls the first YouTube link out of shared text. */
    fun extractYouTubeUrl(text: String?): String? {
        if (text == null) return null
        return Regex("""https?://\S*(youtube\.com|youtu\.be)\S*""").find(text)?.value
    }
}
