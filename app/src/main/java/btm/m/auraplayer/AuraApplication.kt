package btm.m.auraplayer

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import btm.m.auraplayer.data.*
import btm.m.auraplayer.ui.I18n
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath

/**
 * 通知栏自定义按钮与播放界面之间的轻量桥，由 AuraViewModel 存活期间注册：
 * 收藏、播放模式（含心动/漫游等模式）都走与播放界面完全一致的逻辑和状态。
 */
interface NotificationControlsBridge {
    fun isFavorite(song: Song): Boolean
    fun toggleFavorite(song: Song)

    /** 与播放界面底部按钮同一口径：0 列表循环 / 1 随机 / 2 单曲 / 3 心动模式 / 4 漫游模式。 */
    fun playbackMode(): Int
    fun cyclePlaybackMode()
}

class AuraApplication : Application(), SingletonImageLoader.Factory {
    internal val localArtworkThumbnailCache by lazy {
        DiskCache.Builder()
            .directory(noBackupFilesDir.resolve(LocalArtworkThumbnail.CACHE_DIRECTORY).toOkioPath())
            .maxSizeBytes(128L * 1024 * 1024)
            .build()
    }
    lateinit var nowPlaying: btm.m.auraplayer.playback.NowPlayingSettings; private set
    lateinit var rearScreen: btm.m.auraplayer.rear.RearScreenSettings; private set
    lateinit var llmTranslation: btm.m.auraplayer.lyrics.LlmTranslationSettings; private set
    lateinit var rearPrivilege: btm.m.auraplayer.rear.RearScreenPrivilegeManager; private set
    lateinit var effects: btm.m.auraplayer.audio.EffectsStore; private set
    lateinit var auraSing: btm.m.auraplayer.sing.AuraSingEngine; private set
    lateinit var auraMix: btm.m.auraplayer.auramix.AuraMixSettings; private set
    lateinit var settings: AuraSettings; private set
    lateinit var cutoutRing: CutoutRingSettings; private set
    lateinit var desktopWidget: DesktopWidgetSettings; private set
    lateinit var cutoutRingController: btm.m.auraplayer.ui.CutoutRingOverlayController; private set
    lateinit var lyricLibrary: btm.m.auraplayer.lyrics.LyricLibraryStore; private set
    lateinit var lyricsRepository: btm.m.auraplayer.lyrics.LyricsRepository; private set
    lateinit var floatingLyrics: FloatingLyricsSettings; private set
    lateinit var floatingLyricsController: btm.m.auraplayer.ui.FloatingLyricsOverlayController; private set
    lateinit var hyperIslandLyrics: HyperIslandLyricsSettings; private set
    lateinit var lyriconProviderController: btm.m.auraplayer.playback.LyriconProviderController; private set
    lateinit var hyperIslandLyricsController: btm.m.auraplayer.playback.HyperIslandLyricsController; private set
    internal lateinit var navigationMaterial: btm.m.auraplayer.ui.navigation.NavigationMaterialStore; private set
    internal lateinit var aliveMaterial: btm.m.auraplayer.ui.navigation.alive.AliveMaterialStore; private set
    lateinit var history: LibraryHistory; private set
    lateinit var lyricBookmarks: LyricBookmarkStore; private set
    lateinit var listeningProfileStore: ListeningProfileStore; private set
    lateinit var session: SecureSession; private set
    lateinit var kugou: KugouApi; private set
    @Volatile var kugouCookie: String = ""; private set
    @Volatile var kugouNickname: String = ""; private set
    @Volatile var kugouAvatar: String = ""; private set
    /**
     * 通知栏自定义按钮（收藏 / 播放模式）与界面状态之间的轻量桥：由 AuraViewModel 存活期间注册，
     * 这样在通知栏点按钮时也能走与页面完全一致的收藏/播放模式逻辑并同步界面状态。
     */
    @Volatile var notificationControlsBridge: NotificationControlsBridge? = null
    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 统一内存压力分级：内存吃紧清图片/翻译/空间封面内存缓存，UI 隐藏只保留可快速恢复的内存。
        runCatching { CacheGovernor.onTrimMemory(this, level) }
    }

    override fun onCreate() {
        super.onCreate()
        CrashLogStore.install(this)
        JankRecorder.install(this)
        settings = AuraSettings(this)
        navigationMaterial = btm.m.auraplayer.ui.navigation.NavigationMaterialStore(this)
        aliveMaterial = btm.m.auraplayer.ui.navigation.alive.AliveMaterialStore(this)
        nowPlaying = btm.m.auraplayer.playback.NowPlayingSettings(this)
        rearScreen = btm.m.auraplayer.rear.RearScreenSettings(this)
        llmTranslation = btm.m.auraplayer.lyrics.LlmTranslationSettings(this)
        rearPrivilege = btm.m.auraplayer.rear.RearScreenPrivilegeManager(this)
        effects = btm.m.auraplayer.audio.EffectsStore(this)
        effects.registerProcessUsbMonitor()
        auraSing = btm.m.auraplayer.sing.AuraSingEngine(this)
        auraMix = btm.m.auraplayer.auramix.AuraMixSettings(this)
        history = LibraryHistory(this)
        lyricBookmarks = LyricBookmarkStore(this)
        listeningProfileStore = ListeningProfileStore(this)
        session = SecureSession(this)
        getSharedPreferences("aura.cloud", MODE_PRIVATE).let { prefs ->
            kugouCookie = prefs.getString("kugouCookie", "").orEmpty()
            kugouNickname = prefs.getString("kugouNickname", "").orEmpty()
            kugouAvatar = prefs.getString("kugouAvatar", "").orEmpty()
        }
        kugou = KugouApi(this) { kugouCookie }
        I18n.initialize(this, settings.value.language)
        cutoutRing = CutoutRingSettings(this)
        desktopWidget = DesktopWidgetSettings(this)
        cutoutRingController = btm.m.auraplayer.ui.CutoutRingOverlayController(this, cutoutRing)
        lyricLibrary = btm.m.auraplayer.lyrics.LyricLibraryStore(this)
        lyricsRepository = btm.m.auraplayer.lyrics.LyricsRepository(
            context = this,
            llmConfigProvider = { llmTranslation.current },
            llmApiKeyProvider = { llmTranslation.apiKeyFor() },
            preferEmbeddedLyricsProvider = { nowPlaying.state.value.preferEmbeddedLyrics },
            lyricLibraryProvider = { lyricLibrary },
            preferLyricLibraryProvider = { nowPlaying.state.value.preferLyricLibrary },
        )
        floatingLyrics = FloatingLyricsSettings(this)
        floatingLyricsController = btm.m.auraplayer.ui.FloatingLyricsOverlayController(this, floatingLyrics)
        hyperIslandLyrics = HyperIslandLyricsSettings(this)
        lyriconProviderController = btm.m.auraplayer.playback.LyriconProviderController(this)
        hyperIslandLyricsController = btm.m.auraplayer.playback.HyperIslandLyricsController(this, hyperIslandLyrics)
        // 启动首帧后再做下载恢复、缓存治理与小组件刷新，把启动路径让给 Compose 首屏。
        startupScope.launch {
            delay(650L)
            withContext(Dispatchers.IO) {
                runCatching { CacheGovernor.resetCachesAfterUpdate(this@AuraApplication) }
                runCatching { CacheGovernor.runHousekeeping(this@AuraApplication) }
                runCatching { btm.m.auraplayer.download.MusicDownloads.resume(this@AuraApplication) }
            }
            if (btm.m.auraplayer.widget.WidgetUpdateCoordinator.hasActiveWidgets(this@AuraApplication)) {
                runCatching { btm.m.auraplayer.widget.WidgetUpdateCoordinator.requestUpdate(this@AuraApplication) }
            }
        }
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        cutoutRingController.onConfigurationChanged()
        floatingLyricsController.onConfigurationChanged()
        if (btm.m.auraplayer.widget.WidgetUpdateCoordinator.hasActiveWidgets(this)) {
            btm.m.auraplayer.widget.WidgetUpdateCoordinator.requestUpdate(this)
        }
    }
    override fun newImageLoader(context: Context): ImageLoader {
        // 封面加载预算：内存缓存限制在堆上限的 1/4（32~96MB），磁盘 128MB；
        // 解码/网络请求使用有界并发，避免列表快速滑动或 AOD 切歌时大量 Bitmap 同时解码造成 GC 抖动与发热。
        val memoryBudget = (Runtime.getRuntime().maxMemory() / 4L).coerceIn(32L * 1024 * 1024, 96L * 1024 * 1024)
        return ImageLoader.Builder(context)
            .components {
                add(CloudImageResizeInterceptor())
                add(OkHttpNetworkFetcherFactory(callFactory = { CloudHttpClient.media }))
                add(LocalAudioArtworkFetcher.Factory(context))
                add(LocalArtworkThumbnail.Factory { localArtworkThumbnailCache })
            }
            .memoryCache { MemoryCache.Builder().maxSizeBytes(memoryBudget).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("artwork").toOkioPath()).maxSizeBytes(128L * 1024 * 1024).build() }
            .decoderCoroutineContext(Dispatchers.IO.limitedParallelism(2))
            .fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(3))
            .build()
    }
    /** 酷狗概念版登录态：整段 cookie（token; userid; dfid）原样保存，供本地服务器透传。 */
    fun saveKugouSession(cookieValue: String) {
        kugouCookie = cookieValue.trim()
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit().putString("kugouCookie", kugouCookie).apply()
    }
    fun clearKugouSession() {
        saveKugouSession("")
        kugouNickname = ""
        kugouAvatar = ""
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .remove("kugouNickname").remove("kugouAvatar").apply()
    }

    fun saveKugouProfile(nickname: String, avatar: String) {
        kugouNickname = nickname
        kugouAvatar = avatar
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .putString("kugouNickname", nickname).putString("kugouAvatar", avatar).apply()
    }
    fun kugouAudioCacheScope(): String {
        val active = kugouCookie.trim()
        if (active.isEmpty()) return "guest"
        val userId = active.split(';').map { it.trim() }
            .firstOrNull { it.startsWith("userid=") }?.substringAfter('=')?.trim().orEmpty()
        return if (userId.isNotBlank()) "k$userId" else "c${CloudMetadataCache.digest(active).take(12)}"
    }
}
