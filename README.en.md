<div align="center">
  <img src="docs/assets/logo.png" alt="TingStory Logo" width="128" />
  <h1>TingStory · 听听故事</h1>
  <p><strong>Turn a spare Android phone into an ad-free, paper-warm dedicated kids' story player with local storage and cloud drive mounting.</strong></p>

  <p>
    <a href="README.md">简体中文</a> · <strong>English</strong>
  </p>

  <p>
    <a href="https://github.com/hujunalex1/ting-story/releases/latest"><img src="https://img.shields.io/badge/Download-APK%20Release-E6AD42?logo=android&logoColor=white&labelColor=233656" alt="Download APK" /></a>
    <a href="https://developer.android.com"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-233656?logo=android&logoColor=white" alt="Android 8.0+" /></a>
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-1.9-4A73A8?logo=kotlin&logoColor=white" alt="Kotlin 1.9" /></a>
    <a href="https://developer.android.com/media/media3"><img src="https://img.shields.io/badge/Media3-ExoPlayer%201.2-E6AD42?labelColor=233656" alt="Media3 ExoPlayer" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-7A6A53.svg" alt="MIT License" /></a>
  </p>
</div>

---

## 📖 Overview

Many households have an old Android phone sitting idle in a drawer—screen intact, speaker clear, battery still good for a full day, just too slow for bloated everyday apps.

**TingStory** combines a dedicated **kids' Home Launcher** and an **audiobook player** into one calm device. Boot the phone and it opens directly to a warm archival-paper story shelf—zero ads, zero distracting apps, while keeping normal power-button screen-off and lock-screen playback intact. Children can pick local or family cloud stories effortlessly, while parents stay in control of daily time limits, bedtime curfews, and safe hearing volume.

> TingStory evolved from the open-source [CloudEar](https://github.com/tab16360/CloudEar) project (MIT), featuring a ground-up visual redesign with deterministic clothbound hardcover book covers, physics-driven spring motion, a pinned Favorites shelf, 2-level collections, dark mode, landscape player support, and one-tap audio cache management.

---

## 📱 Screenshots

### Core Listening Flow (Real Xiaomi Device)

| Watercolor Bookshelf | Favorites Bottom Tab | Album & Mini Player | Fullscreen Player |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_home.png" width="210" alt="Watercolor Bookshelf" /> | <img src="docs/screenshots/08_favorites.png" width="210" alt="Favorites Bottom Tab" /> | <img src="docs/screenshots/03_album.png" width="210" alt="Album Track List" /> | <img src="docs/screenshots/04_player.png" width="210" alt="Fullscreen Player" /> |

### Collections, Parental Guardrails & Cloud Management

| 2-Level Collection | Parental Control | Cloud Sources | Bedtime Rest Mode |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/02_collection.png" width="210" alt="2-Level Collection" /> | <img src="docs/screenshots/05_parent_control.png" width="210" alt="Parental Control" /> | <img src="docs/screenshots/06_cloud_sources.png" width="210" alt="Cloud Sources" /> | <img src="docs/screenshots/07_rest_mode.png" width="210" alt="Bedtime Rest Screen" /> |

---

## 🌟 Key Features

### 1. Archival-Paper Aesthetic & Watercolor Picture-Book Covers
- **Calm, Low-Stimulation Palette**: 85% warm archival cotton paper (`#F6F3EC`), 10% twilight indigo (`#233656`), and 5% moonlit amber gold (`#E6AD42`), paired with full Dark Mode (`values-night`) and a landscape player layout.
- **8 Bespoke Watercolor Picture-Book Covers**: Cloud and local story folders rarely ship with matching artwork. TingStory includes 8 text-free hand-painted gouache & watercolor nature/woodland/animal illustrations (Starry Bears, Ocean Boat Fox, Misty Fawn, Forest Cottage, Moonlit Owl, Cloud Whale, Autumn Squirrel, and Lantern Bunny) presented in borderless picture-book gallery cards with harmonized pastel pills, deterministically mapped via FNV-1a hash across the entire app. Any local `cover.jpg` / `cover.png` / `cover.webp` / `folder.jpg` automatically takes priority.

### 2. Physics-Based Spring Motion (`MotionKit`)
- **Analytical Damped Springs**: Four tuned presets (`snap`, `glide`, `flow`, `pop`) animating only GPU-composited properties (`translation`, `scale`, `alpha`, `elevation`) and respecting the Android system "Remove animations" preference.
- **Tactile Feedback**: The player cover gently lifts while playing and settles on pause; track switches slide directionally; bottom tab pills pop softly; favoriting pops with haptic confirmation; the 12-segment parental daily gauge fills with staggered spring motion.

### 3. Kid-Friendly Bottom Tabs & 2-Level Collections
- **Full-Width Bottom Navigation (`Bookshelf` | `Favorites`)**: Oversized 50/50 tap targets tailored for young children, pairing twilight indigo for the bookshelf with soft coral-rose for Favorites. The dedicated Favorites tab features a Lantern Bunny hero card, one-tap Play All, Undo on removal, and a friendly empty state—keeping the main bookshelf purely for real albums and collections.
- **2-Level Collections**: Organize series as `Collection → Sub-Album → Episodes`, with stacked-pages cover cues and automatic last-listened sub-album resume.
- **Safe Launcher Without Breaking Lock Screen**: Runs as the default Home screen and blocks accidental back-key exits while preserving normal power-button screen-off and lock-screen controls.

### 4. Media3 (ExoPlayer) Continuous Playback & Offline Cache
- **Screen-Off Continuity**: Foreground playback service with `MediaSession` and `WakeLock` keeps chapters advancing reliably with the screen off.
- **Listening Controls**: Auto-saves playback position every 3 seconds; supports `0.8x–1.5x` speed, sequential/single-loop toggle, sleep timer (end of track or 15–60 min), and an episode drawer sheet.
- **512MB Stream-and-Cache (`SimpleCache`)**: Cloud audio caches locally as it plays for offline replays, with live cache-size readout and one-tap clearing in Parental Control.

### 5. Parental Control Center
- **Child-Proof Entry**: Tapping the top-right lock displays an anchored gentle hint; only a **long-press** plus parent PIN (default `1234`, changeable in settings) opens the dashboard.
- **Daily Time Limit**: 12-segment amber progress meter, 30 / 60 / 90 / 120 min presets, quick bonus time (+15 / +30 min with Undo), and daily reset—automatically transitioning to a gentle bedtime Rest screen when time runs out.
- **Bedtime Curfew & Hearing Volume Cap**: Customizable quiet hours and real-time max media volume ceiling (30%–100%).
- **Reversible Anytime**: Includes direct shortcuts to Android System Settings and exiting the kids' launcher back to the stock Home app.

### 6. Local Storage & Cloud Drive Mounting
- **Local Auto-Scan**: Reads `/sdcard/Music/Stories/` (1-level albums and 2-level collections; MP3 / M4A / FLAC / WAV) with natural numeric sorting and redundant prefix cleanup.
- **Quark Drive**: Built-in desktop WebView login with automatic Cookie capture (plus manual Cookie paste).
- **Baidu Netdisk**: Dual-mode login via WebView Cookie or official Open Platform `AccessToken`.
- **WebDAV**: Works with Synology / fnOS / ZSpace NAS, Jianguoyun, and 30+ cloud providers via **AList / OpenList**.
- **Aliyun Drive (API)**: Pre-wired Open Platform credentials configuration.

---

## 🚀 Quick Start

### 1. Requirements
- **Device**: Any spare Android 8.0+ (API 26+) phone or tablet
- **Build**: JDK 17, Android SDK (Compile SDK 34)

### 2. Build Debug APK
```bash
git clone https://github.com/hujunalex1/ting-story.git
cd ting-story

# Point to your local Android SDK (or set ANDROID_HOME)
echo "sdk.dir=/path/to/your/android-sdk" > local.properties

# Assemble Debug APK
./gradlew assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

### 3. Turn a Spare Phone Into a Story Player
Connect via USB with Developer Options & USB Debugging enabled:
```bash
# 1. Install and grant storage permissions automatically
adb install -r -g app/build/outputs/apk/debug/app-debug.apk

# 2. Set as default Home Launcher
adb shell cmd package set-home-activity com.storybox.launcher/.MainActivity

# 3. (Recommended) Exempt from battery optimization for reliable screen-off playback
adb shell dumpsys deviceidle whitelist +com.storybox.launcher
```

### 4. Add Local Stories
Place audio folders under `/sdcard/Music/Stories/` (supports both 1-level albums, 2-level collections, and optional custom cover images):
```text
/sdcard/Music/Stories/
├── Journey_to_the_West/             # 1-level album
│   ├── cover.jpg                    # Optional custom cover (jpg/png/webp)
│   ├── 001 Chapter 1.mp3
│   └── 002 Chapter 2.mp3
└── Classic_Fairy_Tales/             # 2-level collection (stacked-pages cover)
    ├── Andersen/
    │   ├── 01 The Ugly Duckling.mp3
    │   └── 02 Thumbelina.mp3
    └── Grimm/
        └── 01 Little Red Riding Hood.mp3
```

### 5. Mount Cloud Stories
1. **Long-press the top-right lock icon** on the Home screen and enter the default PIN **`1234`** (change it after first setup).
2. Open **Cloud Sources** and add a Quark Drive, Baidu Netdisk, or WebDAV account.
3. Navigate to any audio folder and tap **Mount Current Folder** to pin it to the kids' shelf.

### 6. Restore Stock Launcher
- **On Device**: Long-press lock icon → enter PIN → tap **Exit Kids Launcher** and pick your stock Home app.
- **Via ADB** (example for MIUI; substitute your OEM launcher component):
  ```bash
  adb shell cmd package set-home-activity com.miui.home/.launcher.Launcher
  ```

---

## 🗂️ Project Structure

```text
app/src/main/java/com/storybox/launcher/
├── MainActivity.kt              # Kids bookshelf Home, bedtime Rest overlay & lock entry
├── CollectionActivity.kt        # 2-level collection shelf & sub-album resume
├── AlbumActivity.kt             # Track list & floating mini-player
├── PlayerActivity.kt            # Fullscreen player (portrait/landscape, drawer, favorites, timer)
├── ParentControlActivity.kt     # Daily limit, curfew, volume cap & cache management
├── StoryBoxApp.kt               # Application setup & Media3 SimpleCache lifecycle
├── cloud/                       # Quark / Baidu / WebDAV / Aliyun Drive adapters & browser
├── data/                        # Local scanner, cloud merge, favorites & playback progress store
├── model/                       # Album, track & mounted cloud source models
├── service/                     # Foreground playback service (ExoPlayer + MediaSession + WakeLock)
└── ui/                          # ClothBookStyle / ClothBookBinder & MotionKit spring engine
```

---

## 🛠️ Tech Stack

- **Language & UI**: Kotlin 1.9, AndroidX ViewBinding, Material Components 3, ConstraintLayout, RecyclerView
- **Audio & Caching**: AndroidX Media3 (`media3-exoplayer`, `media3-datasource-okhttp` 1.2.1), `SimpleCache` (512MB)
- **Networking & Async**: OkHttp 4.12, Gson, Kotlin Coroutines

---

## 🗺️ Roadmap

- [ ] Aliyun Drive official Open Platform OAuth2 QR login
- [ ] One-tap full-album cloud pre-caching with progress tracking
- [ ] Embedded ID3 album art extraction & multi-child profiles
- [x] GitHub Actions workflow for signed release APKs

---

## ⚖️ Disclaimer

**TingStory** is strictly a local and personal cloud audio player. It does **not** bundle, host, or distribute any audio or copyrighted third-party content. All audio files come from the user's own local storage or personal cloud drives.

---

## 🙏 Acknowledgements & License

- Built upon the open-source foundation of [CloudEar](https://github.com/tab16360/CloudEar).
- Licensed under the [MIT License](LICENSE). Contributions, issues, and PRs are welcome.
