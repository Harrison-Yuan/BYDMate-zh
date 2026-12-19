package com.dika.app.diagnostics

import com.dika.app.data.local.dao.FakeSettingsDao
import com.dika.app.data.repository.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LogUploaderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var uploader: LogUploader

    @Before fun setUp() {
        server = MockWebServer()
        server.start()
        val recorder = mockk<LogRecorder>(relaxed = true) {
            every { state } returns MutableStateFlow(LogRecorder.State())
        }
        val settings = SettingsRepository(FakeSettingsDao(), mockk(relaxed = true))
        uploader = LogUploader(
            recorder,
            settings,
            OkHttpClient(),
            server.url("/").toString().trimEnd('/'),
        )
    }

    @After fun tearDown() {
        server.shutdown()
    }

    private fun logFile(): File =
        tmp.newFile("dika_logs_20261219_101112.txt").also { it.writeText("hello log\n") }

    @Test fun `upload posts the raw log and parses the returned page url`() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(201).setBody(
                """{"ok":true,"id":"abcd1234","url":"https://debug.cosvast.com/?log=abcd1234"}""",
            ),
        )

        val result = uploader.upload(logFile())

        assertEquals(
            LogUploadResult.Uploaded("abcd1234", "https://debug.cosvast.com/?log=abcd1234"),
            result,
        )
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/api/logs", recorded.path)
        assertEquals("text/plain; charset=utf-8", recorded.getHeader("Content-Type"))
        assertEquals("dika_logs_20261219_101112.txt", recorded.getHeader("X-File-Name"))
        assertEquals("hello log\n", recorded.body.readUtf8())
    }

    @Test fun `a 413 response is reported as TooLarge`() = runTest {
        server.enqueue(MockResponse().setResponseCode(413).setBody("""{"ok":false,"error":"too_large"}"""))

        assertEquals(LogUploadResult.TooLarge, uploader.upload(logFile()))
    }

    @Test fun `a non-2xx response is reported as Failed with the HTTP code`() = runTest {
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))

        assertEquals(LogUploadResult.Failed("HTTP 500"), uploader.upload(logFile()))
    }

    @Test fun `a missing file is reported without a network call`() = runTest {
        val missing = File(tmp.root, "dika_logs_missing.txt")

        assertEquals(LogUploadResult.Missing, uploader.upload(missing))
        assertEquals(0, server.requestCount)
    }
}
