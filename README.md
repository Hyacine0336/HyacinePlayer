<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="HyacinePlayer" width="128">
</p>

<h1 align="center"><strong>HyacinePlayer</strong></h1>

<p align="center">
  简体中文 | <a href="README_en.md">English</a>
</p>

<p align="center">面向 Android 13+ 的开源音乐播放器，支持酷狗概念版与本地音乐。</p>

<p align="center">
  <a href="https://github.com/Hyacine0336/HyacinePlayer">源码仓库</a> ·
  <a href="https://github.com/Hyacine0336/HyacinePlayer/releases">版本发布</a> ·
  <a href="https://github.com/Hyacine0336/HyacinePlayer/issues">问题反馈</a>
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

## 简介

**HyacinePlayer**（包名 `btm.m.hyacineplayer`）是基于 [Aura Player](https://github.com/ColdP/AuraPlayer) 的独立衍生分支，面向日常手机与平板听歌场景，以 **GNU AGPL-3.0-or-later** 开源发布。

## 功能

### 音源与曲库
- **酷狗概念版**：支持 App 扫码登录与短信验证码登录。
- **本地音乐**：重新设计的曲库总览页，顶部展示歌曲 / 专辑 / 歌手 / 已下载统计与「全部播放 / 随机播放」，下方提供 2×2 快捷入口、最近专辑横向封面条与快速索引滚动条。
- **固定三页签**：`在线 → 本地 → 我的`，在线与本地队列互相独立。

### 界面与双端适配
- **HyperOS 风格**：遵循 MIUIX 规范，内置 `默认`、`Alive`、`Harmony OS Style` 三套预设，支持参数细调与 HyperLight JSON 参数导入。
- **Material 3 风格**：基于 `androidx.compose.material3` 官方组件与动态配色。
- **手机与平板布局**：自适应单列 / 多列与侧边导航栏。
- **界面缩放**：默认 `105%`，提供 `85% / 95% / 100% / 105% / 110% / 115% / 125%` 快捷档位与自定义滑块。

### 歌词与音频
- **系统歌词输出**：支持 **SuperLyric 4.0**、独立 **Lyricon**（支持所有 Android 机型，含连接状态检测与翻译同步开关）以及蓝牙歌词。
- **音频引擎**：内置参量均衡器、Media3 + FFmpeg 解码扩展，以及基于原生 `usbdevfs` 的 **USB DAC 独占输出**。
- **实用工具**：歌词分享卡片、本地音频标签编辑（`jaudiotagger`）与多尺寸桌面小部件。

## 安装要求

| 项目 | 参数 |
| --- | --- |
| 应用包名 | `btm.m.hyacineplayer` |
| 当前版本 | `1.0.5` |
| 默认分支 | `feat/v4-refactor` |
| 最低系统 | Android 13（API 33） |
| 编译 / 目标 SDK | SDK 37.2 / API 37 |
| 支持架构 | `arm64-v8a` |

> **签名说明**：GitHub Releases 由 Actions 云端自动构建。未配置仓库签名 Secrets 时将使用云端生成的自签名证书；如后续更换签名证书，需卸载旧包后重装。

## 从源码构建

环境要求：

- JDK 21
- Android SDK 37.2（`platforms;android-37.2`）
- CMake 3.22.1 及 NDK（用于编译 USB 独占输出原生库）

```bash
git clone -b feat/v4-refactor https://github.com/Hyacine0336/HyacinePlayer.git
cd HyacinePlayer
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Windows PowerShell：

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleRelease
```

构建产物默认输出在 `~/.aura-build/HyacinePlayer/app/outputs/apk/`。

## 致谢与主要依赖

- [Aura Player](https://github.com/ColdP/AuraPlayer) — ColdP，AGPL-3.0-or-later
- [HyperChanger](https://github.com/ColdP/HyperChanger) — btm_m，AGPL-3.0-or-later
- [md3Music](https://github.com/zzyoxml/md3Music) — AGPL-3.0（内置 `libkugou_server.so`）
- [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) — AGPL-3.0
- [Retro Music](https://github.com/RetroMusicPlayer/RetroMusicPlayer) — GPL-3.0-or-later
- [MIUIX](https://github.com/compose-miuix-ui/miuix)、[Backdrop / Shapes](https://github.com/Kyant0/AndroidLiquidGlass)、[SoftGlass](https://github.com/HaoZai000/SoftGlass) — Apache-2.0
- [SuperLyricApi 4.0](https://github.com/HChenX/SuperLyricApi)、[Lyricon Provider 0.1.85](https://github.com/tomakino/lyricon-api) — Apache-2.0
- [Jellyfin Media3 FFmpeg decoder](https://github.com/jellyfin/jellyfin-androidx-media)（GPL-3.0）、[jaudiotagger](https://github.com/Adonai/jaudiotagger-android)（LGPL-2.1）、[decent-player](https://github.com/Ma145/decent-player)（MIT）、[MaterialKolor](https://github.com/jordond/MaterialKolor)（MIT）、[ZXing](https://github.com/zxing/zxing)（Apache-2.0）

## 许可证

本项目基于 **GNU AGPL-3.0-or-later** 发布，第三方依赖与上游版权声明保持不变：

- [LICENSE](LICENSE)
- [NOTICE.md](NOTICE.md)
- [app/src/main/assets/NOTICE](app/src/main/assets/NOTICE)
