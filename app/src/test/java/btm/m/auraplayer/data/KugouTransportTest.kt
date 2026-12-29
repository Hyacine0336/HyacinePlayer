package btm.m.auraplayer.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit

class KugouTransportTest {
    private lateinit var server: MockWebServer
    private lateinit var tempDir: File
    private val logs = mutableListOf<String>()
    private var nowMs = 1_000_000L

    private class FakeBridge(var port: Int, var running: Boolean = true) : KugouServerBridge {
        var starts = 0
        override fun ensureLoaded(): Boolean = true
        override fun start(port: Int, dataDir: String): Int {
            starts++
            return if (this.port > 0) {
                running = true
                this.port
            } else {
                0
            }
        }
        override fun isRunning(): Boolean = running
        override fun stop() { running = false }
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("kugou-transport-test").toFile()
        logs.clear()
        nowMs = 1_000_000L
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    private fun api(cookie: String = "token=SECRET_TOK_123; userid=10086", bridge: FakeBridge = FakeBridge(server.port)): KugouApi =
        KugouApi(
            cookieProvider = { cookie },
            serverBridge = bridge,
            dataDir = tempDir,
            clock = { nowMs },
            httpClient = OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(3, TimeUnit.SECONDS)
                .build(),
            logSink = { _, _, msg -> logs += msg },
        )

    @Test
    fun reusesPersistedDeviceInfoWithoutProbingLoginDeviceOrRegisterDev() = runBlocking {
        File(tempDir, "device_info.json").writeText("""{"dfid":"persisted_dfid_1"}""")
        repeat(3) {
            server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":1,"data":{"songs":[]}}"""))
        }
        val client = api()
        repeat(3) { client.searchSongs("test", 1, 10) }

        val paths = (0 until server.requestCount).map { server.takeRequest().requestUrl!!.encodedPath }
        assertEquals(3, paths.size)
        assertTrue(paths.none { it == "/login/device" })
        assertTrue(paths.none { it == "/register/dev" })
    }

    @Test
    fun registersOnceWithCooldownAndNeverLogsSecretsOrCookieQuery() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"token":"SECRET_TOK_123","mobile":"13800138000"}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"boom SECRET_TOK_123"}"""))
        val client = api(cookie = "token=SECRET_TOK_123; userid=10086")
        client.checkAccount()
        client.checkAccount()

        val first = server.takeRequest()
        assertEquals("/register/dev", first.requestUrl!!.encodedPath)
        val second = server.takeRequest()
        assertEquals("/user/detail", second.requestUrl!!.encodedPath)
        assertFalse(second.requestUrl!!.queryParameterNames.contains("cookie"))
        assertTrue(second.getHeader("Cookie")?.contains("SECRET_TOK_123") == true)
        assertEquals("1", second.getHeader("x-apicache-bypass"))

        val joinedLogs = logs.joinToString("\n")
        assertFalse(joinedLogs.contains("SECRET_TOK_123"))
        assertFalse(joinedLogs.contains("13800138000"))
    }

    @Test
    fun rateLimitShortCircuitsSongUrlAndUnknownQrIsNotWaiting() = runBlocking {
        File(tempDir, "device_info.json").writeText("""{"dfid":"persisted_dfid_1"}""")
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "12").setBody("{}"))
        val client = api()
        val stream = client.songUrl("HASH1", "AID1", "lossless")
        assertEquals(null, stream)
        assertEquals(KugouErrorKind.RATE_LIMITED, client.lastErrorKind)
        assertEquals(1, server.requestCount)
        server.takeRequest()

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":1,"data":{"status":99}}"""))
        val qr = client.qrCheck("KEY1")
        assertEquals(KugouQrPollState.UNKNOWN_ERROR, qr.state)
    }

    @Test
    fun trialFlagsAndAccountExpiryAreClassifiedProperly() = runBlocking {
        File(tempDir, "device_info.json").writeText("""{"dfid":"persisted_dfid_1"}""")
        // songUrl() retries fallback qualities/endpoints on trial; return trial consistently
        repeat(8) {
            server.enqueue(
                MockResponse().setResponseCode(200)
                    .setBody("""{"status":1,"data":{"url":"https://cdn/a.mp3","is_free_part":1,"fileSize":4000000}}"""),
            )
        }
        val client = api()
        val stream = client.songUrl("HASH2", "AID2", "standard")
        assertTrue(stream?.trial == true)
        while (server.requestCount > 0) {
            server.takeRequest(10, TimeUnit.MILLISECONDS) ?: break
        }
        // Clear any leftover queued responses by testing expiry on a fresh MockWebServer response sequence
        val expiryServer = MockWebServer()
        expiryServer.start()
        try {
            expiryServer.enqueue(
                MockResponse().setResponseCode(200)
                    .setBody("""{"status":0,"error_code":20010,"error_msg":"请重新登录"}"""),
            )
            val expiryClient = api(bridge = FakeBridge(expiryServer.port))
            assertTrue(expiryClient.checkAccount() is KugouAccountCheckResult.Expired)
        } finally {
            expiryServer.shutdown()
        }
    }

    @Test
    fun startFailureCooldownAndRecoveryWork() = runBlocking {
        File(tempDir, "device_info.json").writeText("""{"dfid":"persisted_dfid_1"}""")
        val bridge = FakeBridge(port = 0, running = false)
        val client = api(bridge = bridge)
        assertEquals(KugouAccountCheckResult.Offline(KugouErrorKind.SERVER_UNAVAILABLE, "无法连接酷狗服务"), client.checkAccount())
        assertEquals(1, bridge.starts)

        // Cooldown prevents hammering
        client.checkAccount()
        assertEquals(1, bridge.starts)

        // After cooldown elapses, server starts cleanly
        nowMs += 20_000L
        bridge.port = server.port
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"status":1,"data":{"userid":7,"nickname":"OK"}}"""))
        val result = client.checkAccount()
        assertTrue(result is KugouAccountCheckResult.Authenticated)
        assertEquals(2, bridge.starts)
    }
}
