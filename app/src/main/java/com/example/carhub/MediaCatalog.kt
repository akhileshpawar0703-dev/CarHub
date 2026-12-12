package com.example.carhub

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

/**
 * What the car screen can browse. Add your own audio streams, podcast
 * episodes or music files here (any HTTP(S) audio URL ExoPlayer supports).
 */
object MediaCatalog {

    const val ROOT_ID = "root"
    private const val RADIO_ID = "radio"
    private const val PODCAST_ID = "podcasts"

    data class Track(val id: String, val title: String, val artist: String, val url: String)

    private val radio = listOf(
        Track("groovesalad", "Groove Salad", "SomaFM · Ambient", "https://ice1.somafm.com/groovesalad-128-mp3"),
        Track("dronezone", "Drone Zone", "SomaFM · Chill", "https://ice1.somafm.com/dronezone-128-mp3"),
        Track("indiepop", "Indie Pop Rocks", "SomaFM · Indie", "https://ice1.somafm.com/indiepop-128-mp3"),
        Track("radioparadise", "Radio Paradise", "Eclectic mix", "https://stream.radioparadise.com/mp3-128"),
    )

    // Put direct .mp3 links to podcast episodes here.
    private val podcasts = listOf<Track>()

    val allTracks: List<Track> get() = radio + podcasts

    val root: MediaItem = folder(ROOT_ID, "Car Hub")

    fun children(parentId: String): List<MediaItem> = when (parentId) {
        ROOT_ID -> buildList {
            add(folder(RADIO_ID, "Radio"))
            if (podcasts.isNotEmpty()) add(folder(PODCAST_ID, "Podcasts"))
        }
        RADIO_ID -> radio.map(::playable)
        PODCAST_ID -> podcasts.map(::playable)
        else -> emptyList()
    }

    fun item(id: String): MediaItem? = when (id) {
        ROOT_ID -> root
        RADIO_ID -> folder(RADIO_ID, "Radio")
        PODCAST_ID -> folder(PODCAST_ID, "Podcasts")
        else -> allTracks.firstOrNull { it.id == id }?.let(::playable)
    }

    fun search(query: String): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return radio.map(::playable)
        return allTracks
            .filter { q in it.title.lowercase() || q in it.artist.lowercase() }
            .map(::playable)
    }

    fun playable(t: Track): MediaItem = MediaItem.Builder()
        .setMediaId(t.id)
        .setUri(Uri.parse(t.url))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.artist)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                .build()
        )
        .build()

    private fun folder(id: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build()
        )
        .build()
}
