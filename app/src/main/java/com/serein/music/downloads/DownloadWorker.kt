package com.serein.music.downloads

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.serein.music.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val id = inputData.getString("id") ?: return@withContext Result.failure()
        val dao = MusicDatabase.get(applicationContext).dao()
        val track = dao.track(id) ?: return@withContext Result.failure()
        if (!track.canDownload || track.source != "Wikimedia Commons" || !LicensePolicy.trustedMediaUrl(track.uri) || !LicensePolicy.allowed(track.license, track.licenseUrl, track.attribution, track.pageUrl)) {
            dao.download(DownloadRecord(id, "Failed", error = "License or media URL is not eligible")); return@withContext Result.failure()
        }
        val dir = File(applicationContext.filesDir, "audio").apply { mkdirs() }
        val name = MessageDigest.getInstance("SHA-256").digest(id.toByteArray()).joinToString("") { "%02x".format(it) }
        val temp = File(dir, "$name.part")
        val dest = File(dir, name)
        try {
            dao.download(DownloadRecord(id, "Downloading"))
            // Do not follow redirects: the allowlisted HTTPS origin must serve the bytes directly.
            val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
            client.newCall(Request.Builder().url(track.uri).header("User-Agent", "SereinMusic/0.1 (Android; https://commons.wikimedia.org/wiki/Commons:Contact_us)").build()).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
                val body = response.body ?: throw IllegalStateException("Empty response")
                val type = body.contentType()?.toString().orEmpty()
                if (!type.startsWith("audio/") && !type.startsWith("application/ogg") && !type.startsWith("application/octet-stream")) throw IllegalStateException("Unexpected media type")
                val length = body.contentLength(); var total = 0L; var last = -1
                body.byteStream().use { input -> temp.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        if (isStopped) throw InterruptedException("Cancelled")
                        val n = input.read(buffer); if (n < 0) break
                        output.write(buffer, 0, n); total += n
                        val percent = if (length > 0) ((total * 100 / length).toInt()).coerceIn(0, 99) else 0
                        if (percent != last && percent % 5 == 0) { dao.download(DownloadRecord(id, "Downloading", percent)); last = percent }
                    }
                } }
                if (length > 0 && total != length) throw IllegalStateException("Incomplete download")
                if (total == 0L || !temp.renameTo(dest)) throw IllegalStateException("Could not save file")
            }
            dao.localPath(id, dest.absolutePath); dao.download(DownloadRecord(id, "Completed", 100)); Result.success()
        } catch (e: Exception) {
            temp.delete()
            if (!isStopped) dao.download(DownloadRecord(id, "Failed", error = e.message ?: "Download failed"))
            Result.failure()
        }
    }
}
