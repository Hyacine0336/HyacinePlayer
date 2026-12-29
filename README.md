<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" alt="HyacinePlayer 图标" width="128">
</p>

<h1 align="center"><strong>HyacinePlayer</strong></h1>

<p align="center">面向 Android 13+ 的开源音乐播放器，支持酷狗概念版与本地音乐播放。</p>

<p align="center">
  <a href="https://github.com/Hyacine0336/AliveSmusic">源码仓库</a> |
  <a href="https://github.com/Hyacine0336/AliveSmusic/releases">发布版本</a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Version-V4.0.0--dev-blue?style=flat-square" alt="版本">
  <img src="https://img.shields.io/badge/Platform-Android-green?style=flat-square&logo=android" alt="平台">
  <img src="https://img.shields.io/badge/minSdk-33-blue?style=flat-square" alt="最低 SDK">
  <img src="https://img.shields.io/badge/targetSdk-37-blue?style=flat-square" alt="目标 SDK">
  <img src="https://img.shields.io/badge/License-AGPL--3.0--or--later-yellow?style=flat-square" alt="许可证">
</p>

## 关于本项目

**HyacinePlayer**（`V4.0.0-dev`，包名 `btm.m.hyacineplayer`）是 [Aura Player](https://github.com/ColdP/AuraPlayer)（AGPL-3.0-or-later，作者 ColdP）的独立衍生分支，不依赖 AliveSmusic。本项目继续以 GNU AGPL-3.0-or-later 开源分发，并保留上游与各第三方项目的版权声明与致谢。

## 主要功能

- **音源与登录**：支持酷狗概念版（App 扫码登录与短信验证码登录）以及本地音乐库播放与管理。
- **导航与队列**：固定三页签「在线 → 本地 → 我的」，在线与本地使用独立队列策略，互不干扰。
- **双套界面风格**：
  - **HyperOS 风格**：内置 **默认 / Alive / Harmony OS Style（气态玻璃）** 三套材质预设，支持参数微调与 HyperLight JSON 参数导入。
  - **官方 Google Material 3 风格**：基于 `androidx.compose.material3:material3:1.4.0` 构建。
- **双端适配**：针对手机与平板提供自适应布局与窗口尺寸适配。
- **系统歌词输出**：支持 **SuperLyric 4.0**、**Lyricon**、**小米超级岛**与**蓝牙歌词**同步输出。
- **音频引擎**：内置参量均衡器与 **USB DAC 独占输出**（基于原生 `usbdevfs` 等时传输），并使用 Media3 及 FFmpeg 软件解码扩展。
- **播放视觉与桌面组件**：提供多款着色器歌词背景与多种尺寸的桌面小部件。
- **歌词与标签工具**：支持歌词分享卡片导出以及基于 `jaudiotagger` 的本地音频标签编辑。

## 兼容性与要求

| 项目 | 说明 |
| --- | --- |
| 包名 | `btm.m.hyacineplayer` |
| 当前版本 | `V4.0.0-dev` |
| 最低版本 | Android 13（API 33） |
| 编译 / 目标 SDK | Android SDK 37.2 / API 37 |
| 支持架构 | `arm64-v8a` |

## 从源码构建

构建环境要求：

- **JDK**：21
- **Android SDK**：37.2（`platforms;android-37.2`）
- **Gradle**：9.6.1（使用仓库内 Gradle Wrapper）
- **NDK / CMake**：用于构建 USB 独占输出原生驱动（CMake 最低 3.22.1）

在 `local.properties` 中配置 `sdk.dir` 后执行：

```bash
git clone https://github.com/Hyacine0336/AliveSmusic.git
cd AliveSmusic
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Windows PowerShell：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

Debug APK 输出路径：`app/build/outputs/apk/debug/app-debug.apk`。

## 上游致谢与主要依赖

- [Aura Player](https://github.com/ColdP/AuraPlayer) — ColdP，AGPL-3.0-or-later（基础框架与上游来源）
- [HyperChanger](https://github.com/ColdP/HyperChanger) — btm_m，AGPL-3.0-or-later（材质、导航动画与部分组件）
- [md3Music](https://github.com/zzyoxml/md3Music) — AGPL-3.0（内置 `libkugou_server.so` 酷狗 API 服务）
- [HyperMusicCover](https://github.com/zyl6932/HyperMusicCover) — AGPL-3.0（逐字歌词渲染与解析来源）
- [Retro Music](https://github.com/RetroMusicPlayer/RetroMusicPlayer) — GPL-3.0-or-later（首页结构与媒体库排序参考）
- [MIUIX](https://github.com/compose-miuix-ui/miuix)（Apache-2.0）、[Backdrop / Shapes](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0）、[SoftGlass](https://github.com/HaoZai000/SoftGlass)（Apache-2.0）
- AndroidX Compose Material 3 1.4.0（Apache-2.0）
- [SuperLyricApi 4.0](https://github.com/HChenX/SuperLyricApi)（Apache-2.0）
- [Lyricon Provider 0.1.85](https://github.com/tomakino/lyricon-api)（Apache-2.0）
- [Jellyfin Media3 FFmpeg decoder](https://github.com/jellyfin/jellyfin-androidx-media)（GPL-3.0）、[jaudiotagger](https://github.com/Adonai/jaudiotagger-android)（LGPL-2.1）、[decent-player](https://github.com/Ma145/decent-player)（MIT）、[MaterialKolor](https://github.com/jordond/MaterialKolor)（MIT）、[ZXing](https://github.com/zxing/zxing)（Apache-2.0）

## 许可证

本项目按 **GNU AGPL-3.0-or-later** 分发，各第三方依赖与上游历史声明保留原有许可与版权归属。详情见：

- [LICENSE](LICENSE)
- [NOTICE.md](NOTICE.md)
- [app/src/main/assets/NOTICE](app/src/main/assets/NOTICE)（应用内开源声明）
