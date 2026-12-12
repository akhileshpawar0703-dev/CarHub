package com.example.carhub.video

/** Passes a YouTube link shared on the phone to the car screen. */
object VideoRequests {
    const val HOME = "https://m.youtube.com"

    var pending: String? = null
        private set
    private var listener: ((String) -> Unit)? = null

    fun send(url: String) {
        val l = listener
        if (l != null) l(url) else pending = url
    }

    fun listen(l: ((String) -> Unit)?) {
        listener = l
        if (l != null) pending?.let { pending = null; l(it) }
    }

    /** Pulls the first YouTube link out of shared text. */
    fun extractYouTubeUrl(text: String?): String? {
        if (text == null) return null
        return Regex("""https?://\S*(youtube\.com|youtu\.be)\S*""").find(text)?.value
    }
}
