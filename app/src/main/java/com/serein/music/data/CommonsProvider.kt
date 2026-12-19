package com.serein.music.data

import android.text.Html
import com.google.gson.JsonObject
import retrofit2.http.GET
import retrofit2.http.Query
import java.net.URI
import javax.inject.Inject

interface MusicProvider { suspend fun search(query: String): List<Track> }
interface CommonsApi {
    @GET("w/api.php?action=query&format=json&formatversion=2&generator=search&gsrnamespace=6&gsrlimit=40&prop=imageinfo&iiprop=url%7Cmime%7Cextmetadata")
    suspend fun search(@Query("gsrsearch") query: String): JsonObject
}
object LicensePolicy {
    fun trustedMediaUrl(url: String): Boolean = try {
        val u = URI(url); u.scheme == "https" && u.host == "upload.wikimedia.org" && u.userInfo == null && (u.port == -1 || u.port == 443)
    } catch (_: Exception) { false }
    fun allowed(license: String, licenseUrl: String, artist: String, pageUrl: String): Boolean {
        val l = license.trim().lowercase()
        val cc = Regex("^cc (by|by-sa) [1-4]\\.0(?: [a-z-]+)?$").matches(l) || l == "cc0" || l == "cc0 1.0"
        val pd = l == "public domain"
        val validLicenseUrl = try { val u = URI(licenseUrl); u.scheme == "https" && (u.host == "creativecommons.org" || u.host == "www.creativecommons.org") } catch (_: Exception) { false }
        return pageUrl.startsWith("https://commons.wikimedia.org/") && artist.isNotBlank() && (pd || (cc && validLicenseUrl))
    }
}
class CommonsProvider @Inject constructor(private val api: CommonsApi) : MusicProvider {
    private fun clean(value: String): String = Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    override suspend fun search(query: String): List<Track> {
        val json = api.search("${query.trim()} filetype:audio")
        json.getAsJsonObject("error")?.let { throw IllegalStateException(it.get("info")?.asString ?: "Provider unavailable") }
        val pages = json.getAsJsonObject("query")?.getAsJsonArray("pages") ?: return emptyList()
        return pages.mapNotNull { element ->
            runCatching {
                val page = element.asJsonObject
                val info = page.getAsJsonArray("imageinfo")?.firstOrNull()?.asJsonObject ?: return@runCatching null
                val mime = info.get("mime")?.asString.orEmpty()
                if (!mime.startsWith("audio/") && mime != "application/ogg") return@runCatching null
                val url = info.get("url")?.asString.orEmpty()
                if (!LicensePolicy.trustedMediaUrl(url)) return@runCatching null
                val metadata = info.getAsJsonObject("extmetadata")
                fun meta(key: String): String = metadata?.getAsJsonObject(key)?.get("value")?.asString?.let(::clean).orEmpty()
                val title = page.get("title").asString.removePrefix("File:").substringBeforeLast('.').replace('_', ' ')
                val pageUrl = info.get("descriptionurl")?.asString.orEmpty()
                val license = meta("LicenseShortName")
                val licenseUrl = meta("LicenseUrl")
                val author = meta("Artist")
                val credit = meta("Attribution").ifBlank { listOf(author, meta("Credit")).filter { it.isNotBlank() }.joinToString(" — ") }
                val nonFree = meta("NonFree").lowercase() in listOf("true", "1", "yes")
                val downloadable = !nonFree && LicensePolicy.allowed(license, licenseUrl, credit, pageUrl)
                Track("commons:${page.get("pageid").asString}", title, author.ifBlank { "Unknown creator" }, url, "Wikimedia Commons", pageUrl, license, licenseUrl, credit, downloadable)
            }.getOrNull()
        }
    }
}
