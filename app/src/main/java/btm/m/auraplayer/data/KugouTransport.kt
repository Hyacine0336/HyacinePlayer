package btm.m.auraplayer.data

import com.md3music.premium.KugouApiService

internal interface KugouServerBridge {
    fun ensureLoaded(): Boolean
    fun start(port: Int, dataDir: String): Int
    fun isRunning(): Boolean
    fun stop()
}

internal class NativeKugouServerBridge(
    private val service: KugouApiService = KugouApiService(),
) : KugouServerBridge {
    override fun ensureLoaded(): Boolean = KugouApiService.ensureLoaded()
    override fun start(port: Int, dataDir: String): Int = service.nativeStartNode(port, dataDir)
    override fun isRunning(): Boolean = runCatching { service.nativeIsNodeRunning() }.getOrDefault(false)
    override fun stop() {
        runCatching { service.nativeStopNode() }
    }
}

enum class KugouErrorKind {
    NONE,
    SERVER_UNAVAILABLE,
    NETWORK,
    TIMEOUT,
    RATE_LIMITED,
    AUTH_EXPIRED,
    CHALLENGE_REQUIRED,
    SERVER_ERROR,
    BIZ_ERROR,
    PARSE_ERROR,
}

sealed class KugouAccountCheckResult {
    data class Authenticated(val account: CloudAccount) : KugouAccountCheckResult()
    data class Expired(val message: String = "") : KugouAccountCheckResult()
    data class Offline(val kind: KugouErrorKind, val message: String = "") : KugouAccountCheckResult()
    data class RateLimited(val retryAfterMs: Long = 0L) : KugouAccountCheckResult()
}

enum class KugouQrPollState {
    WAITING,
    SCANNED,
    CONFIRMED,
    EXPIRED,
    REJECTED,
    RATE_LIMITED,
    NETWORK_ERROR,
    UNKNOWN_ERROR,
}

internal object KugouLogRedactor {
    private val SECRET_KEYS = listOf(
        "token", "cookie", "dfid", "mobile", "phone", "code", "qrcode", "base64", "qrcode_img", "userid", "uid",
    )
    private val KEY_GROUP = SECRET_KEYS.joinToString("|")
    private val QUERY_OR_COOKIE_REGEX = Regex("""(?i)\b($KEY_GROUP)=([^&\s;"']+)""")
    private val JSON_STRING_REGEX = Regex("""(?i)"($KEY_GROUP)"\s*:\s*"[^"]*"""")
    private val JSON_NUMBER_REGEX = Regex("""(?i)"($KEY_GROUP)"\s*:\s*-?\d+""")

    fun redact(raw: String): String {
        if (raw.isEmpty()) return raw
        return raw
            .replace(QUERY_OR_COOKIE_REGEX, "$1=<redacted>")
            .replace(JSON_STRING_REGEX, "\"$1\":\"<redacted>\"")
            .replace(JSON_NUMBER_REGEX, "\"$1\":\"<redacted>\"")
    }

    fun safeErrorSummary(
        path: String,
        httpCode: Int,
        errorCode: Int? = null,
        kind: KugouErrorKind = KugouErrorKind.NONE,
    ): String = buildString {
        append("path=").append(path.substringBefore('?'))
        append(" http=").append(httpCode)
        if (errorCode != null && errorCode != 0) append(" code=").append(errorCode)
        if (kind != KugouErrorKind.NONE) append(" kind=").append(kind.name)
    }
}
