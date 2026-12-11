#SONORA

<img width="144" height="144" alt="ic_launcher" src="https://github.com/user-attachments/assets/7e65b55d-f417-4dd1-970a-e2e6e6d0acfd" />

*sonora 1.0** is an open-source Android music player built with Kotlin, Jetpack Compose, and Media3—featuring direct YouTube Music streaming, local device library playback, synchronized lyrics, official music video support, a studio equalizer, and a custom optical **Liquid Glass** Material 3 interface.

---

## Features

- **Direct YouTube Music Streaming**
  - Search songs, albums, artists, moods, charts, and community playlists directly from the YouTube Music server.
  - Sync your YouTube Music profile, full **Liked Music** library, and playlists as browsable folders.
  - Play official music videos directly inside the Now Playing cover frame when available.

- **Local Audio & `.lrc` Lyrics**
  - Scan music folders on your device and play local files alongside cloud tracks.
  - Read local `.lrc` timed lyric files or fetch synced & plain lyrics automatically, with optional on-device Latin script transliteration.

- **Studio Sound Engine**
  - Multi-band Studio Equalizer with curated sound presets and custom band tuning.
  - Configurable **Crossfade**, **Automix** transitions, **Data Saver**, playback speed, and sleep timer.
  - Full background playback with lock-screen and notification media controls (`Media3`).

- **Optical Liquid Glass UI**
  - Custom AGSL shaders (Android 13+) for live backdrop refraction, chromatic RGB rim dispersion, Fresnel highlights, and flowing caustic silk waves, with clean fallbacks on older Android versions.
  - Dark, Light, and System themes, plus toggleable **Liquid** / **Simple** glass styles, reduced motion, full-screen mode, and haptics.

- **Cloud Sync & Backup**
  - Google Sign-In (`Credential Manager`) and Firebase Firestore sync for playlists, liked tracks, and listening analytics.
  - Export playlists to portable JSON backups anytime.

---

## Tech Stack

- **Language & UI:** Kotlin, Jetpack Compose, Material 3, Navigation Compose
- **Media & Playback:** AndroidX Media3 (`ExoPlayer`, `MediaSession`, HLS, OkHttp DataSource)
- **Graphics & Shaders:** Android AGSL (`RuntimeShader` & `RenderEffect`), Compose `GraphicsLayer`
- **Networking & Images:** OkHttp, Kotlinx Serialization, Coil
- **Auth & Persistence:** Firebase Auth, Cloud Firestore, AndroidX Credentials, DataStore Preferences

---

## Requirements & Setup

- **Android Studio:** Ladybug or newer
- **Min SDK:** Android 7.0 (API 24) — optical AGSL glass refraction shaders activate on Android 13+ (API 33+)
- **Target SDK:** 36
- **JDK:** 11+

### Building from Source

1. Clone the repository:
   ```bash
   git clone https://github.com/vikasthakur78/Sonora.git
   cd Sonora
   ```
2. Configure environment & Firebase:
   - Copy `.env.example` to `.env` and fill in any required keys/tokens.
   - Add your Firebase `app/google-services.json` if building with your own Firebase project.
3. Build the debug APK:
   ```bash
   ./gradlew assembleDebug
   ```

---

## Download

Pre-built APK releases are published in the [Releases](https://github.com/vikasthakur78/Sonora/releases) section.

---

## License & Acknowledgments

**Sonora 1.0** is free software licensed under the **GNU General Public License v3.0 (GPL-3.0)**.

Built on PODIUM's, Last\Wave's, BitChord's and NewPipe's work, Media3, Coil and Kyant's Backdrop; set in Pinyon Script, EB Garamond, Montserrat and JetBrains Mono.

---

## Connect
## screenshots
<img width="1080" height="2400" alt="screenshot_2" src="https://github.com/user-attachments/assets/1525ef20-95a8-41fb-bbda-bc81f6b4f5cf" />

<img width="1080" height="2400" alt="screenshot_3" src="https://github.com/user-attachments/assets/ffe4e2eb-fea1-4e9e-b4c2-a69a3975cd18" />

<img width="1080" height="2400" alt="screenshot_4" src="https://github.com/user-attachments/assets/1417666a-bf31-4596-a919-38876c9025ef" />

<img width="1080" height="2400" alt="screenshot_5" src="https://github.com/user-attachments/assets/4fd3680b-e795-410d-ade2-a6a98df2eebb" />

<img width="1080" height="2400" alt="screenshot_6" src="https://github.com/user-attachments/assets/47c1fb99-5add-4ddd-a7cb-af77cd9f3d35" />

<img width="1080" height="2400" alt="screenshot_1" src="https://github.com/user-attachments/assets/bf30f2b8-2771-455f-93be-260c8bfce189" />

- **Instagram:** [@sacredglowai](https://www.instagram.com/sacredglowai)

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/5d4396dc-4a6d-454c-b787-58b0a13117ec

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.
