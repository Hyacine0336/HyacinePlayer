package btm.m.auraplayer.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.size.Dimension
import okhttp3.ConnectionPool
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Network classification and shared HTTP clients for cloud traffic optimization. */
object NetworkTrafficPolicy {
    fun isMetered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return cm.isActiveNetworkMetered
        val caps = cm.getNetworkCapabilities(network) ?: return cm.isActiveNetworkMetered
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return false
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return true
        cm.isActiveNetworkMetered
    }.getOrDefault(false)
}

object CloudHttpClient {
    private val pool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    /** Shared client for cloud JSON endpoints (preserves followRedirects = false). */
    val api: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(pool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            .build()
    }

    private const val MEDIA_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private val KUGOU_FAMILY_DOMAINS = listOf("kugou.com", "kugou.net", "kugou.cn", "kuwo.cn")

    /** Returns anti-hotlink headers required by supported media/artwork CDNs, or empty if none apply. */
    fun headersForMediaUrl(rawUrl: String): Map<String, String> {
        val host = rawUrl.toHttpUrlOrNull()?.host?.lowercase() ?: return emptyMap()
        val matched = KUGOU_FAMILY_DOMAINS.any { domain -> host == domain || host.endsWith(".$domain") }
        if (!matched) return emptyMap()
        val referer = if (host == "kuwo.cn" || host.endsWith(".kuwo.cn")) {
            "https://www.kuwo.cn/"
        } else {
            "https://www.kugou.com/"
        }
        return mapOf(
            "Referer" to referer,
            "User-Agent" to MEDIA_USER_AGENT,
        )
    }

    /** Shared client for CDN media streams, artwork, and downloads. */
    val media: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(pool)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            // CDN 对 Referer/UA 做防盗链校验：酷狗/酷我 CDN 使用对应来源，避免被 403 拒绝。
            .addInterceptor { chain ->
                val request = chain.request()
                val headers = headersForMediaUrl(request.url.toString())
                if (headers.isNotEmpty()) {
                    val builder = request.newBuilder()
                    headers.forEach { (key, value) -> builder.header(key, value) }
                    chain.proceed(builder.build())
                } else {
                    chain.proceed(request)
                }
            }
            .build()
    }
}

/** Normalizes cloud cover URLs into two canonical size tiers to eliminate raw 2-8 MB cover downloads. */
object CloudImageUrl {
    const val THUMBNAIL_TIER_PX = 300
    const val DETAIL_TIER_PX = 800
    private const val THUMBNAIL_THRESHOLD_PX = 360
    private val KUGOU_IMAGE_HOSTS = setOf(
        "imge.kugou.com",
        "imgessl.kugou.com",
        "singerimg.kugou.com",
    )
    private val KUGOU_SIZE_PLACEHOLDER_REGEX = Regex("\\{size}|%7Bsize%7D", RegexOption.IGNORE_CASE)
    private val KUGOU_STDMUSIC_SIZE_REGEX = Regex("(/stdmusic/)(\\d+)(/)")
    private val KUGOU_SIZE_SEGMENT_REGEX = Regex("/(\\d{3,4})(?=/)")

    fun tierForPixels(maxDimensionPx: Int): Int =
        if (maxDimensionPx in 1..THUMBNAIL_THRESHOLD_PX) THUMBNAIL_TIER_PX else DETAIL_TIER_PX

    fun resizeForTarget(rawUrl: String, maxDimensionPx: Int): String {
        val schemeEnd = rawUrl.indexOf("://")
        if (schemeEnd < 0) return rawUrl
        val pathStart = rawUrl.indexOf('/', startIndex = schemeEnd + 3)
        if (pathStart < 0) return rawUrl
        val host = rawUrl.toHttpUrlOrNull()?.host?.lowercase() ?: return rawUrl
        if (host !in KUGOU_IMAGE_HOSTS) return rawUrl

        val suffixStart = rawUrl.indexOfAny(charArrayOf('?', '#'), startIndex = pathStart)
        val prefix = rawUrl.substring(0, pathStart)
        val path = if (suffixStart >= 0) rawUrl.substring(pathStart, suffixStart) else rawUrl.substring(pathStart)
        val suffix = if (suffixStart >= 0) rawUrl.substring(suffixStart) else ""

        val kugouTier = if (tierForPixels(maxDimensionPx) == THUMBNAIL_TIER_PX) 240 else 400
        if (KUGOU_SIZE_PLACEHOLDER_REGEX.containsMatchIn(path)) {
            val updatedPath = KUGOU_SIZE_PLACEHOLDER_REGEX.replace(path, kugouTier.toString())
            return prefix + updatedPath + suffix
        }

        val stdmusicMatch = KUGOU_STDMUSIC_SIZE_REGEX.find(path)
        if (stdmusicMatch != null) {
            val currentSize = stdmusicMatch.groupValues[2].toIntOrNull() ?: return rawUrl
            if (currentSize <= kugouTier) return rawUrl
            val updatedPath = path.replaceRange(
                stdmusicMatch.range,
                "${stdmusicMatch.groupValues[1]}$kugouTier${stdmusicMatch.groupValues[3]}",
            )
            return prefix + updatedPath + suffix
        }

        val segmentMatch = KUGOU_SIZE_SEGMENT_REGEX.find(path) ?: return rawUrl
        val currentSize = segmentMatch.groupValues[1].toIntOrNull() ?: return rawUrl
        if (currentSize <= kugouTier) return rawUrl
        val updatedPath = path.replaceRange(segmentMatch.range, "/$kugouTier")
        return prefix + updatedPath + suffix
    }
}

/** Coil pipeline interceptor that downsizes cloud cover URLs to match the requested view dimensions. */
internal class CloudImageResizeInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data
        val raw = when (data) {
            is String -> data
            is Uri -> data.toString()
            else -> null
        } ?: return chain.proceed()

        val maxDim = maxOf(
            (chain.size.width as? Dimension.Pixels)?.px ?: 0,
            (chain.size.height as? Dimension.Pixels)?.px ?: 0,
        )
        val resized = CloudImageUrl.resizeForTarget(raw, maxDim)
        if (resized == raw) return chain.proceed()

        val nextData: Any = if (data is Uri) Uri.parse(resized) else resized
        val updated = request.newBuilder().data(nextData).build()
        return chain.withRequest(updated).proceed()
    }
}
