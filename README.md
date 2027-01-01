<p align="center">
  <img src="assets/banner.png" alt="Yearbook 2027 Banner" width="100%" />
</p>

<p align="center">
  <strong>A personal 2027 year companion for Android — built with <a href="https://bloodlang.org">Blood</a>, a custom Vulkan UI engine, and native Android media APIs.</strong>
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/Android-API%2028%E2%80%9334-1D4ED8?style=flat-square&logo=android&logoColor=white" />
  <img alt="Language" src="https://img.shields.io/badge/Blood-cdylib%20(arm64)-0F766E?style=flat-square" />
  <img alt="UI" src="https://img.shields.io/badge/UI-Vulkan%20%2B%20Light%2FDark-0F172A?style=flat-square" />
  <img alt="Version" src="https://img.shields.io/badge/version-1.1.4-C2410C?style=flat-square" />
</p>

<p align="center">
  <a href="https://rookieenough.github.io/Orion-Data/app/?id=yearbook-2027">
    <img src="https://raw.githubusercontent.com/RookieEnough/Orion-Store/main/assets/orion-badge.png" alt="Get it on Orion Store" height="60" />
  </a>
</p>

---

## Overview

**Yearbook 2027** brings together everything you want to plan, track, and remember across the year in one fast, lightweight (~1.6 MB) Android app:

- **Month** — Interactive 2027 calendar grid with year-progress bar, quick month picker, customizable weekend rules, week-start toggle (Sunday or Monday), holiday/photo indicators, and daily selfie preview.
- **Holidays** — Worldwide public holiday lookup and local caching via [Nager.Date](https://date.nager.at/) (with Egypt holidays built in offline) and one-tap jump to any holiday on the calendar.
- **Goals & Icks** — Categorized 2027 goals (*Work, Personal, Health, Travel, Finance*) with progress tracking and quick-add suggestions, plus a dedicated **2027 Ick List** tab.
- **Memories & MP4 Recap** — Daily mood log, front-camera selfie capture or gallery import with dual storage (app-private + gallery), and **MP4 timelapse video export** (monthly or full-year, vertical or landscape, configurable FPS, date stamp, and title card).
- **Light & Dark Themes** — Architectural Cobalt / Alabaster light mode and Obsidian dark mode, synced with system bars and native dialogs.

<p align="center">
  <img src="assets/preview.png" alt="Yearbook 2027 four-tab overview" width="100%" />
</p>

## Screenshots

| Month (Light) | Month (Dark) | Holidays | Goals & Icks | Memories |
| :---: | :---: | :---: | :---: | :---: |
| <img src="assets/screen_month.png" alt="Month tab (Light)" width="170" /> | <img src="assets/screen_dark.png" alt="Month tab (Dark)" width="170" /> | <img src="assets/screen_holidays.png" alt="Holidays tab" width="170" /> | <img src="assets/screen_goals.png" alt="Goals tab" width="170" /> | <img src="assets/screen_memories.png" alt="Memories tab" width="170" /> |

---

## Countries & Holidays

- **Full country selector:** Choose any supported country from Android's `Locale.getISOCountries()` list inside **Settings** (excluding `IL`).
- **Offline cache:** Holidays for 2027 are fetched from the [Nager.Date API](https://date.nager.at/) (`date.nager.at/api/v3/PublicHolidays/2027/{code}`) and cached locally on-device.
- **Built-in Egypt calendar:** Egypt (`EG`) holidays work offline out of the box without any network request.
- **Flexible calendar rules:** Override weekend days (**Fri & Sat**, **Sat & Sun**, or **Sun only**) and week start (**Sunday** or **Monday**) anytime from **Settings**.

---

## Project Structure

```text
.
├── main.blood              # App UI views, theme tokens, event routing, FFI bindings
├── model.blood             # YearbookState, calendar math, snapshot persistence, models
├── package.blood           # Blood package manifest (yearbook2027) & exported symbols
├── AndroidManifest.xml     # com.edris.yearbook2027 manifest (minSdk 28, targetSdk 34)
├── build_apk.sh            # End-to-end build, align, and debug-sign script
├── android/host/           # C Vulkan/text host & photo_bridge.c JNI bridge
├── java/com/edris/yearbook2027/
│   └── MainActivity.java   # Camera/gallery, SharedPreferences, holidays, MP4 encoder
├── res/                    # Adaptive launcher icons (mdpi–xxxhdpi), colors, styles
└── assets/                 # Icon SVGs, banner, feature overview, flag-map SVG source
```

### How It Works

1. **Blood Core (`main.blood`, `model.blood`)** compiles to `lib/arm64-v8a/libapp.so` and drives layout, rendering, and state snapshots (`P27V4` format).
2. **C Host (`android/host/`)** renders via Vulkan/Skia-free text atlas and bridges UI actions over JNI (`photo_bridge.c`).
3. **Android Host (`MainActivity.java`)** handles native dialogs, front-camera capture, holiday fetching/caching, dual photo storage, and `MediaCodec` / `MediaMuxer` MP4 export.

---

## Build & Install

### Prerequisites

- [Blood](https://bloodlang.org) toolchain (`blood` on `PATH`, UI Android Java sources at `$HOME/Projects/blood/pkg/ui/android/java`)
- JDK 11+ (`JAVA_HOME`)
- Android SDK (`platforms/android-34`, `build-tools/34.0.0`) & NDK `27.2.12479018`
- Python 3 (for APK zip assembly in `build_apk.sh`)

### Build the APK

```bash
./build_apk.sh
```

Output: `build/android/yearbook2027.apk` (~1.6 MB, debug-signed for `arm64-v8a`).

### Install & Launch via ADB

```bash
"$ANDROID_HOME/platform-tools/adb" install -r build/android/yearbook2027.apk
"$ANDROID_HOME/platform-tools/adb" shell am start -n com.edris.yearbook2027/.MainActivity
```

---

## Storage & Exports

- **App State & Settings:** Stored locally in Android `SharedPreferences("yearbook2027")` and encoded state snapshots.
- **Daily Selfies:** Saved in app-private storage (`selfies/full` and `selfies/thumb`) for fast timelapse export and reload.
- **Exported Videos:** Saved as MP4 files in `Movies/Yearbook2027/` (`Yearbook2027_<Month|Year>_<...>.mp4`).

---

## App Icon

<p align="left">
  <img src="assets/icon.png" alt="Yearbook 2027 Icon" width="96" />
</p>

The launcher icon combines the **Yearbook 2027** calendar mark with the Palestine flag map vector (`assets/palestine_flag_map.svg`), rendered crisply across all Android adaptive and legacy mipmap densities (`mdpi`–`xxxhdpi`).

- Source SVG: [File:Flag map of Mandatory Palestine with a Palestinian flag.svg](https://commons.wikimedia.org/wiki/File:Flag_map_of_Mandatory_Palestine_with_a_Palestinian_flag.svg) (Wikimedia Commons).
