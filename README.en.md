<div align="center">
  <img src="docs/assets/logo.png" alt="TingStory Logo" width="116" />
  <h1>TingStory · 听听故事</h1>
  <p><strong>Turn a spare Android phone into an ad-free dedicated kids' story player with local storage and cloud drive mounting.</strong></p>

  <p>
    <a href="README.md">简体中文</a> · <strong>English</strong> · <a href="CHANGELOG.md">Changelog</a>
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

Many households have a retired Android phone sitting in a drawer—screen intact, speaker clear, battery still good, just too slow for today's bloated apps.

**TingStory** combines a dedicated **kids' Home Launcher** and an **audiobook player** into one calm device—zero ads, zero distracting apps, while keeping normal power-button screen-off and lock-screen playback intact. Kids can listen to local or family cloud stories effortlessly, while parents manage daily limits, bedtime hours, and safe hearing volume.

> Evolved from the open-source [CloudEar](https://github.com/tab16360/CloudEar) project (MIT), supporting Light/Dark modes and portrait/landscape playback.

---

## 📱 Screenshots

| Bookshelf Home | Favorites | Album Episodes | Fullscreen Player |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01_home.png" width="200" alt="Bookshelf Home" /> | <img src="docs/screenshots/08_favorites.png" width="200" alt="Favorites" /> | <img src="docs/screenshots/03_album.png" width="200" alt="Album Episodes" /> | <img src="docs/screenshots/04_player.png" width="200" alt="Fullscreen Player" /> |

| 2-Level Collection | Custom Cover Picker | Parental Control | Cloud Sources |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/02_collection.png" width="200" alt="2-Level Collection" /> | <img src="docs/screenshots/09_cover_picker.png" width="200" alt="Custom Cover Picker" /> | <img src="docs/screenshots/05_parent_control.png" width="200" alt="Parental Control" /> | <img src="docs/screenshots/06_cloud_sources.png" width="200" alt="Cloud Sources" /> |

<details>
<summary>More Screenshots (Splash Screen / Bedtime Rest Mode)</summary>
<br />

| Splash Screen | Bedtime Rest Screen |
| :---: | :---: |
| <img src="docs/screenshots/10_splash.png" width="200" alt="Splash Screen" /> | <img src="docs/screenshots/07_rest_mode.png" width="200" alt="Bedtime Rest Screen" /> |

</details>

---

## ✨ Key Features

### 🎧 Reliable Screen-Off Playback & Large-Album Navigation
- **Lock-Screen Artwork & Continuity**: Powered by Media3 ExoPlayer, foreground service, and `MediaSession`; displays album cover art on lock-screen media cards and the notification shade with seamless screen-off chapter advancement.
- **Complete Audiobook Controls**: Auto-saves playback position, supports `0.8x–1.5x` speed, sequential / repeat-one modes, sleep timer (end of track or 15–60 min), and an episode drawer.
- **Fast Large-Album Navigation**: One-tap jump to the current/last episode, instant episode-number or keyword search, and ascending/descending sort toggle.
- **2GB Offline Cache & One-Tap Batch Download**: 2GB `SimpleCache` caches cloud tracks as they play and lets you batch-cache the next 20 episodes or an entire album in the background (with live progress, per-album cleanup, and instant 0ms airplane-mode playback), plus silent next-track preloading.

### 🛡️ Parental Controls & 7-Day Listening Report
- **Child-Proof PIN Entry**: Long-press the top-right lock icon and enter the parent PIN (default `1234`, changeable in settings).
- **7-Day Listening Report**: On-device weekly summary showing total listening time, daily average, completed episodes, peak listening period, Top 3 favorite albums, and a native 7-day bar chart with daily limit reference line.
- **Time Limits, Curfew & Volume Cap**: Set 30 / 60 / 90 / 120 min daily limits with quick +15/+30 min bonus or reset; customizable quiet hours; max media volume ceiling (30%–100%).
- **Reversible Anytime**: Direct shortcuts to Android System Settings and exiting back to your stock Home launcher.

### ☁️ Local Storage & Cloud Drive Mounting

| Source | Integration | Highlights |
| :--- | :--- | :--- |
| **Local Storage** | Auto-scans `/sdcard/Music/Stories/` | 1-level albums, 2-level collections, custom `cover.jpg/png/webp`, MP3 / M4A / FLAC / WAV |
| **Quark Drive** | Built-in WebView / Manual Cookie | In-place lossless re-login, automatic `__puus` Cookie refresh & one-tap folder mounting |
| **Baidu Netdisk** | Built-in WebView / `AccessToken` | Dual Cookie & Open Platform modes with in-place lossless re-login |
| **WebDAV** | Server URL + Credentials | Works with Synology / fnOS / ZSpace NAS, Jianguoyun, and **AList / OpenList** |
| **Aliyun Drive** | Open Platform Credentials (Reserved) | Pre-wired config entry; currently recommended via WebDAV / OpenList |

---

## 🚀 Quick Start

### 1. Install
- **Direct Download (Recommended)**: Download the latest signed APK from [GitHub Releases](https://github.com/hujunalex1/ting-story/releases/latest) and install on any Android 8.0+ phone or tablet.
- **Dedicated Kids' Story Player Setup (Optional)**: Connect via USB with USB Debugging enabled:
  ```bash
  # Install and grant storage permissions
  adb install -r -g TingStory-v*.apk

  # Set as default Home Launcher
  adb shell cmd package set-home-activity com.storybox.launcher/.HomeLauncherActivity

  # (Recommended) Exempt from battery optimization for reliable screen-off playback
  adb shell dumpsys deviceidle whitelist +com.storybox.launcher
  ```

### 2. Add Stories
- **Option A · Local Files**: Place audio folders under `/sdcard/Music/Stories/`:
  ```text
  /sdcard/Music/Stories/
  ├── Journey_to_the_West/         # 1-level album
  │   ├── cover.jpg                # Optional custom cover
  │   ├── 001 Chapter 1.mp3
  │   └── 002 Chapter 2.mp3
  └── Classic_Fairy_Tales/         # 2-level collection
      ├── Andersen/
      │   └── 01 The Ugly Duckling.mp3
      └── Grimm/
          └── 01 Little Red Riding Hood.mp3
  ```
- **Option B · Cloud Drives**: Long-press the top-right lock icon → enter default PIN `1234` → open **Cloud Sources** to sign in and mount folders.

### 3. Restore Stock Launcher
Long-press the lock icon → enter PIN → tap **Exit Kids Launcher** to switch back to your stock Home app, or via ADB (MIUI example):
```bash
adb shell cmd package set-home-activity com.miui.home/.launcher.Launcher
```

---

## 🛠️ Development & Build

- **Requirements**: JDK 17, Android SDK (Compile SDK 34, Min SDK 26)
- **Tech Stack**: Kotlin 1.9, AndroidX ViewBinding, Material 3, Media3 ExoPlayer 1.2.1 (`SimpleCache`), OkHttp 4.12, Gson, Kotlin Coroutines

```bash
git clone https://github.com/hujunalex1/ting-story.git
cd ting-story
echo "sdk.dir=/path/to/your/android-sdk" > local.properties
./gradlew assembleDebug
```

<details>
<summary>Project Structure</summary>

```text
app/src/main/java/com/storybox/launcher/
├── MainActivity.kt              # Bookshelf Home, Rest overlay & parent lock entry
├── StoriesActivity.kt           # Standard app entry (visible in Android Recent Apps)
├── HomeLauncherActivity.kt      # Optional dedicated kids' Home Launcher entry
├── CollectionActivity.kt        # 2-level collection shelf & sub-album resume
├── AlbumActivity.kt             # Episode list (locate / search / sort) & mini-player
├── PlayerActivity.kt            # Fullscreen player (portrait/landscape, drawer, timer)
├── ParentControlActivity.kt     # Parental control center & 7-day listening report
├── StoryBoxApp.kt               # Application singletons & Media3 SimpleCache
├── cloud/                       # Quark / Baidu / WebDAV / Aliyun Drive adapters & browser
├── data/                        # Local scan, cloud merge, stats, covers & progress store
├── model/                       # Album, track & mounted cloud models
├── service/                     # Foreground playback service (ExoPlayer + MediaSession + preload)
└── ui/                          # Book covers, custom sheets, 7-day chart & spring motion
```

</details>

---

## ⚖️ Disclaimer & License

- **Disclaimer**: **TingStory** is strictly a local and personal cloud audio player. It does **not** bundle, host, or distribute any audio or copyrighted third-party content. All audio files come from the user's own local storage or personal cloud drives.
- **Acknowledgements & License**: Built upon the open-source foundation of [CloudEar](https://github.com/tab16360/CloudEar). Licensed under the [MIT License](LICENSE).
