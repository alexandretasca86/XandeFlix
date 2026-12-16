# XandeFlix

XandeFlix is an Android app for watching movies and TV shows from your own [Jellyfin](https://jellyfin.org/) server. Start an episode on your phone, cast it to your TV and pick up where you left off when you switch back.

The interface is in Brazilian Portuguese. You’ll need a Jellyfin account on a server you can reach from your device. The app doesn’t include a media catalogue.

## Watching on your phone or TV

- Browse your libraries, resume a title from **Continuar assistindo** or open **Próximos episódios** to see what’s next.
- Switch between profiles. Each profile remembers audio language, subtitle language and autoplay preferences on the device.
- Adjust subtitle timing when watching on your phone.
- Cast to a compatible TV or Chromecast. You can browse the library while the TV keeps playing, then tap the casting banner to return to the controls.
- Choose audio, subtitles and streaming quality while casting.

When Jellyfin supplies intro and credits markers, the player can show **Pular abertura** during the intro. If another episode is available and autoplay is on, a ten-second countdown appears during the credits. Choose **Cancelar** to keep watching the credits, or **Assistir agora** to skip the wait.

## Getting started

1. Use Android 7.0 or later. For casting, the receiver must also be able to reach your Jellyfin server.
2. Open the app and enter your Jellyfin server address under **Endereço do servidor**. Use HTTPS when connecting over the internet.
3. Tap **Testar servidor** to check the connection, then enter your Jellyfin username and password and tap **Entrar**.
4. Pick a title to play. If your TV uses a different route to your server, you can set a separate local address for Cast in **Configurações**.

## Building from source

Use Android Studio with JDK 17 or later and Android SDK Platform 36. The Gradle wrapper is included.

```sh
git clone https://github.com/alexandretasca86/XandeFlix.git
cd XandeFlix
```

Open the project in Android Studio, sync Gradle and run the **app** configuration on a device. To build a debug APK from the project root, use `sh gradlew :app:assembleDebug` on Linux or macOS, or `.\gradlew.bat :app:assembleDebug` on Windows. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

You can enter the server address at sign-in. For an optional default address during development, set `xandeflix.defaultServer` in your local `local.properties`. The address is compiled into the app, so leave it unset for builds you share.

Release builds are signed with your own keystore when a `keystore.properties` file exists in the project root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without it, the release build falls back to the debug key. Both files are ignored by Git.

The [deployment guide](deploy/README.md) describes an optional remote access setup in Portuguese, based on the template in [`deploy/Caddyfile.example`](deploy/Caddyfile.example). It also covers the companion music app, [XandeSound](https://github.com/alexandretasca86/XandeSound).

## How playback works

The app uses Kotlin, Jetpack Compose, AndroidX Media3, Google Cast, Hilt and Retrofit. Three parts of the code explain how a viewing session moves between screens.

- [CastPlayerHolder](app/src/main/java/com/xandeflix/app/ui/player/CastPlayerHolder.kt) keeps the Cast session alive when you leave the player screen.
- [PlayerViewModel](app/src/main/java/com/xandeflix/app/ui/player/PlayerViewModel.kt) tracks playback position when switching devices and handles subtitle timing and episode transitions.
- [PlaybackRepository](app/src/main/java/com/xandeflix/app/data/repository/PlaybackRepository.kt) gets playback options and episode markers from Jellyfin.

## About this project

This is an independent personal project. I chose the features and guided the work. AI generated most of the implementation.
