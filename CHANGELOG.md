# Changelog

All notable changes to **HyacinePlayer** are documented in this file.

## v1.0.8.1 (2027-01-02)

### 中文

- **搜索页底层重构（彻底解决点击标签闪烁）**：新增独立的 `SearchPage`，将搜索状态读取与重组完全隔离在搜索页内部，不再触发 `AuraRoot` 全壳重组；移除平底上强制叠加的 `SoftGlass` 离屏着色器，改用原生材质输入栏与带连续滑动指示器的分类栏（支持窄屏横向滚动与多标签滚动位置记忆）。
- **搜索页可视性与配色重构**：统一使用 `surface` 页面底色与清晰卡片/轨道层次，新增 `resolveSearchPagePalette` 针对 HyperOS 深浅色（动态取色开/关）与 Material 3 Expressive 独立调优来源切换、输入框、分类滑块、`综合` 分类徽标与建议/历史列表对比度。
- **搜索结果缓存与流畅度优化**：新增 `SearchPageCache`（按关键词、源、分类、设置与云端代数缓存，支持本地曲库变更自动失效与 LRU 淘汰）；搜索结果缩略图直出不再延迟闪烁，加载状态改为固定高度的细线提示。
- **修复搜索页歌曲三点菜单模糊背景错位**：搜索页建立独立的 `LayerBackdrop`，点击歌曲三点打开的 `SongActionsSheet`（及歌单选择/音频信息等后续弹层）改为实时采样搜索页本身，不再错误模糊背后的首页。
- **清理「歌曲搜索」过时设置**：移除已由入口上下文接管而失效的「默认搜索源」；修正「记住上次搜索分类」文案并随分类筛选栏开关联动显隐；关闭分类栏时自动重置默认分类为综合；统一文案「云端 → 在线」并清理设置搜索中的过期关键词。
- **修复「取色模式」问题**：补齐 Material 3 + Monet 下全部 9 套调色盘生效（不再写死 `SchemeExpressive`）；消除 HyperOS + Oklab 双重颜色过渡动画；关闭取色时不再向 `ThemeController` 透传 `keyColor`；选择「黑白极简」时自动隐藏无效的调色盘选项，展开/收起统一使用平滑 `BlurAnimatedVisibility`。
- **全面修复字体与行间距 Bug**：
  - `auraTextStyles` 与 `auraMaterial3Typography` 全量补齐相对 `em` 行高、`PlatformTextStyle(includeFontPadding = false)` 与 `LineHeightStyle(Center, None)`，消除切换 MiSans / HarmonyOS Sans / Noto Sans CN 时的行高跳变；补全 `subtitle` 槽位（修复分组标题滞留系统字体）。
  - 修正 `MiSansVF.ttf` 非标准 `wght` 轴（`150..700`）分段线性映射，解决 `Normal`/`Medium`/`Bold`/`Heavy` 错位与粗细调节失效；修复 `SYSTEM` 字体负字重反转与 `LocalAppTypeface` 恒空问题。
  - 修复 `PlayerLyricView` 字体并发读取竞态与多行歌词行距归一化；补齐底部导航栏（HyperOS / Liquid / M3 / Alive）、播放器时间、Coverflow 计数胶囊与歌词海报对全局字体的继承并放宽过紧行高；限制字体缓存 LRU 上限并修复伪斜体合成。

### English

- **Ground-up Search page refactor (eliminates tab-click flash)**: Introduced a self-contained `SearchPage` that isolates all search state reads from `AuraRoot`, removes forced offscreen `SoftGlass` shaders over the flat background, and replaces them with a native themed search bar and a continuous draw-phase sliding category indicator (with scrollable narrow-screen fallback and per-tab scroll position memory).
- **Search page visibility & color palette overhaul**: Switched to `surface` canvas with crisp card/track elevation and added `resolveSearchPagePalette` covering HyperOS light/dark (dynamic color on/off) and Material 3 Expressive with higher contrast, rounded category badges, and proper divider/empty-state hierarchy.
- **Per-query search caching & smoother list rendering**: Added `SearchPageCache` keyed by query, scope, category, settings signature, and cloud generation (auto-invalidated on local library changes, LRU-bounded); disabled deferred placeholder stagger on search thumbnails and replaced list dimming with a fixed-height loading hairline.
- **Fixed three-dots song menu blur backdrop on Search**: Wrapped `SearchPage` in its own `LayerBackdrop` so `SongActionsSheet` and downstream dialogs blur the live Search page instead of the hidden Home screen.
- **Cleaned up obsolete Search settings**: Removed the redundant default search source dropdown (now context-aware by entry tab), renamed/linked remember-category and default-category options to the category tabs toggle, aligned "Online" terminology, and removed stale keywords from Settings Search.
- **Fixed Color Extraction Mode**: Dispatched all 9 MaterialKolor `Scheme*` palettes in M3 + Monet instead of hardcoding `SchemeExpressive`, removed duplicate 520ms color transitions in HyperOS + Oklab, stopped passing `keyColor` when extraction is Off, hid the palette selector for monochrome preset, and switched reveals to `BlurAnimatedVisibility`.
- **Comprehensive font & line-spacing fixes**: Normalized all `auraTextStyles` and `auraMaterial3Typography` slots with relative `em` line heights, `includeFontPadding = false`, and `LineHeightStyle(Center, None)`; added the missing `subtitle` slot; mapped CSS weights `100..900` onto `MiSansVF.ttf`'s `150..700` axis; fixed `SYSTEM` negative weight-offset inversion and permanently null `LocalAppTypeface`; normalized multi-line lyric spacing and fixed the `PlayerLyricView` font capture race; wired `LocalAppFontFamily` into bottom bars, player timestamps, Coverflow badge, and lyric share posters with safer badge line heights; bounded font caches with LRU and fixed faux-italic synthesis.

---

## v1.0.8 (2027-01-02)

### 中文

#### AliveSMusic 视觉对齐与华为 HarmonyOS 沉浸光感规范对齐
- **新增 `LocalHyperOsMaterialPreset` 全链路联动**：将当前 HyperOS 材质预设（`默认` / `Alive` / `Harmony OS Style`）下发至全局组件及材质预览页，切换预设即可实时看到真实管线差异；高级参数区新增「折射厚度」滑块，且所有滑块默认值与「通透度」基准统一跟随当前预设。
- **`Alive` 预设对齐原版 AliveSMusic**：恢复 `93f9c26` 通透水晶比例（`opacity = 84`、`selectionOpacity = 128`、收紧 `innerGlowRange = 85` 与轻盈底色透明系数），在底栏、搜索球与侧边 Rail 上重新接入 `aliveOptics` 橡皮筋回弹触感，同时避免重复静息内晕光与双重模糊叠加。
- **`Harmony OS Style` 对齐华为 HarmonyOS 沉浸光感（HDS）规范**：提高雾化模糊半径、压低雾面内晕光与阴影、增强无色散 2.5D 轻微折射；新增 `drawHarmonyBevelSpecular` 2.5D 定向斜角高光（物理高度限幅 12dp 的顶光漫射带 + 深浅模式独立限幅的四段渐变细边）与指尖点光扩散（`1.35x` 半径四段柔光平滑淡出）。
- **审查修复**：修复 `NavigationStyle.MATERIAL` 下底部搜索球被强制套用柔光玻璃的污染；移除 `LeftNavRail` 双重内晕与竖向横向膨胀；移除 `SoftGlassMaterial` 中 `Alive` 预设的双重模糊；优化 `materialOptics` 路径复用与跟手光淡出。

#### 标签编辑器在线源重构与图标更新
- **仅保留三大在线源并统一英文命名**：移除 `Deezer` 与 `MusicBrainz`，仅保留 **`Apple Music`**、**`KuGou Music`**、**`KuWo Music`**，同步清理语言文件与废弃图标。
- **更换红底白音符 Apple Music 矢量图标与酷我官方图标**：删除旧版白底 PNG，新增 `ic_source_apple_music.xml`（官方红渐变底 + 白色音符）并换用酷我官方 128×128 图标 `ic_source_kuwo.png`，统一圆角与 `ContentScale.Fit`。
- **修复 `KuWo Music` 搜索与详情补全**：直连 `search.kuwo.cn/r.s` 搜索与 `albuminfo` 专辑补全（发行日期、专辑艺人、音轨号），无封面时兜底 `artistpicserver.kuwo.cn`；自动将 `kwcdn`/`sycdn` 域名重写为 `https://img1.kuwo.cn/` 避免 TLS 握手失败，并保留 HTML 数字/十六进制实体解码与日期校验。
- **标签编辑页性能与玻璃对齐优化**：进入时改为零拷贝直读（仅保存时按需复制缓存）、封面尺寸解析移至 IO 线程、在线搜索面板与大图弹窗改为懒挂载、缩略图限制解码尺寸；`neutralSheetMaterial`、`drawAppGlassBackdrop`、`InteractiveToolbarGlass` 与 `TagOnlineSearchSheet` 统一对齐外部壳层材质（消除嵌套模糊与双重高光，完整支持 `Alive` / `Harmony OS Style` / `M3` / `流畅`）。
- **审查修复**：新增 `optNonNullString` 彻底避免 JSON `null` 泄露为 `"null"` 字符串；修复 `toHttps()` 协议相对路径与多尺寸封面正则；修复搜索提交重复请求、多标签页切换丢失加载态、编辑歌曲后重开搜索框保留旧关键词与 `Role.Tab` 无障碍选中态。

### English

#### AliveSMusic & Huawei HarmonyOS Immersive Light (HDS) Glass Alignment
- **Full `LocalHyperOsMaterialPreset` pipeline**: Propagated the active preset (`DEFAULT` / `ALIVE` / `HARMONY_OS`) across glass surfaces and the live preview; added the Bevel Thickness slider in Advanced Parameters and aligned all slider defaults and translucency midpoint with the active preset.
- **`Alive` preset aligned with original AliveSMusic**: Restored airy crystal translucency (`opacity = 84`, `selectionOpacity = 128`, tighter `innerGlowRange = 85`, lighter tint alphas) and re-enabled tactile `aliveOptics` rubber-band feedback without stacking resting glow or double blur.
- **`Harmony OS Style` aligned with Huawei HDS Immersive Light**: Tuned wide atmospheric blur, lower inner haze, subtle non-chromatic 2.5D refraction, and softer shadow; added `drawHarmonyBevelSpecular` (12dp-capped top ambient wash + dark-mode-safe 4-stop directional bevel rim) and wider 4-stop point-light diffusion with smooth decay.
- **Audit fixes**: Fixed M3 Expressive search orb glass contamination, removed double inner glow/bevel and vertical rail horizontal bloating on `LeftNavRail`, eliminated double blur on `Alive` in `SoftGlassMaterial`, and reduced per-frame `Path` allocations in `materialOptics`.

#### Tag Editor 3-Source English Overhaul & New Vector Icons
- **Kept only 3 sources in English**: Removed `Deezer` and `MusicBrainz`; retained **`Apple Music`**, **`KuGou Music`**, and **`KuWo Music`**, cleaning up language assets and legacy drawables.
- **Official source icons**: Replaced the old Apple Music PNG with a red-gradient white-note vector (`ic_source_apple_music.xml`) and added the official 128×128 KuWo Music icon (`ic_source_kuwo.png`), clipping consistently with `RoundedCornerShape(4.dp)` and `ContentScale.Fit`.
- **Fixed `KuWo Music` search & enrichment**: Switched directly to `search.kuwo.cn/r.s` search and `albuminfo` enrichment (release date, album artist, track number) with `artistpicserver.kuwo.cn` fallback; rewrote `kwcdn`/`sycdn` cover hosts to `https://img1.kuwo.cn/` to fix TLS failures, with numeric/hex HTML entity decoding and release-date validation.
- **Tag editor performance & glass alignment**: Switched entry to zero-copy direct read (lazy cache copy only on save), moved cover bounds decoding off the main thread, lazy-mounted overlays, bounded Coil thumbnail decoding, and aligned `neutralSheetMaterial`, `drawAppGlassBackdrop`, `InteractiveToolbarGlass`, and `TagOnlineSearchSheet` with the app shell (removing nested blur and duplicate highlights across `Alive` / `Harmony OS Style` / `M3` / `Smooth`).
- **Audit fixes**: Added `optNonNullString` to prevent literal `"null"` leaks, fixed protocol-relative URLs and cover size regexes, eliminated duplicate submit requests, fixed per-tab loading indicators, refreshed stale queries on reopen, and added `selected` semantics on source tabs.

---

## v1.0.7.1 (2027-01-02)

### 中文

#### 原生 MiuiX 玻璃适配与深色模式修复
- **1:1 对齐原生 MiuiX `GlassStyle`**：移除叠加导致暗色过亮的 `hyacineGlassRimAndDepth()`；`HyperOsMaterialPreset.DEFAULT` 恢复为中性 `100` 系数，避免把 MiuiX 原生折射/厚度/内晕光削弱；高光/反光系数增加上限保护，防止 `Harmony OS Style` 过曝。
- **消除深色玻璃发灰与过亮**：`HyperOsGlassNavigation` 外阴影改用 `ClipOp.Difference` 裁出胶囊内部，杜绝 6 层阴影透进半透明玻璃；修复 `SoftGlassMaterial` 深色模式误用正亮度偏移并同步压低底栏、迷你播放条、下拉菜单、弹窗和播放页菜单的深色高光。
- **退出播放页底栏闪透明根治**：`PlayerMorphGlassSurface` 不再在组合期读取 `morphProgress.value` 与 `shapeProvider()`（改为 `graphicsLayer` 动态裁切），提前预热窗口至 `0.42f`；`morphLiteGlassSurface` 保持 `alpha = 1f` 消除交叉淡出凹陷；`SMOOTH` 材质改为平滑插值透明度。
- **Material 3 Expressive 彻底隔离**：`miniPlayerMaterial` 最外层优先拦截 `AppUiStyle.MATERIAL`；独立搜索页不再强制覆写回 HyperOS；弹窗、菜单、卡片与双栏分段按钮补齐 `.clip(shape)` 与 M3 色阶。

#### 平板适配与双栏打磨
- **修复竖屏平板底栏与播放条宽度错位**：竖屏平板（`600–839dp`）底栏同步限宽 `540dp` 居中，与上方迷你播放条左右对齐。
- **双栏底部与边距优化**：`HyacineSplitScaffold` 不再把底部避让加在外层 `Row`（消除底部 116dp 死白），改为内层列表独立留白；`LocalRailContentInset > 0` 时减少重复左间距，`CatalogDetails` 双栏右栏边距从 `56dp` 收回 `16dp`。
- **桌面小部件与歌单双栏修复**：桌面小部件 6 颗尺寸胶囊支持横向滚动，防止 840dp 平板下挤压标题；歌单下拉刷新移入右栏歌曲列表；旋转切回单栏时自动收起深层子路由。

#### 独立上下文感知搜索页、歌词排序与清理
- **独立搜索页修复**：提升至 `zIndex(20f)` 并移除 `railInset` 阈值依赖，彻底解决分屏/窄横屏下被 `LeftNavRail` 遮挡；切换 Rail 标签时自动关闭搜索；标题、搜索框、分类栏与结果列表统一 `920dp` 居中对齐；增强「本地 | 在线」切换器深色对比度与 `Role.Tab` 无障碍语义，并按入口自动匹配默认源（我的页 → 在线）。
- **修复 P0/P1 交互与逻辑 Bug**：修复本地多选返回键 `BottomNavigationTab.LOCAL.ordinal` 索引错误；修复 `AccountHeaderCard` 登出后误禁用登录按钮；修复 `KuwoLyrics` 非 JSON 报错跳过兜底与 HTML 实体未解码；修复 `SongSorting` 倒序把空值/零值翻到顶部；移除 `PlayerCoverflow` 重复嵌套长按监听；`LyricOptionsMenu` 增加高度余量防字体放大裁切。
- **移除 HyperLight 导入与清理设置页**：彻底删除 `HyperLightPresetImporter` 与相关入口；修复 `crash_logs` 路由拼写错位、`onEnterOobe` 透传、流畅材质下 `NavigationMaterialPage` 白屏与 `HyacineSplitSelectItem` 按压缩放反馈，清理过期设置死代码。
- **移除 `LRCLIB` 歌词来源**：删除 `LRCLIB` 枚举、接口与菜单项，保留 `Auto` / `Local` / `KuGou` / `KuWo`；旧偏好自动回退至 `Auto`。

### English

#### Native MiuiX GlassStyle & Dark-Mode Fixes
- **1:1 native MiuiX `GlassStyle` adaptation**: Removed `hyacineGlassRimAndDepth()` (which doubled specular brightness in dark mode); reset `HyperOsMaterialPreset.DEFAULT` multipliers to neutral `100` so MiuiX optics are preserved; clamped high-end light/reflect multipliers.
- **Fixed muddy/bright dark glass**: Clipped the interior pill out of `HyperOsGlassNavigation`'s 6-layer shadow canvas (`ClipOp.Difference`); fixed `SoftGlassMaterial` dark brightness and calmed dark-mode highlights across bars, mini player, menus, and dialogs.
- **Fixed exit-player mini-bar flash**: Stopped reading `morphProgress.value` and `shapeProvider()` during composition inside `PlayerMorphGlassSurface` (moved dynamic clipping into `graphicsLayer`), raised live-glass prewarm to `0.42f`, removed the crossfade alpha dip, and interpolated `SMOOTH` alpha smoothly.
- **Strict Material 3 Expressive isolation**: Intercepted `AppUiStyle.MATERIAL` at the top of `miniPlayerMaterial`, preserved M3 style in Search, and added missing `.clip(shape)` and M3 color tokens across dialogs, menus, and split-pane switchers.

#### Tablet & Two-Pane Fixes
- Aligned portrait tablet bottom bar width (`540dp`) with the centered mini player.
- Moved bottom padding from `HyacineSplitScaffold`'s outer `Row` into inner scrollable panes, reduced double start padding under `LeftNavRail`, and trimmed `CatalogDetails` two-pane inner horizontal margin to `16dp`.
- Made the 6-pill desktop widget tier switcher horizontally scrollable on `840dp` tablets, moved `PullToRefresh` into the playlist tracklist pane, and reset deep `detailStack` routes when rotating out of two-pane mode.

#### Standalone Search Page, Lyrics, Sorting & Cleanup
- Raised `HomeSearchOverlay` above `LeftNavRail` (`zIndex(20f)`), aligned header/search/filters/results to `920dp` max width, enhanced `SearchScopeSwitcher` dark contrast/animation/semantics, respected `effectiveSources`, and dismissed search when switching rail tabs.
- Fixed Local multi-select `BackHandler` ordinal (`LOCAL`), `AccountHeaderCard` logout button enablement, `KuwoLyrics` non-JSON fallback and HTML entity decoding, `SongSorting` blank-last reversal, `PlayerCoverflow` duplicate long-press detectors, and `LyricOptionsMenu` height headroom.
- Removed HyperLight import completely, fixed `crash_logs` routing, `onEnterOobe` pass-through, `SMOOTH` material blank page, `HyacineSplitSelectItem` press scale, and dead settings helpers.
- Removed the `LRCLIB` lyric source across engine, menus, and tests (retaining `Auto` / `Local` / `KuGou` / `KuWo`); legacy preferences fall back to `Auto`.

---

## v1.0.7 (2027-01-01)

### 中文

#### 双主题平板双栏架构与统一动效
- **新建双主题双栏底座 `HyacineSplitScaffold`**：
  - **HyperOS (MiuiX)**：遵循 MiuiX 平行视窗规范，移除生硬的 `0.5dp` 描边黑框，采用无边框层级色阶、`VerticalDivider`（`MiuixTheme.colorScheme.dividerLine`）以及 `folmeSpring` 物理弹簧。
  - **Material 3 (Expressive)**：采用 M3 `surfaceContainer` 色阶层级、`secondaryContainer` 胶囊选中态以及 `m3ExpressiveSpatialSpring` / `m3ExpressiveEffectsSpring`。
- **四套全场景统一双栏动效**：协同错峰入场、左栏按压微沉与底色平滑过渡、右栏同级切换轻滑淡入淡出、右栏深层子页左右压栈与逐级返回。
- **全场景 100% 覆盖（`>= 840dp` 平板横屏）**：
  - **设置中心**：**11/11 一级设置项**（外观、云端、本地、搜索、首页侧边栏、正在播放界面、歌词、音频、桌面小部件、诊断与导出、关于）全部右栏内联；**13 个深层子页**支持右栏内部压栈切换与系统返回逐级出栈。
  - **歌单 / 专辑 / 歌手详情页**：全部接入 `HyacineSplitScaffold`，左侧固定封面操作卡片、右侧独立滚动内容区，背景封面色自然铺满两栏。
- **双端布局规范与壳层重构**：
  - 统一页面边距（手机 `16dp` / 平板竖屏 `24dp` / 平板横屏 `28dp`）、网格列数（`2 / 3 / 4` 列）、歌曲列数（`1 / 1 / 2` 列）及卡片宽度（`144 / 160 / 168dp`）。
  - 平板横屏移除左侧竖排歌词与细长播放胶囊，改为精简单列 Rail + 底部居中 `540dp` 横向玻璃播放条（支持一镜展开），并补齐切歌封面/标题淡入淡出与 Rail 物理弹簧对齐。
  - 「我的」页将账号与酷狗签到融合为单张头部资料卡，平板横屏双栏排布；本地页手机端收紧首屏高度，平板横屏概览卡与 2×2 快捷入口左右并排。

#### 玻璃光学统一、MD3 彻底隔离与绘制修复
- **统一玻璃光学与磨砂质感**：新增共享 `hyacineGlassRimAndDepth()` 边缘渐变高光与顶部斜向高光层，开启 MiuiX `glassPanel(..., shading = true)`，拉回 `translucentHyperGlass()` 模糊与不透明度，统一底栏、迷你播放条、下拉菜单、弹窗、播放页菜单以及 `Harmony OS Style` 预设的磨砂密度与层次感。
- **Material 3 Expressive 彻底隔离**：在核心玻璃原语、下拉菜单、播放页菜单、弹窗、我的页卡片及分段选项卡最外层优先拦截 `AppUiStyle.MATERIAL`，彻底剥离 MiuiX 玻璃残留，统一使用 M3 tonal 色阶与 `secondaryContainer` 指示器。
- **修复背景错误绘制方框**：修复 `miuixHyperGlassSurface`、`drawLiquidGlassBackdrop`、`drawAppGlassBackdrop`、`drawAppGlassPlainBackdrop`、`AuraCapsuleGlassFloatingToolbar` 与 `PlayerMenuMaterial` 等组件的阴影裁切与重复内阴影问题。
- **修复退出播放页底栏闪透明**：保持交叉淡出窗口内 `graphicsLayer` 常驻挂载，避免 RenderNode 重建导致底部播放条短暂变透明。

#### HyperLight 参数导入全面修复
- 支持真实 HyperLight 导出的 **`items: [{"key", "type", "value"}]` 数组格式**，自动剥离 UTF-8 BOM、递归解析多层嵌套 JSON、兼容 camelCase/简短键名（含 `global_blur_radius`）与 `{"value": ...}` 包装值，并自动从 `appName` + `module` 生成预设名。
- 导入入口提到「高级参数模式」外层，粘贴 JSON 即自动解析预览，读文件失败会明确提示原因，应用后直接作用于当前正在编辑的材质。

#### 歌词来源、歌单排序与无用入口清理
- **歌词来源整理**：移除「歌词库」功能与设置项；为酷我新增移动端 `search.kuwo.cn/r.s` 搜索兜底；统一来源顺序与命名为 `Auto` / `Local`（仅本地歌曲显示，读取内嵌或同目录 `.ttml` / `.yrc` / `.lrc`）/ `KuGou` / `KuWo` / `LrcLib`，修复本地歌曲手动指定在线来源时被本地歌词抢先拦截的问题。
- **歌单非默认排序修复**：改用 `Locale.CHINA` 主强度拼音排序，空字段与零值统一置底，持久化各歌单倒序状态；云端歌单过滤掉无效的本地排序项。
- **清理无用入口**：移除无用的「已下载」快捷入口与页面路由，在线播放歌曲继续通过持久化音频缓存节约流量。

### English

#### Dual-Theme Tablet Two-Pane Architecture & Unified Motion
- **New `HyacineSplitScaffold` dual-theme base**:
  - **HyperOS (MiuiX)**: Borderless MiuiX surface hierarchy, `VerticalDivider` (`MiuixTheme.colorScheme.dividerLine`), and `folmeSpring` physics.
  - **Material 3 (Expressive)**: M3 `surfaceContainer` tonal hierarchy, `secondaryContainer` active pills, and `m3ExpressiveSpatialSpring` / `m3ExpressiveEffectsSpring`.
- **Four unified two-pane animations**: staggered coordinated entrance, tactile left-pane press/selection transition, smooth peer crossfade, and in-pane horizontal push/pop stack navigation.
- **Full tablet landscape coverage (`>= 840dp`)**:
  - **Settings**: All **11/11 top-level categories** inlined in the right pane, plus **13 deep sub-routes** pushed inside the right-pane back stack with back button and predictive back support.
  - **Playlist, Album & Artist Details**: Migrated to `HyacineSplitScaffold` with pinned hero cards and independently scrolling content panes over full-bleed artwork backdrops.
- **Dual-device shell & layout tokens**: Standardized margins (`16/24/28dp`), grid columns (`2/3/4`), song columns (`1/1/2`), and card widths (`144/160/168dp`); replaced the cramped tablet vertical lyric rail with a clean single-column rail + bottom-centered `540dp` glass mini player with track-change crossfade and spring-aligned rail indicators.

#### Unified Glass Optics, Complete MD3 Isolation & Box Fixes
- **Optical glass unification**: Added shared `hyacineGlassRimAndDepth()` rim highlight and top specular sheen, enabled `glassPanel(..., shading = true)`, restored `translucentHyperGlass()` multipliers, and aligned frosted density across bars, mini player, dropdowns, dialogs, and player menus.
- **Strict Material 3 Expressive isolation**: Intercepted `AppUiStyle.MATERIAL` first in core glass primitives, menus, dialogs, My Page cards, and header tabs to eliminate MiuiX glass leakage.
- **Fixed rectangular box artifacts & exit flash**: Hoisted shadows and added missing `.clip(shape)` calls across core glass modifiers; kept `graphicsLayer` mounted during player-collapse crossfades to eliminate mini-bar transparency flashes.

#### HyperLight Importer Fix
- Added support for the real HyperLight `items: [{"key", "type", "value"}]` JSON array export format, UTF-8 BOM stripping, nested wrappers, camelCase/short keys (`global_blur_radius`), and `{"value": ...}` unwrapping.
- Surfaced the import entry outside Advanced Parameters with auto-preview on paste, explicit file-read error messages, and application to the currently active style.

#### Lyric Sources, Playlist Sorting & Cleanup
- Removed the Lyric Library UI/wiring; added KuWo mobile search fallback (`https://search.kuwo.cn/r.s`); standardized source order and labels to `Auto` / `Local` (local songs only) / `KuGou` / `KuWo` / `LrcLib`, and ensured manual online sources override local lyrics until miss.
- Fixed playlist non-default sorting (`Locale.CHINA` `PRIMARY` collation, blank/zero last, persisted reverse order, cloud-only sort list) and removed the unused Downloads entry while preserving streamed audio caching.

---

## v1.0.6.2 (2026-12-30)

### 中文

#### 内置字体与字重修复
- **内置三套字体**：直接将 `MiSansVF.ttf`、`NotoSansSC-VF.ttf` 以及 `HarmonyOS Sans SC`（Thin / Light / Regular / Medium / Bold / Black 六档字重）打包进 APK，切换字体即点即用，不再联网下载。
- **修复字重重复叠加**：为可变字体与多字重静态字体构建独立 `FontFamily` 后，不再叠加第二次 `TextStyle.fontWeight` 偏移；歌词画布也同步按目标字重加载精确的内置字体实例。

#### 播放页精简与 Coverflow 三页切换重做（方案 C）
- **精简封面与界面主题**：封面主题仅保留「**方形**」与「**Coverflow**」（自动迁移旧平铺/黑胶）；界面主题移除「**颜色**」「**全屏**」「**One**」（保留流光、流光模糊、模糊、Material，并移除全屏专属玻璃开关）；同时清理了雪雨特效、切歌封面动画、3D 视差、歌词背景主题、实验性空间封面/歌词、ColorOS 锁屏歌词等冗余选项。
- **Coverflow 全屏统一三页切换**：播放页任意区域（除进度条外）左右滑动均可丝滑切换「播放列表 | Coverflow | 歌词」，舞台随手指同步横向位移并轻景深缩放，消除切页时的方形封面穿帮重影。
- **Coverflow 长按切歌动效**：支持直接点击左右副封面切歌，或**按住封面约 240ms** 进入切歌模式（伴随轻压反馈、触感震动、封面抬起高光描边、副封面展开变清晰及「拖动切歌」轻提示），随后左右拖动即可快速浏览切歌。

#### 稳定性修复
- 修复偶发打开闪退问题：`AuraViewModel` 初始化时异步监听酷狗登录态在部分设备上早于字段委托初始化执行，导致 `NullPointerException`。

#### 全局设置项精简
- 清理了主题页重复项、导航栏多余版本/图标样式开关、一镜展开细碎开关、搜索页外观微调与冗余开关、侧边栏圆角模糊滑块、横幅玻璃参数子面板、酷狗本地服务占位项以及 USB 音量条偏移微调项，并同步更新设置搜索索引。

### English

#### Bundled Fonts & Font Weight Fix
- **Bundled 3 font families in the APK**: `MiSansVF.ttf`, `NotoSansSC-VF.ttf`, and 6 static weights of `HarmonyOS Sans SC` (Thin to Black) are now packaged directly in `assets/fonts/` for instant offline switching.
- **Fixed double-shifted font weights**: Avoids applying a second `TextStyle.fontWeight` offset when a bundled `FontFamily` already carries the adjusted weight, and updates `PlayerLyricView` to resolve exact variable/static weights directly from assets.

#### Now Playing Cleanup & Coverflow Option C Swipe Overhaul
- **Streamlined cover & player themes**: Kept only **Square** and **Coverflow** cover themes (migrating legacy Tiled/Vinyl to Square), removed **Color**, **Fullscreen**, and **One** player themes (keeping Aurora, Aurora Blur, Blur, and Material, plus removing the Fullscreen-only glass toggle), and cleaned out weather effects, cover switch animations, 3D parallax, lyric background themes, experimental spatial cover/lyrics, and ColorOS lockscreen lyrics options.
- **Unified full-screen 3-page swipe in Coverflow**: Swiping horizontally anywhere on the player (outside the seekbar) smoothly transitions across Playlist | Coverflow | Lyrics with synchronized stage parallax and depth scaling, eliminating Square-cover ghosting mid-swipe.
- **Hold-to-scrub Coverflow animation**: Tap adjacent side covers to switch tracks, or **press and hold a cover for ~240ms** to enter scrub mode (tactile press, haptic tick, center card lift & luminous rim, fanned-out sharper side covers, and a subtle drag hint), then drag left/right to scrub songs smoothly.

#### Stability Fix
- Fixed an intermittent cold-start crash (`NullPointerException` when Kugou session decryption finished before `AuraViewModel` finished initializing its state delegates).

#### Settings Cleanup
- Removed duplicate theme toggles, unused icon/glass-version switches, minor seamless-animation toggles, search appearance sliders, sidebar geometry/blur sliders, banner glass micro-sliders, the placeholder Kugou local-service row, and USB volume HUD offset sliders; synced Settings Search accordingly.

---

## v1.0.6.1 (2026-12-30)

### 中文

#### 全局字重调整
- 设置 → 外观 → 显示与缩放新增「**全局字重**」滑块（`-100` 纤细 到 `+200` 特粗，步进 `50`），提供标题与正文实时预览，并接入设置搜索。
- 同步作用于全界面（含 MiuiX / Material 3 / 可变字体）与歌词画布。

#### 「我的」页快捷入口重做
- 移除快捷入口混用的一镜触发器，全部按钮统一使用一致的按压缩放反馈与柔和微缩放转场。
- 右上角「自定义」改为清爽的圆形编辑图标（`Edit`），长按任意快捷入口同样可打开。
- 全新自定义面板（双风格适配 HyperOS 毛玻璃 / Material 3）：顶部 **5 槽所见即所得预览**（支持点选互换顺序、左右微调、一键移除），下方 **4 列视觉图标网格**（13 个常用入口一屏铺开，支持补入空位与已满一键替换），并支持一键恢复默认。

#### 云端歌单极速加载
- **点击即拉 + 列表先出**：点击歌单当帧立刻发起请求，不再等待页面转场或元数据补全；列表先秒出，缺失封面/时长/标题的条目改为后台并发静默补齐，且不再在列表阶段阻塞查 `lyricRef`。
- **200 首大页与后台自动静默预拉**：歌单单页容量从 `50` 提升至 `200`，多数歌单一次请求直接拉完；超过 200 首的大歌单首屏秒出后，后台以 2 路并发静默补拉剩余曲目，告别「一批一批转圈」。
- **本地磁盘快照 SWR 秒开**：复用 `cloud-metadata` 缓存轻量曲目快照，再进常听歌单 / 「我喜欢」实现秒开，后台静默校验更新；下拉刷新强制走最新网络。
- **细节修复**：缓存已命中的有效歌单 ID 避免重复试探；修复多页云端歌单与「我喜欢」的顺序错乱问题（维护原始页序后统一合并倒序，新增 `prefetching` 锁防止自动补拉与后台预取并发抢页，区分自有歌单 `200` / 公开歌单 `100` 页大小并按显式 `nextPage` 递增，快照缓存键升级至 `v2` 自动忽略旧乱序快照）。

#### 歌单页搜索收起与动效
- 将歌单页常驻顶部的大搜索框收起到右上角圆形搜索图标（紧邻更多菜单），释放封面与标题展示空间。
- 点击搜索图标后从右上角弹簧缩放并纵向展开搜索框、自动聚焦弹起键盘（兼容 HyperOS 毛玻璃与 Material 3）；点取消或返回键平滑收回并收起键盘。

### English

#### Global Font Weight Adjustment
- Added a **Global Font Weight** slider (`-100` to `+200`, step `50`) under Appearance settings with live title/body preview; indexed in Settings Search.
- Applied uniformly across MiuiX, Material 3, variable fonts, and `PlayerLyricView`.

#### Redesigned Shortcuts on My Page
- Removed the mixed one-mirror trigger so every shortcut shares the same tactile press feedback and gentle zoom page transition.
- Replaced the "Customize" text pill with a compact circular edit icon (`Edit`); long-pressing any shortcut also opens the sheet.
- Redesigned the customize sheet (HyperOS glass & Material 3): a **WYSIWYG 5-slot preview strip** (tap two slots to swap, nudge left/right, remove badge) paired with a **4-column icon grid** covering 13 targets (fill empty slots or replace a selected slot in one tap), plus one-tap reset to defaults.

#### Instant Cloud Playlist Loading
- **Launch on tap + render first**: Starts fetching on the tap frame and renders tracks immediately without blocking on `lyricRef` or serial metadata calls; missing artwork/duration/titles enrich concurrently in the background.
- **200-song pages + silent background prefetch**: Raised page size from `50` to `200` and silently prefetches remaining pages (2-way concurrent waves) so large playlists finish loading without manual paging pauses.
- **SWR disk snapshot cache**: Persists lightweight track snapshots under `cloud-metadata` for instant repeat opens with silent background revalidation; pull-to-refresh always fetches fresh data.
- **Fixes**: Caches the resolved playlist ID to skip redundant probing, and fixes multi-page song ordering across "Liked Songs" (`specialType == 5`) and regular cloud playlists (maintains canonical raw page order before global reversal, adds a `prefetching` guard preventing UI auto-load from racing background prefetch, uses explicit `nextPage` with `200` own / `100` public page sizes, and bumps the SWR snapshot cache prefix to `v2` so legacy scrambled snapshots are discarded automatically).

#### Collapsible Playlist Search Bar
- Collapsed the persistent header search bar on the playlist page into a circular search icon in the top-right action bar (beside the `...` menu), freeing hero cover space.
- Tapping it unfolds the search bar from the top-right with a spring scale/fade/expand animation and auto-focuses the input (supporting both HyperOS glass and Material 3); cancel or back smoothly collapses it and hides the keyboard.

---

## v1.0.6 (2026-12-30)

### 中文

#### 歌词页动效与防重叠优化
- 修复 `singing.layout` 行间距未跟随 `lineSpacingScale` 导致的错位重叠，新增可视区域单调防碰撞约束（保留当前演唱行锚点与缩放留白）。
- 将涟漪错峰步长收敛至 26ms（上限 180ms）并放宽离屏预对齐边距，减少快速切句时的追尾与突然跳入。
- 正常播放默认跟随 120Hz 帧率，帧间隔 `dt` 改用 `System.nanoTime()` 消除毫秒级抖动。
- 严格裁剪歌词视口边界并保留上下边缘柔化渐隐（拆分顶部与底部窄带 `DST_IN` 遮罩），杜绝歌词溢出全屏。

#### 全局自定义字体（含歌词）
- 设置 → 外观 → 显示与缩放新增「**全局字体**」切换：支持 **跟随系统**、**MiSans**、**HarmonyOS Sans**、**Noto Sans CN**。
- 系统已内置对应字体时直接秒读零下载；未内置字体支持点击下载并本地永久缓存（含文件头与 `Typeface` 校验），实时预览。
- 统一打通 MiuiX、Material 3 与 `PlayerLyricView` 歌词画布字体。

#### 平板全宽选项卡与播放页体验升级
- 平板下 `SoftGlassHeaderTabs`、`MaterialExpressiveSegmentedTabs`、`CloudLibraryTabsCard`、搜索筛选条与酷狗歌单筛选条统一均匀铺满可用宽度；移除平板上 `860dp` 的内容宽度封顶。
- 优化播放页选项菜单的毛玻璃通透度、模糊与高光描边，提升底色不透明度确保可读性，平板上收口弹窗最大宽度为 `540dp`。
- 恢复播放页音质胶囊的下拉选择菜单，点击即可刷新并切换云端音质。
- 加强平板横/竖屏播放页封面比例与控制栏居中布局。

#### 冷启动、动画重构与设置精简
- 移除设置页、搜索索引、路由与播放页菜单中的「**音效**」入口（保留无损与 USB DAC 独占输出）。
- 将 Keystore 登录态解密、USB 监听注册、搜索历史读取与内容监听移出主线程首帧，显著改善冷启动卡顿。
- 移除主标签切换时的全屏 `RenderEffect` 离屏模糊，改用纯 GPU 硬件位移/缩放/淡入淡出。
- 采用保守稳妥的 AC 分层动效重构：大卡片保留一镜展开，设置与二级页统一走柔和微缩放；所有入场动画等待首帧布局完成再点火，消除冷启动吞帧与“傻快”；全局弹簧统一调至柔和微阻尼（`0.92 / 280–300`），移除人为放大过冲与剧烈 3D 倾斜。

---

### English

#### Lyrics Motion & Overlap Fixes
- Fixed `singing.layout` ignoring `lineSpacingScale` and added a monotonic anti-overlap pass preserving the anchored active row and scaled glyph clearance.
- Tightened ripple stagger to 26ms (capped at 180ms) and widened the offscreen snap margin for smoother transitions.
- Unlocked native 120Hz lyric playback with `System.nanoTime()` frame deltas to eliminate millisecond jitter.
- Enforced strict lyric viewport clipping with split top/bottom `DST_IN` edge fade strips so lyrics never bleed outside their container.

#### Global Custom Fonts (Including Lyrics)
- Added **Global Font** picker in Appearance settings: **System**, **MiSans**, **HarmonyOS Sans**, and **Noto Sans CN**.
- Uses built-in system font files instantly when present, or downloads and validates fonts to local cache on demand with live preview.
- Applied uniformly across MiuiX, Material 3, and `PlayerLyricView`.

#### Tablet Full-Width Tabs & Player Polish
- Made segmented tabs, cloud library tabs, search filters, and Kugou playlist filters span evenly across the full tablet width; removed the `860dp` max-width cap on tablets.
- Refined the player options sheet frosted glass blur, specular rim, and higher opacity for crisp readability, capping sheet width at `540dp` on tablets.
- Restored the interactive audio quality dropdown on the player screen pill.
- Improved tablet portrait/landscape player cover sizing and control column proportions.

#### Cold Start, Animation Refactor & Cleanup
- Removed the Sound Effects entry from Settings, search index, routes, and player sheet while preserving lossless and USB DAC Exclusive Mode.
- Moved Keystore session decryption, USB monitor registration, search history loading, and observers off the cold-start main thread.
- Replaced full-screen `RenderEffect` blur during main tab switches with pure GPU transforms.
- Conservative AC animation refactor: big cards keep one-mirror transitions while Settings/subpages use gentle GPU zoom; frame-synced ignition prevents cold-start stutter; unified near-critical spring tuning (`0.92 / 280–300`) removes artificial overshoot and harsh 3D tilt.

---

## v1.0.5 (2026-12-30)

### 中文

#### 歌词页无损性能优化
- **零分配缓存键**：将 `PlayerLyricView` 模糊蒙版与静态行缓存、`LyricMaskBlend` 全部从 `String` 键改为 `Int` / `Long` 原始键，消除 `onDraw` 逐帧字符串分配。
- **GPU 行纹理缓存扩展到普通播放与滚动**：非当前逐字演唱行（以及非空间/非自定义主题行）直接走离屏位图贴图，保留当前演唱行全部逐字光晕与抬升动效，不降低任何画质。
- **边缘渐隐遮罩拆分**：将原本全屏 `DST_IN` `LinearGradient` 遮罩拆分为顶部与底部两条窄带绘制，大幅减少片元过绘。
- **自适应 120Hz 滚动与并发限流**：歌词页拖动、惯性滚动与滚轮平滑期间自动提升到 120Hz，静止回落 60Hz；景深模糊蒙版后台并发限制为 2 线程，避免快速甩动时抢占渲染线程。
- **重组隔离**：将 `AndroidView(PlayerLyricView)` 独立为 `PlayerLyricAndroidView`，避免播放进度读取触发外层播放页重组，移除 `update` 中无条件的 `requestRedraw()`。

#### 代码审查采纳：更新链路、安全与稳定性加固
- **应用内更新修复与 SHA-256 校验**：改用 GitHub Releases API 检查最新版本并直接展示 Release body 更新日志（修复原 `update.json` 404）；新增 **SHA-256** 完整性校验（校验失败自动移除并提示重下）；将第二通道改为可用的「**国内镜像加速**」；修正下载文件名与 `User-Agent` 为 `HyacinePlayer`。
- **网络安全收紧**：新增 `network_security_config.xml` 替换全局 `usesCleartextTraffic="true"`，仅放行本地回环与必要音乐 CDN 的兼容请求；为 `DownloadCompletedReceiver` 添加 `SEND_DOWNLOAD_COMPLETED_INTENTS` 系统权限校验。
- **下载 Referer 修复与封面降采样**：移除下载请求中残留的网易云 Referer，统一复用 `CloudHttpClient.headersForMediaUrl`；将下载失败重试改为指数退避并修复文件名 UTF-16 截断；实现 `CloudImageUrl.resizeForTarget` 酷狗封面真实尺寸降采样（`240` / `400`）。
- **原生 USB 越界防御与服务生命周期**：修复 `usb-audio-output.cpp` 中 `nativeUsbAudioWriteRaw` 的 `memcpy` 越界与 `size_t` 溢出检查；隔离 `PlaybackService.onDestroy` 释放异常；空队列点击小组件按钮时直接拉起应用。
- **文档与过期资产清理**：更新 `NOTICE.md` / `assets/NOTICE` / `README.md` / `README_en.md` 至 `1.0.5`，移除已删除依赖对应的 3 份过期许可证文本，更新 `.github/ISSUE_TEMPLATE/config.yml` 和 `.gitignore`。

#### 安装包说明
- 面向 Android 13+（`arm64-v8a`），独立包名 `btm.m.hyacineplayer`。
- 从 `v1.0.5` 起启用**固定正式签名密钥**（本地构建与 GitHub Actions 共用同一套密钥），后续版本可直接覆盖升级不丢数据；从更早的 `v1.0.0–v1.0.3` 云端临时自签名包升级时，需先卸载旧版并安装一次 `v1.0.5`。

---

### English

#### Lossless Lyrics Page Performance Optimization
- **Zero-allocation cache keys**: Switched `PlayerLyricView` depth-mask / static-row caches and `LyricMaskBlend` from `String` keys to primitive `Int` / `Long` keys to eliminate per-frame allocations inside `onDraw`.
- **Extended GPU row texture cache**: Enabled `staticRowBitmap` blitting during normal playback and scrolling for non-active rows while keeping live word-by-word glow and lift intact.
- **Top/bottom edge mask strips**: Replaced the full-screen `DST_IN` `LinearGradient` pass with top and bottom feather strips only, cutting fragment overdraw.
- **Adaptive 120Hz scrolling & bounded mask workers**: Steps up to 120Hz while dragging/flinging/wheel-scrolling and drops back to 60Hz at rest; limits background depth-mask workers to 2 threads.
- **Isolated Compose updates**: Extracted `PlayerLyricAndroidView` so `model.position` reads don't recompose `FullPlayerChromeAndLyricsLayer`, and removed the unconditional `requestRedraw()` inside `AndroidView.update`.

#### Security, Updater & Hardening (from Code Review)
- **Working in-app updater + SHA-256 verification**: Switched `AppUpdateManager` from the missing `update.json` to the GitHub Releases API (reading release notes directly), added **SHA-256** verification on downloaded APKs, replaced the placeholder second channel with a real China mirror channel, and updated APK filename and `User-Agent` to `HyacinePlayer`.
- **Tighter network & receiver security**: Replaced global `usesCleartextTraffic="true"` with `network_security_config.xml` (only allowing loopback and necessary music CDN domains), and protected `DownloadCompletedReceiver` with `android.permission.SEND_DOWNLOAD_COMPLETED_INTENTS`.
- **Downloads & cover downsampling**: Replaced the stale NetEase Referer in `MusicDownloads` with shared `CloudHttpClient.headersForMediaUrl`, switched retries to exponential backoff, added surrogate-safe filename truncation, and implemented Kugou cover downsizing (`240` / `400`) in `CloudImageUrl.resizeForTarget`.
- **Native USB & service hardening**: Fixed `memcpy` bounds and `size_t` overflow guards in `usb-audio-output.cpp`, isolated `PlaybackService.onDestroy` release calls, and launched `MainActivity` when tapping a widget button on an empty queue.
- **Docs & cleanup**: Updated `NOTICE.md`, `assets/NOTICE`, `README.md`, `README_en.md` to `1.0.5`, removed 3 obsolete license files, and updated issue template links and `.gitignore`.

#### Package & Signing
- Targets Android 13+ (`arm64-v8a`), package name `btm.m.hyacineplayer`.
- Starting with `v1.0.5`, official releases use a **fixed release signing key** (shared between local builds and GitHub Actions) so future upgrades install in-place without losing data. When upgrading from an earlier `v1.0.0–v1.0.3` temporary CI self-signed build, uninstall the old app once before installing `v1.0.5`.

---

## v1.0.3 (2026-12-30)

### 中文

#### 全局选项卡与玻璃弹窗背景方框彻底修复
- 将 `GlassDropdownMenu`（Material 3 与 HyperOS 双风格）的 `graphicsLayer` 缩放与透明度层外提到包含阴影留白的外层 `Box`，避免 Android HWUI 把阴影和模糊层裁切成矩形方框。
- 为 `SoftGlassMaterial`、`MochiGlassMaterial`（Liquid Glass）、`AliveFusion` 单表面及 `GlassMenuMaterial`（含 HyperGlass 与纯色分支）统一补齐硬件圆角 `.clip(shape)` 并柔化阴影参数；修正 `SoftGlassHeaderTabs` 中 `.clip(shape)` 位置错误，避免重复叠加阴影。

#### 酷狗首页顺序调整、卡片宽度统一与体验优化
- 默认将「**我的歌单**」调整到「**每日推荐**」下方（从 `v1.0.2` 升级且未自定义排序时自动迁移）。
- 全终端统一卡片尺寸与行间距（手机标准卡 `132.dp` / 精选卡 `178.dp`，平板标准卡 `144.dp` / 精选卡 `196.dp`，统一 `12.dp` 间距与 `16.dp` 圆角），包括每日推荐、我的歌单、新歌速递、推荐歌单、随手播放、今日精选与排行榜。
- 顶部新增快捷操作胶囊条（每日推荐 / 私人漫游 / 猜你喜欢 / 排行榜）。
- 「我的歌单」在同时存在自建与收藏歌单时展示 **全部 / 自建 / 收藏** 筛选；「我喜欢的音乐」卡片右侧播放按钮支持独立一键播放，与打开歌单互不干扰。

#### 播放页细节打磨
- 播放进度时间在 HyperOS 与 Material 3 双模式下均启用等宽数字（`tnum`），避免走时左右抖动。
- HyperOS 模式下为音质与本地音频格式信息补充居中圆角胶囊底色并预留两侧安全边距，避免窄屏与时间文字碰撞。
- HyperOS 底栏歌词与队列按钮开启时补充圆形激活底色，收藏红心使用暖红高亮；上一首 / 播放暂停 / 下一首补齐轻震动反馈。
- `playerHorizontalPageGesture` 避开 Coverflow / 平铺封面舞台，避免手势冲突；`playerSurfaceClick` 按压反馈改用强调加减速曲线。

#### 上一首 / 下一首图标统一重绘
- 重绘 `ic_player_previous`（`|<`）与 `ic_player_next`（`>|`）矢量图标，采用与播放/暂停键一致的圆润饱满造型，严格水平镜像且上下对称。

#### 安装包说明
- 面向 Android 13+（`arm64-v8a`），独立包名 `btm.m.hyacineplayer`。
- 本安装包由 GitHub Actions 云端**自签名**构建；如从旧版云端自签名包覆盖安装遇到签名冲突，请先卸载旧版再安装。

---

### English

#### Global Dropdown & Glass Surface Box Fix
- Moved `graphicsLayer` scale/alpha in `GlassDropdownMenu` (both Material 3 and HyperOS) onto the outer `Box` wrapping the shadow padding so Android HWUI no longer clips shadows and blurs into a rectangular box.
- Added hardware-outline `.clip(shape)` across `SoftGlassMaterial`, `MochiGlassMaterial`, `AliveFusion`, and `GlassMenuMaterial` (including HyperGlass and solid branches) with softer shadows; fixed `.clip(shape)` ordering and prevented duplicate shadows in `SoftGlassHeaderTabs`.

#### Kugou Home Reorder, Unified Widths & UX Polish
- Moved **My Playlists** directly below **Daily Recommend** by default (with automatic migration for untouched `v1.0.2` layouts).
- Unified responsive card widths, `12.dp` spacing, and `16.dp` corners across phone and tablet (standard cards `132.dp`/`144.dp`, featured cards `178.dp`/`196.dp`) across all rows.
- Added a top quick-action pill strip (Daily Recommend / Personal Roaming / Guess You Like / Charts).
- Added **All / Created / Collected** filter chips in **My Playlists** when both exist, and made the play button on the **Liked Songs** card independently clickable.

#### Player Polish
- Enabled tabular numbers (`tnum`) on progress timestamps in both HyperOS and Material 3 to eliminate horizontal jitter.
- Added centered pill badges for HyperOS audio quality / local format text with safe horizontal margins, active-state circular halos on Lyrics/Queue buttons, warm red tint on active Favorite, and haptic feedback on transport controls.
- Guarded `playerHorizontalPageGesture` against `coverflowActive` conflicts and switched `playerSurfaceClick` feedback to emphasized curves.

#### Unified `|<` / `>|` Transport Icons
- Redrew `ic_player_previous` (`|<`) and `ic_player_next` (`>|`) as clean, soft-rounded mirrored icons matching the play/pause visual language.

#### Package & Signing
- Targets Android 13+ (`arm64-v8a`), package name `btm.m.hyacineplayer`.
- Built and **self-signed** by GitHub Actions. If you encounter a signature mismatch when upgrading from a previous CI self-signed build, uninstall the old app first and reinstall.

---

## v1.0.2 (2026-12-30)

### 中文

#### 全局选项卡与玻璃弹窗绘制修复
- 修复全局下拉菜单、材质选择框等圆角浮层背后出现矩形绘制方框的问题：将投影从 Kyant `drawBackdrop` 的矩形离屏层外提为硬件圆角 `materialSurfaceShadow`，并将内部高亮与菜单项内容按圆角裁切。
- 修复 `Alive` 单表面渲染的阴影方框与材质越界绘制，补齐 `GlassMenuMaterial` 中丢失的 `Modifier` 链路，并收紧下拉弹窗淡入淡出节奏。

#### 平板动效与歌词居中
- 平板 / 横屏播放页的**当前高亮歌词改为上下居中**，同步平衡上下边缘渐隐（各约 14%），竖屏保持原有排版不变。
- 调校平板端动效参数：侧边导航滑块与竖排歌词切句改用更跟手的非线性弹簧，为侧栏迷你胶囊和圆形按钮补上按压缩放反馈；非一镜子页与播放器展开在平板大屏上使用更克制舒适的缩放和位移幅度。

#### 酷狗首页新增「我的歌单」
- 酷狗首页新增**我的歌单**分区（默认置于顶部，支持在首页排序中自由调整或隐藏）：
  - 登录后突出展示**我喜欢的音乐**大卡片（显示曲目数与红心同步状态，点击支持一镜展开）。
  - 下方横向展示全部自建歌单与收藏歌单，清晰标注来源与曲目数，平板端支持延伸到悬浮侧栏下方。

#### 本地页面优化
- 本地曲库概览卡升级为 **2×2 专辑封面拼图**，统计栏补充曲库总时长；有已下载歌曲时展示可点击的「已下载 X 首 ›」胶囊直达下载列表。
- 「全部歌曲」标题栏新增行内快捷工具：一键**定位当前播放**、展开**本地快速筛选**（按歌名 / 歌手 / 专辑实时过滤）、行内**排序下拉切换**，筛选与排序全程对齐快速索引条与封面预取。

#### 安装包说明
- 面向 Android 13+（`arm64-v8a`），独立包名 `btm.m.hyacineplayer`。
- 本安装包由 GitHub Actions 云端**自签名**构建；如从旧版云端自签名包覆盖安装遇到签名冲突，请先卸载旧版再安装。

---

### English

#### Global Dropdown & Glass Surface Box Fix
- Fixed the rectangular box rendered behind rounded dropdown menus and option popups app-wide by hoisting shadows out of Kyant `drawBackdrop`'s rectangular save-layer into hardware-rounded `materialSurfaceShadow` and clipping touch highlights and menu contents to the rounded shape.
- Fixed `Alive` single-surface shadow/material clipping, fixed the dropped `Modifier` chain in `GlassMenuMaterial`, and tightened dropdown popup fade-in/out curves.

#### Tablet Motion & Centered Lyrics
- **Vertically centered active lyrics** on tablet/landscape layouts with balanced top and bottom edge fades (~14% each), keeping portrait layout unchanged.
- Tuned tablet motion: livelier nonlinear springs for `LeftNavRail` tab indicator and vertical lyric line changes, draw-phase press feedback on rail mini capsule and circle buttons, and calibrated scale/glide amplitudes for wide screens.

#### Kugou Home "My Playlists" Section
- Added a **My Playlists** section to the Kugou home screen (placed at the top by default and reorderable/hideable in home section settings):
  - Features a prominent **Liked Songs** hero card when logged in with track count and seamless expansion.
  - Displays all created and collected playlists in a horizontal strip with clear source labels and track counts (bleeding neatly under the tablet rail).

#### Local Library Optimization
- Upgraded the Local overview hero card with a **2×2 album artwork collage**, total library duration, and a clickable **Downloaded** count pill jumping straight to the downloads list.
- Added inline quick actions to the **All Songs** header: **locate currently playing track**, **inline quick filter** (title / artist / album), and an **inline sort dropdown**, keeping fast scroller and thumbnail prefetching aligned.

#### Package & Signing
- Targets Android 13+ (`arm64-v8a`), package name `btm.m.hyacineplayer`.
- Built and **self-signed** by GitHub Actions. If you encounter a signature mismatch when upgrading from a previous CI self-signed build, uninstall the old app first and reinstall.

---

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
- Starting with `v1.0.5`, official releases use a **fixed release signing key** (shared between local builds and GitHub Actions) so future upgrades install in-place without losing data. When upgrading from an earlier `v1.0.0–v1.0.3` temporary CI self-signed build, uninstall the old app once before installing `v1.0.5`.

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
