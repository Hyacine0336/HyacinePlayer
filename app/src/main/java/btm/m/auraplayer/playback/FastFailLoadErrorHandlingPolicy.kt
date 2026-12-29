package btm.m.auraplayer.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import java.io.IOException

/**
 * 取源确定性失败「立即上报」的错误重试策略。
 *
 * media3 默认策略（[DefaultLoadErrorHandlingPolicy]）会对所有普通 IOException 原地退避重试 3 次
 * （间隔 0 / 1s / 2s）。对在线音源来说，一次 `KUGOU_NO_URL` / `UNAVAILABLE_SONG` / `RESOLVE_TIMEOUT`
 * 都是确定性的「当前音源拿不到可播地址」，而且每次重试都要再走一遍完整取源（酷狗多档位探测约 0.5s），
 * 结果就是用户在 0:00 干等 4~5 秒后才收到 onPlayerError，才开始换源/跳过。
 *
 * 这里把这类确定性失败直接判为不可重试（返回 [C.TIME_UNSET]），让 onPlayerError 立刻送达，
 * PlaybackService 的「换源优先」逻辑马上接手；普通 CDN 网络抖动仍交给默认策略退避重试。
 */
internal class FastFailLoadErrorHandlingPolicy(
    private val delegate: DefaultLoadErrorHandlingPolicy = DefaultLoadErrorHandlingPolicy(),
) : LoadErrorHandlingPolicy {

    override fun getFallbackSelectionFor(
        fallbackOptions: LoadErrorHandlingPolicy.FallbackOptions,
        loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
    ): LoadErrorHandlingPolicy.FallbackSelection? =
        delegate.getFallbackSelectionFor(fallbackOptions, loadErrorInfo)

    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        if (isDeterministicSourceFailure(loadErrorInfo.exception)) return C.TIME_UNSET
        return delegate.getRetryDelayMsFor(loadErrorInfo)
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int =
        delegate.getMinimumLoadableRetryCount(dataType)

    override fun onLoadTaskConcluded(loadTaskId: Long) = delegate.onLoadTaskConcluded(loadTaskId)
}

private val DETERMINISTIC_SOURCE_FAILURES = setOf(
    "KUGOU_NO_URL",
    "UNAVAILABLE_SONG",
    "INVALID_SONG",
    "INVALID_SONG_ID",
    "RESOLVE_TIMEOUT",
    "RESOLVE_FAILED",
)

/** 取源层抛出 / 透传的确定性失败（当前音源确实拿不到可播地址），无需 ExoPlayer 原地重试。 */
internal fun isDeterministicSourceFailure(error: Throwable?): Boolean =
    deterministicSourceFailureLabel(error) != null

/**
 * 返回确定性失败的根因代码（如 `KUGOU_NO_URL`），用于把 media3 笼统的
 * `ERROR_CODE_IO_UNSPECIFIED` 还原成可读原因（停滞诊断摘要里直接显示）。
 */
internal fun deterministicSourceFailureLabel(error: Throwable?): String? {
    var cursor = error
    var depth = 0
    while (cursor != null && depth < 8) {
        val message = cursor.message.orEmpty()
        if (message in DETERMINISTIC_SOURCE_FAILURES) return message
        cursor = cursor.cause
        depth++
    }
    return null
}