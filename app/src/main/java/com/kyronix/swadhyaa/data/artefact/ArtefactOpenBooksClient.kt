package com.kyronix.swadhyaa.data.artefact

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.UUID

/**
 * Online public-domain book discovery client backed by Project Gutenberg's
 * Gutendex JSON API (70,000+ free books). Downloaded books are saved locally
 * into Artefact's offline shelf so they can be read, searched, highlighted,
 * noted, and exported to PDF without internet.
 */
object ArtefactOpenBooksClient {

    private const val BASE_URL = "https://gutendex.com/books/"

    private val client by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun searchBooks(
        query: String = "",
        language: String = "",
        topic: String = ""
    ): Result<List<ArtefactOpenBook>> = withContext(Dispatchers.IO) {
        runCatching {
            val params = mutableListOf<String>()
            if (query.isNotBlank()) params += "search=${URLEncoder.encode(query.trim(), "UTF-8")}"
            if (language.isNotBlank()) params += "languages=${URLEncoder.encode(language.trim(), "UTF-8")}"
            if (topic.isNotBlank()) params += "topic=${URLEncoder.encode(topic.trim(), "UTF-8")}"
            val url = if (params.isEmpty()) BASE_URL else "$BASE_URL?${params.joinToString("&")}"
            val req = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                val body = res.body?.string() ?: throw IOException("Empty response")
                parseBooks(body)
            }
        }
    }

    suspend fun downloadToShelf(
        store: ArtefactLibraryStore,
        book: ArtefactOpenBook,
        shelfId: String = ArtefactDocument.SHELF_LIT,
        onProgress: ((String) -> Unit)? = null
    ): Result<ArtefactDocument> = withContext(Dispatchers.IO) {
        runCatching {
            val url = book.downloadUrl ?: throw IOException("এই বইটির সরাসরি অফলাইন লিংক নেই")
            onProgress?.invoke("ডাউনলোড হচ্ছে…")
            val req = Request.Builder().url(url).build()
            val outFile = File(store.docsDir, "gutenberg_${book.id}_${UUID.randomUUID().toString().take(6)}.${book.downloadFormat.ext}")
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                val body = res.body ?: throw IOException("Empty download")
                val total = body.contentLength()
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        var readTotal = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            output.write(buf, 0, n)
                            readTotal += n
                            if (total > 0) {
                                onProgress?.invoke("ডাউনলোড… ${(readTotal * 100 / total)}%")
                            }
                        }
                    }
                }
            }
            store.registerGeneratedFile(
                file = outFile,
                title = book.title,
                author = book.authors,
                shelfId = shelfId,
                format = book.downloadFormat,
                sourceLabel = "Project Gutenberg",
                tags = (book.languages + book.subjects.take(3)).joinToString(", ")
            )
        }
    }

    internal fun parseBooks(json: String): List<ArtefactOpenBook> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("results") ?: return emptyList()
        val out = mutableListOf<ArtefactOpenBook>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val id = obj.optInt("id", -1)
            val title = obj.optString("title", "").trim()
            if (id <= 0 || title.isBlank()) continue
            val authorsArr = obj.optJSONArray("authors")
            val authors = buildList {
                if (authorsArr != null) {
                    for (j in 0 until authorsArr.length()) {
                        val name = authorsArr.getJSONObject(j).optString("name", "").trim()
                        if (name.isNotBlank()) add(name)
                    }
                }
            }.joinToString(", ")
            val langsArr = obj.optJSONArray("languages")
            val langs = buildList {
                if (langsArr != null) {
                    for (j in 0 until langsArr.length()) add(langsArr.getString(j))
                }
            }
            val subjArr = obj.optJSONArray("subjects")
            val subjects = buildList {
                if (subjArr != null) {
                    for (j in 0 until subjArr.length()) add(subjArr.getString(j))
                }
            }
            val formats = obj.optJSONObject("formats")
            val (downloadUrl, format) = pickBestFormat(formats)
            out += ArtefactOpenBook(
                id = id,
                title = title,
                authors = authors,
                languages = langs,
                subjects = subjects,
                downloadCount = obj.optInt("download_count", 0),
                downloadUrl = downloadUrl,
                downloadFormat = format
            )
        }
        return out
    }

    private fun pickBestFormat(formats: JSONObject?): Pair<String?, ArtefactDocFormat> {
        if (formats == null) return null to ArtefactDocFormat.TXT
        val keys = listOf(
            "text/plain; charset=utf-8" to ArtefactDocFormat.TXT,
            "text/plain; charset=us-ascii" to ArtefactDocFormat.TXT,
            "text/plain" to ArtefactDocFormat.TXT,
            "text/html; charset=utf-8" to ArtefactDocFormat.HTML,
            "text/html" to ArtefactDocFormat.HTML
        )
        for ((k, fmt) in keys) {
            val url = formats.optString(k, "")
            if (url.isNotBlank() && !url.endsWith(".zip", ignoreCase = true)) {
                return url to fmt
            }
        }
        return null to ArtefactDocFormat.TXT
    }
}
