# Aspect

Local Android vertical and horizontal video player (`app.aspect.local`), built directly with the Android SDK (no Gradle, no third-party dependencies).

## Features
- 4-pane spring pager: **Library** (Hero poster deck → collage, folders, playlists, continue watching), **Shorts** (vertical feed), **Wide** (16:9 YouTube-style player + gestures), **Settings**.
- 7 selectable themes in Settings, with a quick Light/Dark toggle between Editorial Light (default) and Cinema Vault (dark).
- `MediaCodec` + OpenGL ES 2.0 playback up to 4K60, optional 60fps frame blending, HD/saturation filter, persistent speed picker (`0.5×`–`2.0×`), pinch zoom + Fit/Cover.
- Foreground background audio (`MediaPlaybackService` + `MediaSession` notification), Picture-in-Picture, `ACTION_VIEW` video intents, `.srt`/`.vtt` subtitles, audio track switcher, optional `MediaStore` scan.

## Build & Test
Requires JDK 11+ (tested on JDK 20) and Android SDK at `C:\Android\Sdk` (API 34, build-tools `34.0.0`).

1. Generate a local signing keystore once (never commit `*.jks`):
   ```powershell
   keytool -genkeypair -v -keystore aspect.jks -alias aspect -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Set the keystore password in your shell and build:
   ```powershell
   $env:ASPECT_KS_PASS = '<your-keystore-password>'
   powershell -ExecutionPolicy Bypass -File .\build.ps1
   ```

`build.ps1` runs `CoreUnitTests`, compiles resources/Java (`--release 11 -Xlint:deprecation`), dexes (`d8 --min-api 26`), zipaligns, signs `out\Aspect.apk`, and verifies the signature.
