# Sonora
<img width="1024" height="1024" alt="sonora_app_icon_1794976450919" src="https://github.com/user-attachments/assets/93616f72-82e1-4749-b7ba-291b148e1a15" />
**Sonora 1.0** is an open-source Android music player built with Kotlin, Jetpack Compose, and Media3—featuring direct YouTube Music streaming, local device library playback, synchronized lyrics, official music video support, a studio equalizer, and a custom optical **Liquid Glass** Material 3 interface.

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

- **Instagram:** [@sacredglowai](https://www.instagram.com/sacredglowai)
<img width="1080" height="2222" alt="Screenshot_20261209_213211_Sonora" src="https://github.com/user-attachments/assets/79c4d881-d2a7-40cf-8295-8c1ee194d475" />
<img width="1080" height="2222" alt="Screenshot_20261209_213200_Sonora" src="https://github.com/user-attachments/assets/3004d482-cb8d-4c77-a246-1cc12e4d6a26" />
<img width="1080" height="2222" alt="Screenshot_20261209_213041_Sonora" src="https://github.com/user-attachments/assets/bdf9001d-7aa0-44ae-b293-de3afbd892e7" />
