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

Use **Shorts** to swipe through portrait videos and **Wide** to watch landscape clips with a queue from your own folders. The app works offline. Version 8.0 has no ads, trackers, account requirement or internet permission.

## Screenshots

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="23%" alt="Island Surf in the Library">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="23%" alt="Widescreen playback with recommendations">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="23%" alt="Searchable grid of clips">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="23%" alt="Portrait video controls">
</p>

[All eight Android screenshots](fastlane/metadata/android/en-US/images/phoneScreenshots) · [Sample media credits](MEDIA.md)

## Getting started

1. Install **Aspect 8.0** on Android 8.0 or later with OpenGL ES 2.0. The package is `app.aspect.local`.
2. Tap the playing test clip to reveal the dock. Open Settings and scroll to **Video sources**.
3. Choose a folder or select videos. Then disable **Built-in test clips** for a library containing only your videos. In 8.0 the samples stay visible when no folder or individual file is selected, even with the device scan turned on.
4. In **Library**, swipe up to search all clips. Swipe between panes or use the dock. The **Wide** view supports background audio and picture-in-picture.

For F-Droid, add the [independent project repository](https://mohit-0011.github.io/Aspect/fdroid/repo/) in the client's repository settings and refresh. This feed distributes the developer-signed APK separately from F-Droid's main catalog. Its repository certificate SHA-256 is `7323FC5F40FEA1885D849A921D42F5FE4A594B2D9E1C8A2AA2B816B33A6E2B7E`.

## Playback and privacy

- Make playlists, browse folders and resume a video. The resume history keeps up to 100 entries locally.
- Pick 0.5×, 0.75×, 1×, 1.25×, 1.5× or 2× speed. Use Fit or Cover, load SRT or WebVTT subtitles, or switch available audio tracks.
- Choose from seven themes including Editorial Light and Cinema Vault. Adjust the dock, animation, display size, video filters and optional frame blending.
- The Java player uses Android MediaCodec and OpenGL ES. 4K and 60 fps depend on codec and device capabilities. Frame blending is optional.
- Android's file picker grants selected access. The optional device scan uses video access on Android 13+ or storage access on older devices and reads up to 200 videos. Foreground media and notification permissions support background playback and controls.
- The application contains seven silent playback tests. Some frames still show earlier project names. The travel videos in the screenshots were imported into a test emulator.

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

The signing script runs the core tests, compiles, packages, aligns and verifies **out/Aspect.apk**. See [the release notes](https://github.com/Mohit-0011/Aspect/releases/tag/v8.0) for the published APK checksum.

## License

Aspect's code and original assets are licensed under the [Apache License 2.0](LICENSE). Third-party footage visible in screenshots is covered by its [own terms](MEDIA.md).
