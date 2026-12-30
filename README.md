<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="84" alt="Aspect app icon">
</p>
<h1 align="center">Aspect</h1>
<p align="center">A local Android player for portrait clips and widescreen videos.</p>
<p align="center">
  <a href="https://mohit-0011.github.io/Aspect/">Try the browser demo</a> ·
  <a href="https://github.com/Mohit-0011/Aspect/releases/latest">Get the signed APK</a> ·
  <a href="https://mohit-0011.github.io/Aspect/fdroid/repo/">Add the Aspect F-Droid repository</a>
</p>

Aspect organizes the videos on your phone into two players. Swipe through portrait clips in **Shorts**, then open **Wide** to watch a landscape video, float it over another app or keep the audio playing. Everything works offline. Version 8.1 has no ads, trackers, account requirement or internet permission.

[Explore Android features](https://mohit-0011.github.io/Aspect/#features) · [See the gesture guide](https://mohit-0011.github.io/Aspect/#gestures) · [Get started](#getting-started)

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="23%" alt="Island Surf in the Library">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="23%" alt="Widescreen playback with recommendations">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="23%" alt="Searchable grid of clips">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="23%" alt="Portrait video controls">
</p>

[All eight Android screenshots](fastlane/metadata/android/en-US/images/phoneScreenshots) · [Sample media credits](MEDIA.md)

## Feature highlights

### Your own Shorts and Wide queues

- **Automatic sorting.** Aspect checks video rotation before routing portrait and square clips to Shorts and landscape clips to Wide. Each player remembers its own Fit or Cover setting.
- **A searchable library.** Swipe up from the poster deck to see all clips. Search by video title or folder, browse thumbnails, create playlists and add a clip with **+ List**. Play a folder or playlist in order, shuffle the queue, loop one video or turn on auto-advance.
- **Offline recommendations.** Wide shows videos from the same playlist first, then the same folder, then other folders. It skips duplicates and the current video.
- **Continue watching.** Return to six recent unfinished videos from the Library. Aspect saves up to 100 playback positions on your device.

### Playback beyond the player

- **Picture-in-picture and background audio.** Leave Wide while a video plays to float it above other apps on supported devices. To listen with the video hidden, enable background playback and turn off PiP. Use the media notification to play, pause or switch videos.
- **Subtitles and alternate audio.** Load an external SRT or WebVTT file. Tap **CC** in Wide or pause and hold **+ List** in Shorts. In Wide, use **Audio** to switch between available tracks.
- **Six speeds.** Choose 0.5×, 0.75×, 1×, 1.25×, 1.5× or 2×. In Wide, hold a video for a quick burst of 2× playback.
- **Open and share.** Open a video in Aspect from an Android file manager. Use **Share** in Wide or **Share video** in Settings to send the current file through Android’s share menu.

### Picture quality and performance

- **4K at 60 fps on supported devices.** The player ranks Android MediaCodec decoders for each file, favors hardware acceleration and can fall back to MediaPlayer.
- **Real-time video filters.** HD sharpens edges and adjusts contrast. High Saturation boosts color. Combine them, or choose Off to see the original. Filters leave the source file untouched.
- **Smooth 60fps.** This optional setting blends adjacent frames on the GPU for sources below 50 fps. Output depends on your phone and the clip. Blending can leave ghosting in fast motion.
- **Playback diagnostics.** Open **Settings → Current video** to check the resolution, codec, file size, decoder and output frame rate. The output line shows dropped frames or a comparison of decoded and displayed frame rates when blending is active.

### Appearance and navigation

- **Seven themes.** Switch between Editorial Light and Cinema Vault, or try Crimson, iOS Blue, Emerald, Mono or visionOS Glass.
- **Four panes.** Swipe between Library, Shorts, Wide and Settings, or use the dock. Reverse the pane order, start in Shorts or Wide, or return to the last player.
- **Glass and motion.** Adjust the glass opacity from translucent to solid, make the dock automatic, always visible or hidden, and turn haptics on or off. Choose Bouncy, Fluid, Snappy or Reduced motion and scale the interface from 75% to 120%.

## Wide gestures and keyboard shortcuts

These controls apply to the Android app. The [browser demo](https://mohit-0011.github.io/Aspect/#demo) lets you try switching queues, swiping between clips, seeking, speed, Fit and Cover, full screen and opening a local file.

| Action in Wide | Touch | Keyboard |
| --- | --- | --- |
| Play or pause | Double-tap the center | `Space` or `K` |
| Skip back or forward 10 seconds | Double-tap the left or right side | `J` or `L`, or the left or right arrow key |
| Play at 2× | Hold the video, then release for 1× | — |
| Zoom up to 3× | Spread two fingers to zoom in, pinch to zoom out | — |
| Enter or leave full screen | Swipe up to enter, down to exit | `F` |
| Change brightness or volume | In full screen, slide vertically on the left for brightness or right for volume | — |
| Previous or next video | Tap once to show the transport controls | `P` or `N` |
| Mute or unmute | Tap Sound or Muted | `M` |

## Getting started

1. Install **Aspect 8.1** on Android 8.0 or later with OpenGL ES 2.0. Its package is `io.github.mohit0011.aspect`.
2. Tap **Select videos** for individual files or **Choose a folder** for a collection. The library starts empty. If your first selection is entirely landscape, Aspect opens Wide automatically.
3. Open **Settings → Video sources** to add more files or enable the optional device scan.
4. In **Library**, swipe up to search all clips. Swipe between panes or use the dock. The **Wide** view supports background audio and picture-in-picture.

**Coming from [8.0](https://github.com/Mohit-0011/Aspect/releases/tag/v8.0)?** Version 8.1 uses a new package and signing key. Both versions can stay installed. Select your folders again in 8.1. Playlists, preferences and watch history stay in the earlier installation.

For F-Droid, add the [independent project repository](https://mohit-0011.github.io/Aspect/fdroid/repo/) in the client's repository settings and refresh. This feed distributes the developer-signed APK separately from F-Droid's main catalog. Its repository certificate SHA-256 is `7323FC5F40FEA1885D849A921D42F5FE4A594B2D9E1C8A2AA2B816B33A6E2B7E`.

## Privacy and video sources

- Android's file picker grants selected access. The optional device scan uses video access on Android 13+ or storage access on older devices and reads up to 200 videos. Foreground media and notification permissions support background playback and controls.
- The APK contains no video files. The travel footage in the demo and screenshots comes from an example library. See the [privacy policy](PRIVACY.md).

## Build and test

The Android application uses the Android SDK directly. It has no Gradle or third-party runtime dependencies. Install a JDK (17 or 20), Android SDK platform 34, Build Tools 34.0.0 and Python 3.9 or newer. Set `ANDROID_HOME` to the SDK directory and put `java` and `javac` on your PATH.

Run the tests and produce **out/Aspect-unsigned.apk** for local verification or distributor signing.

```sh
python3 build.py
```

On Windows, PowerShell can also build without Python. The SDK path defaults to `C:\Android\Sdk` if neither Android SDK environment variable is set.

```powershell
.\build.ps1 -Unsigned
```

To make your own signed build, generate a **new** key only for a new signing identity. An update needs the original signing key. Keep keystores and passwords out of source control.

```powershell
keytool -genkeypair -keystore aspect.jks -alias aspect -keyalg RSA -keysize 3072 -validity 10000
$secret = Read-Host 'Keystore password' -AsSecureString
$env:ASPECT_KS_PASS = [PSCredential]::new('aspect', $secret).GetNetworkCredential().Password
try { .\build.ps1 } finally { Remove-Item Env:ASPECT_KS_PASS }
```

The signing script runs the core tests, compiles, packages, aligns and verifies **out/Aspect.apk**. See [the release notes](https://github.com/Mohit-0011/Aspect/releases/tag/v8.1) for the published APK checksum.

## License

Aspect's code and original assets are licensed under the [Apache License 2.0](LICENSE). Third-party footage visible in screenshots is covered by its [own terms](MEDIA.md).
