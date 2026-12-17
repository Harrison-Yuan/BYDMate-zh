package com.dika.app.voice

import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Where a model archive is fetched from, in the order the app should try.
 *
 * Every archive lives on a GitHub release, and GitHub delivers a 155 MB model at roughly
 * 28 KB/s from a Chinese network (measured on the DiLink head unit's own connection and on a
 * Shenzhen desktop, 2026-12) — long enough that a download interrupted by the car's power-off
 * never finishes. The mirrors below are the domestic paths that serve the *same bytes*: the
 * project's own object storage, an academic CDN that streams GitHub release assets, and
 * ModelScope repositories that carry a copy of the upstream archive (5 MB/s measured). The
 * origin stays last so a mirror outage, a dead proxy or a rate limit costs nothing but a retry.
 */
object ModelSources {
    private const val GITHUB = "https://github.com/"

    /** The project's own MinIO bucket, served over a domestic CDN: 483 KB/s measured from a
     *  Shenzhen desktop on 2026-12-18 against 12 KB/s for the same bytes through the proxy below,
     *  which is the difference between a model that installs while the car is parked and one that
     *  never finishes. It is first in line for the throughput and because the project controls its
     *  availability; the flat layout keeps the asset name, like every other mirror here. */
    private const val COSVAST = "https://img.cosvast.com/models/"

    /** Files the bucket actually holds, checked on 2026-12-18: each `content-length` equals the
     *  upstream release asset byte for byte, and `silero_vad.onnx` additionally hashes to the
     *  [GigaAmModelManager.VAD_SHA256] digest that was pinned against GitHub, which is what shows
     *  the copy is a verbatim mirror rather than a re-pack. A model that is not listed simply
     *  keeps the public mirrors below, so adding an object to the bucket needs no code change to
     *  stay correct — only to become preferred. */
    private val COSVAST_ASSETS = setOf(
        "sherpa-onnx-paraformer-zh-small-2024-03-09.tar.bz2",
        "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2",
        "silero_vad.onnx",
        "vits-icefall-zh-aishell3.tar.bz2",
    )

    /** Prefixes that stream any GitHub release asset. Both keep the asset path intact, so a
     *  caller can recognise the file it asked for whatever the host is. */
    private val GITHUB_PROXIES = listOf("https://gh-proxy.com/", "https://ghproxy.net/")

    /** ModelScope repositories that publish an upstream archive under its own name. Keyed by
     *  file name, because that is the only part the two layouts have in common. */
    private val MODELSCOPE_ASSETS = mapOf(
        "sherpa-onnx-paraformer-zh-small-2024-03-09.tar.bz2" to
            "https://www.modelscope.cn/models/ZhaoChaoqun/sherpa-onnx-asr-models/resolve/master",
    )

    /** Candidate URLs for [url], domestic first, [url] itself always last. A URL that is not a
     *  mirrored model asset (the app's own update feed, a cloud endpoint) is returned as is. */
    fun candidates(url: String): List<String> {
        val name = url.substringBefore('#').substringAfterLast('/')
        val mirrors = buildList {
            if (name in COSVAST_ASSETS) add(COSVAST + name)
            MODELSCOPE_ASSETS[name]?.let { add("$it/$name") }
            if (url.startsWith(GITHUB)) GITHUB_PROXIES.forEach { add(it + url) }
        }
        return (mirrors + url).distinct()
    }
}

/**
 * One model blob to fetch: where it comes from and what a correct copy looks like.
 *
 * [sha256] is null for the assets whose hash upstream does not publish; those fall back to the
 * transfer-integrity check in [fetchModelArchive].
 */
data class ModelSource(
    val url: String,
    val sha256: String?,
)

/**
 * Streams a model archive into [dest] through [ModelSources.candidates], verifying what arrived.
 *
 * A mirror that answers with an error page, a truncated body or a re-packed file must never
 * reach the unpack step: a bad archive costs the whole download again, while a bad .onnx that
 * survives publishing costs a crash loop on a device the owner cannot easily inspect (field
 * defect: corrupt model on a Sea Lion 07 head unit, 2026-07-16). So the hash is checked here,
 * inside the retry loop, and a mismatch moves on to the next source instead of failing.
 *
 * Where no hash is pinned, the check is that the body arrived complete — the bytes written equal
 * the length the server declared. Deliberately NOT a comparison against [AsrModelSpec.archiveBytes]:
 * that figure is release metadata, approximate for the assets without a published hash
 * (`MODEL_ARCHIVE_BYTES` is documented as "~="), and mirrors are free to re-encode a body, so an
 * equality test there would reject a good download and, in the mirror case, send every attempt back
 * to the GitHub origin this exists to avoid. Content correctness for those assets is still enforced
 * downstream, where the unpack must yield the model, tokens and VAD files.
 */
internal suspend fun fetchModelArchive(
    http: OkHttpClient,
    source: ModelSource,
    dest: File,
    onProgress: (Int) -> Unit,
) {
    val downloadHttp = http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()
    var failure: Throwable? = null
    for (candidate in ModelSources.candidates(source.url)) {
        dest.delete()
        try {
            val advertised = stream(downloadHttp, candidate, dest, onProgress)
            requireFile(dest)
            if (advertised >= 0L) {
                check(dest.length() == advertised) {
                    "body cut off after ${dest.length()} of $advertised bytes from $candidate"
                }
            }
            if (source.sha256 != null) {
                val actual = GigaAmModelManager.sha256(dest)
                check(actual.equals(source.sha256, ignoreCase = true)) { "SHA-256 mismatch from $candidate" }
            }
            return
        } catch (ce: CancellationException) {
            dest.delete()
            throw ce
        } catch (
            @Suppress("TooGenericExceptionCaught") // any mirror failure is retryable: an HTTP error, a
            // TLS reset, a truncated body or a re-packed file all just mean "try the next source".
            t: Throwable
        ) {
            failure = t
        }
    }
    dest.delete()
    throw failure ?: error("no source served ${source.url}")
}

/** One attempt: writes the body through [pump] and reports the length the server declared (-1 = none). */
private suspend fun stream(http: OkHttpClient, url: String, dest: File, onProgress: (Int) -> Unit): Long {
    http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
        if (!resp.isSuccessful) error("HTTP ${resp.code}")
        val body = resp.body ?: error("empty response body")
        val total = body.contentLength()
        body.byteStream().use { input -> pump(input, dest, total, onProgress) }
        return total
    }
}

/** Streams [input] into [dest] and fsyncs it before returning, because the head unit powers off
 *  with the car and a renamed file whose blocks never hit flash survives as a full-size file of
 *  garbage (field defect: corrupt model on a Sea Lion 07 head unit, 2026-07-16). */
private suspend fun pump(input: InputStream, dest: File, total: Long, onProgress: (Int) -> Unit) {
    dest.outputStream().use { out ->
        val buf = ByteArray(64 * 1024)
        var read = 0L
        while (true) {
            coroutineContext.ensureActive()
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            read += n
            if (total > 0) onProgress(((read * 100) / total).toInt())
        }
        out.fd.sync()
    }
}

private fun requireFile(dest: File) {
    check(dest.isFile && dest.length() > 0L) { "downloaded archive is empty" }
}
