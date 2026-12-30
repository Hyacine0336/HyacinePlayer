<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="HyacinePlayer" width="128">
</p>

<h1 align="center"><strong>HyacinePlayer</strong></h1>

<p align="center">
  <a href="README.md">简体中文</a> | English
</p>

<p align="center">Open-source Android 13+ music player for Kugou Concept Edition and local libraries.</p>

<p align="center">
  <a href="https://github.com/Hyacine0336/HyacinePlayer">Repository</a> ·
  <a href="https://github.com/Hyacine0336/HyacinePlayer/releases">Releases</a> ·
  <a href="https://github.com/Hyacine0336/HyacinePlayer/issues">Issues</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-1.0.5-blue?style=flat-square" alt="Version">
  <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android">
  <img src="https://img.shields.io/badge/minSdk-33-blue?style=flat-square" alt="minSdk 33">
  <img src="https://img.shields.io/badge/targetSdk-37-blue?style=flat-square" alt="targetSdk 37">
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-informational?style=flat-square" alt="arm64-v8a">
  <img src="https://img.shields.io/badge/License-AGPL--3.0--or--later-yellow?style=flat-square" alt="License">
</p>

---

## Overview

**HyacinePlayer** (`btm.m.hyacineplayer`) is an independent fork derived from [Aura Player](https://github.com/ColdP/AuraPlayer), licensed under **GNU AGPL-3.0-or-later**.

## Features

### Sources & Library
- **Kugou Concept Edition**: Supports QR code login and SMS verification login.
- **Local Music**: Overview dashboard with song / album / artist / download counts, one-tap Play All and Shuffle actions, a 2×2 quick-entry grid, a horizontal recent-albums strip, and a fast section scroller.
- **Fixed Navigation**: `Online → Local → My`, with isolated queues for online and local playback.

### Interface & Layout
- **HyperOS Style**: Built on MIUIX with three presets (`Default`, `Alive`, `Harmony OS Style`), granular material tuning, and HyperLight JSON import.
- **Material 3 Style**: Uses official `androidx.compose.material3` controls and dynamic theming.
- **Phone & Tablet**: Adaptive single-column / multi-column layouts and tablet navigation rail.
- **UI Scaling**: Defaults to `105%`, with quick presets (`85% / 95% / 100% / 105% / 110% / 115% / 125%`) and a custom slider.

### Lyrics & Audio
- **External Lyrics**: Supports **SuperLyric 4.0**, standalone **Lyricon** (available on all Android devices with live connection status and translation toggle), and Bluetooth lyrics.
- **Audio Engine**: Parametric EQ, Media3 + FFmpeg software decoder, and **USB DAC exclusive output** via native `usbdevfs`.
- **Tools**: Lyric share cards, local tag editor (`jaudiotagger`), and resizable desktop widgets.

## Requirements

| Item | Value |
| --- | --- |
| Package Name | `btm.m.hyacineplayer` |
| Version | `1.0.5` |
| Default Branch | `feat/v4-refactor` |
| Min Android | Android 13 (API 33) |
| Compile / Target SDK | SDK 37.2 / API 37 |
| ABI | `arm64-v8a` |

> **Signing note**: GitHub Releases are built in GitHub Actions. When repository signing secrets are not configured, the workflow generates a self-signed certificate on the runner. Switching signing keys later requires uninstalling the previous APK first.

## Build from Source

Prerequisites:

- JDK 21
- Android SDK 37.2 (`platforms;android-37.2`)
- CMake 3.22.1 and NDK (for native USB exclusive audio output)

```bash
git clone -b feat/v4-refactor https://github.com/Hyacine0336/HyacinePlayer.git
cd HyacinePlayer
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Windows PowerShell:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease
```

Compiled APKs are placed under `~/.aura-build/HyacinePlayer/app/outputs/apk/`.

## Credits & Main Dependencies

- [Aura Player](https://github.com/ColdP/AuraPlayer) — ColdP, AGPL-3.0-or-later
- [HyperChanger](https://github.com/ColdP/HyperChanger) — btm_m, AGPL-3.0-or-later
- [md3Music](https://github.com/zzyoxml/md3Music) — AGPL-3.0 (bundled `libkugou_server.so`)
- [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) — AGPL-3.0
- [Retro Music](https://github.com/RetroMusicPlayer/RetroMusicPlayer) — GPL-3.0-or-later
- [MIUIX](https://github.com/compose-miuix-ui/miuix), [Backdrop / Shapes](https://github.com/Kyant0/AndroidLiquidGlass), [SoftGlass](https://github.com/HaoZai000/SoftGlass) — Apache-2.0
- [SuperLyricApi 4.0](https://github.com/HChenX/SuperLyricApi), [Lyricon Provider 0.1.85](https://github.com/tomakino/lyricon-api) — Apache-2.0
- [Jellyfin Media3 FFmpeg decoder](https://github.com/jellyfin/jellyfin-androidx-media) (GPL-3.0), [jaudiotagger](https://github.com/Adonai/jaudiotagger-android) (LGPL-2.1), [decent-player](https://github.com/Ma145/decent-player) (MIT), [MaterialKolor](https://github.com/jordond/MaterialKolor) (MIT), [ZXing](https://github.com/zxing/zxing) (Apache-2.0)

## License

Licensed under **GNU AGPL-3.0-or-later**. Upstream and third-party notices remain intact:

- [LICENSE](LICENSE)
- [NOTICE.md](NOTICE.md)
- [app/src/main/assets/NOTICE](app/src/main/assets/NOTICE)
