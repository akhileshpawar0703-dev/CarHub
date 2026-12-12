# Car Hub – Android Auto entertainment app

## What it does

**In the car (Android Auto):** "Car Hub" shows up in the Android Auto launcher as a media app.
You can browse it, play, pause and skip from the car screen and steering-wheel buttons, and use voice:
"Hey Google, play Groove Salad on Car Hub".

**On the phone:** one screen with:
- Car Hub radio (same streams as in the car) and a now-playing bar
- shortcuts to YouTube, YouTube Music, Amazon Music, Prime Video, Audible, Spotify, JioSaavn, Netflix (opens the app, or its Play Store page if it isn't installed)

## Why it doesn't play YouTube / Prime Video inside itself
- Android Auto only allows approved app types in the car (media audio, messaging, navigation, etc.).
  Video is allowed only while parked, and only for apps Google approves. The official YouTube app now does this itself.
- One Android Auto app can't open or show another app inside it.
- YouTube and Amazon don't allow their video or music to be played inside someone else's app.
  YouTube Music, Amazon Music, Audible, Spotify and JioSaavn already have their own Android Auto apps, so they appear next to Car Hub in the car.

## Build & install
1. Install Android Studio (latest). Choose **File > Open** and pick this `CarHub` folder.
   Android Studio downloads Gradle and the SDK on first sync.
2. Plug in your phone (USB debugging on) and press **Run**.

## See it in the car
Android Auto hides apps not installed from the Play Store until you allow them:
1. Open Android Auto settings on the phone (Settings > Connected devices > Android Auto).
2. Tap **Version** about 10 times to turn on developer mode.
3. Menu (⋮) > **Developer settings** > tick **Unknown sources**.
4. Connect to the car. Car Hub appears in the app launcher.

No car? Use the Desktop Head Unit (DHU) from Android Studio's SDK Manager
(SDK Tools > Android Auto Desktop Head Unit Emulator).

## Add your own content
Edit `app/src/main/java/com/example/carhub/MediaCatalog.kt`:
- Add radio streams to `radio`.
- Add direct .mp3 podcast episode links to `podcasts` (a "Podcasts" folder appears automatically).

## Files
| File | Purpose |
|---|---|
| `CarMediaService.kt` | Media3 MediaLibraryService that Android Auto connects to: browse, search, voice, playback |
| `MediaCatalog.kt` | The content tree shown in the car |
| `MainActivity.kt` | Phone UI (Jetpack Compose) |
| `AppLauncher.kt` | Opens YouTube, Amazon etc. on the phone |
| `res/xml/automotive_app_desc.xml` | Declares the app as an Android Auto media app |

## Publishing to Google Play
Google reviews Android Auto apps against its driver-distraction rules. Media apps with
audio-only playback like this one are allowed. Video-in-car would need Google's approval.
