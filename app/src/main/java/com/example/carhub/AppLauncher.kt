package com.example.carhub

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Entertainment apps the hub can open on the phone. */
data class EntertainmentApp(
    val name: String,
    val packageName: String,
    val note: String,
)

object AppLauncher {

    val apps = listOf(
        EntertainmentApp("YouTube", "com.google.android.youtube", "Own Android Auto app – video while parked"),
        EntertainmentApp("YouTube Music", "com.google.android.apps.youtube.music", "Works in Android Auto"),
        EntertainmentApp("Amazon Music", "com.amazon.mp3", "Works in Android Auto"),
        EntertainmentApp("Prime Video", "com.amazon.avod.thirdpartyclient", "Phone only"),
        EntertainmentApp("Audible", "com.audible.application", "Works in Android Auto"),
        EntertainmentApp("Spotify", "com.spotify.music", "Works in Android Auto"),
        EntertainmentApp("JioSaavn", "com.jio.media.jiobeats", "Works in Android Auto"),
        EntertainmentApp("Netflix", "com.netflix.mediaclient", "Phone only"),
    )

    fun isInstalled(context: Context, pkg: String): Boolean =
        context.packageManager.getLaunchIntentForPackage(pkg) != null

    /** Opens the app, or its Play Store page if it isn't installed. */
    fun open(context: Context, app: EntertainmentApp) {
        val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
        if (launch != null) {
            context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: ActivityNotFoundException) {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=${app.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
