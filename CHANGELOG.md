# Changelog

All notable changes to **HyacinePlayer** are documented in this file.

## v1.0.1 (2026-12-30)

### 中文

#### 页面退出与交互修复
- 修复退出子页面时背景先变暗再闪亮的问题：开始返回时即同步清掉下层暗幕，避免退场结束后延迟提亮，同时降低被覆盖页面的压暗程度。
- 修复退页中途有一段时间无法操作的问题：退场快照就绪后即刻穿透触摸到底层页面，缩短不可见的动画收尾尾段，退出期间不再冻结首页。
- 优化连续操作响应：退页中途连续返回、点击底栏 / 侧栏标签或打开搜索时不再丢点击，会立即结束当前退场并响应新操作。

#### 缩放与转场动效调优
- 重新调校一镜展开与弹窗、子页的缩放弹簧参数，修复进入设置等页面时回弹偏弱、偏机械的问题，恢复快起缓收、带轻盈自然回弹的非线性手感。
- 放开一镜展开尾段的弹性过冲幅度，搭配非对称弧线展开轨迹；将壳层退场与模糊过渡中的常规缓动替换为强调加减速曲线。

#### 播放页手势与指示器
- 修复横滑手势层遮挡点击的问题，恢复**点击封面进入歌词页**（在歌词或播放列表页点击小封面可返回封面），顶部指示点也支持直接点击跳转。
- 新增**双指缩小封面进入播放列表**手势：封面随双指实时缩放，达到阈值后带轻震动切入播放列表，与单指点击、长按进 Coverflow、左右滑页互不干扰。
- 播放页顶部三页指示器（播放列表 / 封面 / 歌词）从三段横条改为三个圆点，随滑动进度连续缩放与渐变亮度；同步优化左右切页弹簧手感。

#### 安装包说明
- 面向 Android 13+（`arm64-v8a`），独立包名 `btm.m.hyacineplayer`。
- 本安装包由 GitHub Actions 云端**自签名**构建；如未配置固定签名密钥，从旧版云端自签名包覆盖安装遇到签名冲突时，请先卸载旧版再安装。

---

### English

#### Page Exit & Responsiveness
- Fixed the dark-to-bright background flash when exiting a subpage: the dim scrim on the underlying page now clears immediately as the exit starts, with a lighter overall dim opacity.
- Eliminated the unresponsive dead window during page exit: once the exit snapshot is captured, touches pass straight through to the page underneath, the invisible spring tail is trimmed, and the home screen is no longer frozen during exit.
- Rapid back presses, bottom/rail tab switches, and search taps during an ongoing exit are no longer dropped—they finalize the closing page immediately and proceed.

#### Motion & Rebound Tuning
- Re-tuned spring damping and stiffness across seamless open/close, modals, and subpages to restore a lively, non-uniform deceleration with a natural, comfortable rebound instead of a stiff/weak settle.
- Raised the subtle elastic overshoot cap on seamless expansion with an asymmetric curved trajectory, and replaced generic easing curves in shell chrome and blur transitions with emphasized decelerate/accelerate curves.

#### Player Gestures & Indicator
- Fixed the horizontal swipe overlay intercepting taps: **tapping the cover now opens Lyrics again** (tapping the compact cover returns to Cover), and the top page dots are directly clickable.
- Added **two-finger pinch-in on the cover to open the Queue**: the cover scales smoothly with your fingers and commits to the Queue with subtle haptic feedback, without conflicting with single-tap, long-press Coverflow, or horizontal swipes.
- Replaced the three-segment bar indicator (`Queue | Cover | Lyrics`) with three circular dots that scale and brighten continuously with `pageOffset`, paired with livelier horizontal page-switch springs.

#### Package & Signing
- Targets Android 13+ (`arm64-v8a`), package name `btm.m.hyacineplayer`.
- Built and **self-signed** by GitHub Actions. If you encounter a signature mismatch when upgrading from a previous CI self-signed build, uninstall the old app first and reinstall.

---

## v1.0.0 (2026-12-29)

### 中文
- 独立包名：`btm.m.hyacineplayer`，面向 Android 13+（`arm64-v8a`）。
- 图标恢复为 **Aura Player** 原版图标（含启动图标与关于页品牌图标）。
- 播放页新增竖屏三页横向滑动：`播放列表 | 封面 | 歌词`，支持跟手滑动、惯性切换与顶部指示器。
- 修复本地歌曲内嵌歌词加载与 `[awlrc:...]` 逐字歌词块解析，补充 FLAC / ID3 二进制直读兜底。
- 音源精简为酷狗概念版与本地音乐，固定三页签「在线 → 本地 → 我的」并保持队列独立。
- 新增本地曲库总览仪表盘（统计、全部播放 / 随机播放、2×2 快捷入口、最近专辑横向条）。
- 双套界面风格：HyperOS（默认 / Alive / Harmony OS Style）与官方 Material 3，默认界面缩放 `105%`。
- 外部歌词支持 SuperLyric 4.0 与独立 Lyricon（全机型可用，支持连接状态与翻译同步）。
- 签名说明：本安装包由 GitHub Actions 云端**自签名**构建。

### English
- Independent package: `btm.m.hyacineplayer` for Android 13+ (`arm64-v8a`).
- Restored the original **Aura Player** launcher and About-page icons.
- Added portrait horizontal swipe paging in the player: `Queue | Cover | Lyrics` with finger-following spring animation and indicator.
- Fixed local embedded lyrics loading and `[awlrc:...]` word-by-word decoding, with FLAC / ID3 binary fallback readers.
- Focused on Kugou Concept Edition and local music with fixed `Online → Local → My` tabs and isolated queues.
- Added Local Library overview dashboard (stats, Play All / Shuffle, 2×2 quick-entry grid, recent albums strip).
- Dual visual styles: HyperOS (`Default` / `Alive` / `Harmony OS Style`) and official Material 3; default UI scale `105%`.
- External lyrics via SuperLyric 4.0 and standalone Lyricon (all Android devices, live status & translation toggle).
- Signing note: This APK is **self-signed** by GitHub Actions.
