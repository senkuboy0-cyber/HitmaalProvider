package com.hitmaal

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*

class HitmaalProvider : MainAPI() {
    override var mainUrl = "https://hitmaal.cc"
    override var name = "Hitmaal"
    override var lang = "hi"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries, TvType.Others)

    private val ua = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    )

    override val mainPage = mainPageOf(
        "$mainUrl/"                      to "Latest",
        "$mainUrl/hot-web-series/"       to "Hot Web Series",
        "$mainUrl/ott/ullu/"             to "ULLU",
        "$mainUrl/ott/rabbit/"           to "Rabbit",
        "$mainUrl/ott/hunters/"          to "Hunters",
        "$mainUrl/ott/atrangii/"         to "Atrangii",
        "$mainUrl/ott/besharams/"        to "Besharams",
        "$mainUrl/ott/jugnu/"            to "Jugnu",
        "$mainUrl/ott/altt-d1/"          to "ALTT",
    )

    private fun parseItems(doc: org.jsoup.nodes.Document): List<SearchResponse> {
        return doc.select("a.video").mapNotNull { a ->
            val href = a.attr("abs:href").ifBlank { return@mapNotNull null }
            val title = a.attr("title").trim().ifBlank {
                a.selectFirst("h2, .vtitle")?.text()?.trim()
            } ?: return@mapNotNull null
            // Raw HTML এ data-bg attribute এ poster
            val poster = a.attr("data-bg").ifBlank { null }
            newMovieSearchResponse(title, href, TvType.Movie) {
                posterUrl = poster
            }
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val url = if (page == 1) request.data
                  else request.data.trimEnd('/') + "/page/$page/"
        val doc = app.get(url, headers = ua).document
        val items = parseItems(doc)
        return newHomePageResponse(request.name, items, page < 10)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val doc = app.get("$mainUrl/?s=$encoded", headers = ua).document
        return parseItems(doc)
    }

    override suspend fun load(url: String): LoadResponse {
        val doc = app.get(url, headers = ua).document
        val title = doc.selectFirst("h1")?.text()?.trim()
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()
            ?: url.substringAfterLast("/").replace("-", " ")
        val poster = doc.selectFirst("meta[property=og:image]")?.attr("content")
        val description = doc.selectFirst("meta[name=description]")?.attr("content")

        // source[src*=maalcdn] থেকে mp4 URL বের করো
        val videoUrl = doc.selectFirst("source[src*=maalcdn]")?.attr("src")?.trim()
            ?: doc.selectFirst("source[src*=.mp4]")?.attr("src")?.trim()
            ?: doc.selectFirst("video source")?.attr("src")?.trim()
            ?: ""

        return newMovieLoadResponse(title, url, TvType.Movie, videoUrl.ifBlank { url }) {
            this.posterUrl = poster
            this.plot = description
        }
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        if (data.isBlank()) return false

        // Direct mp4 URL
        if (data.contains(".mp4") || data.contains("maalcdn")) {
            callback(newExtractorLink(name, name, data, ExtractorLinkType.VIDEO) {
                this.quality = Qualities.Unknown.value
                this.referer = mainUrl
                this.headers = ua
            })
            return true
        }

        // Page URL হলে আবার parse করো
        val doc = app.get(data, headers = ua).document
        val videoUrl = doc.selectFirst("source[src*=maalcdn]")?.attr("src")?.trim()
            ?: doc.selectFirst("source[src*=.mp4]")?.attr("src")?.trim()
            ?: doc.selectFirst("video source")?.attr("src")?.trim()
            ?: return false

        callback(newExtractorLink(name, name, videoUrl, ExtractorLinkType.VIDEO) {
            this.quality = Qualities.Unknown.value
            this.referer = mainUrl
            this.headers = ua
        })
        return true
    }
}
