package com.example.scanner

import android.util.Log
import com.example.data.model.DealEntity
import com.example.data.model.DealKind
import com.example.data.model.StoreFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.NumberFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WebCrawlBundle(
    val directDeals: List<DealEntity>,
    val webSnippetsDigest: String,
    val discoveredUrls: List<String>,
    val sourcesChecked: Int,
    val sourceSummaries: List<String>
)

class DeepWebCrawler {

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val currencyFormat = NumberFormat.getCurrencyInstance(Locale("pt", "BR"))

    suspend fun crawlDeepWeb(
        query: String,
        monitoredStores: Set<String>,
        onProgress: suspend (step: String, completed: Int, total: Int, foundSoFar: Int) -> Unit = { _, _, _, _ -> }
    ): WebCrawlBundle = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val totalSources = 4
        var completed = 0
        var totalFound = 0

        onProgress("Conectando às fontes de cupons e ofertas do Brasil…", 0, totalSources, 0)

        coroutineScope {
            val promobitHomeDeferred = async {
                val res = fetchPromobitHome(cleanQuery)
                completed++
                totalFound += res.deals.size
                onProgress("Promobit Ofertas: ${res.deals.size} itens analisados", completed, totalSources, totalFound)
                res
            }

            val promobitCouponsDeferred = async {
                val res = fetchPromobitCoupons(cleanQuery)
                completed++
                totalFound += res.deals.size
                onProgress("Promobit Cupons: ${res.deals.size} cupons lidos", completed, totalSources, totalFound)
                res
            }

            val cuponomiaDeferred = async {
                val res = fetchCuponomiaStores(cleanQuery, monitoredStores)
                completed++
                totalFound += res.deals.size
                onProgress("Cuponomia Lojas: ${res.deals.size} cupons coletados", completed, totalSources, totalFound)
                res
            }

            val bingNewsDeferred = async {
                val res = fetchBingNewsCouponsRss(cleanQuery, monitoredStores)
                completed++
                totalFound += res.snippets.size
                onProgress("Portais & Notícias BR: ${res.snippets.size} referências", completed, totalSources, totalFound)
                res
            }

            val pHome = promobitHomeDeferred.await()
            val pCoupons = promobitCouponsDeferred.await()
            val cuponomia = cuponomiaDeferred.await()
            val bingNews = bingNewsDeferred.await()

            val allDirectDeals = (pCoupons.deals + cuponomia.deals + pHome.deals)
                .distinctBy { it.id }

            val digestBuilder = StringBuilder()
            if (cuponomia.snippets.isNotEmpty()) {
                digestBuilder.appendLine("=== CUPONS COLETADOS (CUPONOMIA) ===")
                cuponomia.snippets.take(16).forEach { digestBuilder.appendLine(it) }
            }
            if (pCoupons.snippets.isNotEmpty()) {
                digestBuilder.appendLine("=== CUPONS VERIFICADOS (PROMOBIT) ===")
                pCoupons.snippets.take(12).forEach { digestBuilder.appendLine(it) }
            }
            if (pHome.snippets.isNotEmpty()) {
                digestBuilder.appendLine("=== PROMOÇÕES RELÂMPAGO ATUAIS (PROMOBIT) ===")
                pHome.snippets.take(12).forEach { digestBuilder.appendLine(it) }
            }
            if (bingNews.snippets.isNotEmpty()) {
                digestBuilder.appendLine("=== PORTAIS DE OFERTAS E CUPONS (TECHTUDO/TECMUNDO/CANALTECH) ===")
                bingNews.snippets.take(12).forEach { digestBuilder.appendLine(it) }
            }

            val urls = (bingNews.urls + cuponomia.urls + pCoupons.urls + pHome.urls)
                .filter { it.startsWith("http") }
                .distinct()
                .take(12)

            val summaries = listOf(pHome.summary, pCoupons.summary, cuponomia.summary, bingNews.summary)

            WebCrawlBundle(
                directDeals = allDirectDeals,
                webSnippetsDigest = digestBuilder.toString().take(8500),
                discoveredUrls = urls,
                sourcesChecked = totalSources,
                sourceSummaries = summaries
            )
        }
    }

    private data class SourceResult(
        val deals: List<DealEntity> = emptyList(),
        val snippets: List<String> = emptyList(),
        val urls: List<String> = emptyList(),
        val summary: String = ""
    )

    private fun fetchUrl(url: String): String? {
        val request = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"
            )
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8")
            .build()
        return client.newCall(request).execute().use { response ->
            if (response.isSuccessful) response.body?.string() else null
        }
    }

    private fun extractNextDataJson(html: String): JSONObject? {
        val doc = Jsoup.parse(html)
        val script = doc.selectFirst("script#__NEXT_DATA__")?.data() ?: return null
        return runCatching { JSONObject(script) }.getOrNull()
    }

    private fun fetchPromobitHome(query: String): SourceResult {
        val deals = mutableListOf<DealEntity>()
        val snippets = mutableListOf<String>()
        val urls = mutableListOf<String>()

        return try {
            val html = fetchUrl("https://www.promobit.com.br/")
                ?: return SourceResult(summary = "Promobit Ofertas: indisponível")
            val nextData = extractNextDataJson(html)
                ?: return SourceResult(summary = "Promobit Ofertas: sem dados")

            val pageProps = nextData.optJSONObject("props")?.optJSONObject("pageProps")
                ?: return SourceResult(summary = "Promobit Ofertas: formato inválido")

            // Parse serverCoupons array
            val homeCoupons = pageProps.optJSONArray("serverCoupons") ?: JSONArray()
            for (i in 0 until homeCoupons.length()) {
                val obj = homeCoupons.optJSONObject(i) ?: continue
                parsePromobitCoupon(obj, query)?.let { deal ->
                    deals += deal
                    snippets += "[Promobit Cupom] ${deal.storeName} | ${deal.discountLabel} | Código: ${deal.couponCode ?: "-"} | ${deal.title} | ${deal.url}"
                    urls += deal.url
                }
            }

            // Parse serverFeaturedOffers + serverOffers.offers
            val combinedOffers = mutableListOf<JSONObject>()
            pageProps.optJSONArray("serverFeaturedOffers")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { combinedOffers += it }
            }
            pageProps.optJSONObject("serverOffers")?.optJSONArray("offers")?.let { arr ->
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { combinedOffers += it }
            }

            for (obj in combinedOffers) {
                parsePromobitOffer(obj, query)?.let { deal ->
                    deals += deal
                    snippets += "[Promobit Oferta] ${deal.storeName} | ${deal.title} | ${deal.currentPrice ?: "-"} (${deal.discountLabel}) | Cupom: ${deal.couponCode ?: "-"} | ${deal.url}"
                    urls += deal.url
                }
            }

            SourceResult(
                deals = deals.distinctBy { it.id },
                snippets = snippets,
                urls = urls,
                summary = "Promobit Ofertas: ${deals.size} achados"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Promobit home crawl failed: ${e.message}")
            SourceResult(summary = "Promobit Ofertas: erro")
        }
    }

    private fun fetchPromobitCoupons(query: String): SourceResult {
        val deals = mutableListOf<DealEntity>()
        val snippets = mutableListOf<String>()
        val urls = mutableListOf<String>()

        return try {
            val html = fetchUrl("https://www.promobit.com.br/cupons/")
                ?: return SourceResult(summary = "Promobit Cupons: indisponível")
            val nextData = extractNextDataJson(html)
                ?: return SourceResult(summary = "Promobit Cupons: sem dados")

            val pageProps = nextData.optJSONObject("props")?.optJSONObject("pageProps")
                ?: return SourceResult(summary = "Promobit Cupons: formato inválido")

            val couponsArr = pageProps.optJSONObject("serverCoupons")?.optJSONArray("coupons")
                ?: pageProps.optJSONArray("serverCoupons")
                ?: JSONArray()

            for (i in 0 until couponsArr.length()) {
                val obj = couponsArr.optJSONObject(i) ?: continue
                parsePromobitCoupon(obj, query)?.let { deal ->
                    deals += deal
                    snippets += "[Promobit Cupom] ${deal.storeName} | ${deal.discountLabel} | Código: ${deal.couponCode ?: "-"} | ${deal.title} | ${deal.description} | ${deal.url}"
                    urls += deal.url
                }
            }

            SourceResult(
                deals = deals.distinctBy { it.id },
                snippets = snippets,
                urls = urls,
                summary = "Promobit Cupons: ${deals.size} cupons"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Promobit coupons crawl failed: ${e.message}")
            SourceResult(summary = "Promobit Cupons: erro")
        }
    }

    private fun parsePromobitCoupon(obj: JSONObject, query: String): DealEntity? {
        val title = obj.optString("couponTitle").trim()
        val storeNameRaw = obj.optString("storeName").trim()
        val code = obj.optString("couponCode").trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?.uppercase()
        val instructions = obj.optString("couponInstructions").trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: obj.optString("couponDiscountOn").trim().ifBlank { "Cupom ativo verificado" }

        if (title.isBlank() && code == null) return null

        val combinedText = "$title $storeNameRaw $instructions ${code.orEmpty()}"
        if (!matchesQueryTerms(query, combinedText)) return null

        val storeDomain = obj.optString("storeDomain").trim()
        val store = StoreFilter.fromText("$storeNameRaw $storeDomain $title")
        val finalStoreName = if (store != StoreFilter.ALL) store.displayName else storeNameRaw.ifBlank { "Loja Online" }
        val discountShort = obj.optString("couponDiscountShort").trim()
            .ifBlank { obj.optString("couponDiscount").trim() }
            .ifBlank { "Cupom" }
        val pct = extractDiscountPercent("$discountShort $title")

        val rawUrl = obj.optString("couponUrl").trim()
        val fullUrl = when {
            rawUrl.startsWith("http") -> rawUrl
            rawUrl.startsWith("/") -> "https://www.promobit.com.br$rawUrl"
            storeDomain.isNotBlank() -> "https://$storeDomain"
            else -> "https://www.promobit.com.br/cupons/"
        }

        val finalTitle = title.ifBlank { "$discountShort em $finalStoreName" }
        return DealEntity(
            id = stableDealId(store.key, finalTitle, code ?: fullUrl),
            title = finalTitle,
            description = instructions,
            storeName = finalStoreName,
            storeKey = store.key,
            kind = DealKind.COUPON.value,
            couponCode = code,
            discountLabel = discountShort,
            discountPercent = pct,
            currentPrice = null,
            originalPrice = null,
            url = fullUrl,
            imageUrl = null,
            sourceName = "Promobit",
            sourceDomain = "promobit.com.br",
            verifiedScore = 92,
            isFlash = pct >= 25,
            expiresHint = "Cupom ativo • Promobit"
        )
    }

    private fun parsePromobitOffer(obj: JSONObject, query: String): DealEntity? {
        val title = obj.optString("offerTitle").trim()
        if (title.isBlank()) return null

        val storeNameRaw = obj.optString("storeName").trim()
        val storeDomain = obj.optString("storeDomain").trim()
        val couponCode = obj.optString("offerCoupon").trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?.uppercase()

        val combinedText = "$title $storeNameRaw $storeDomain ${couponCode.orEmpty()}"
        if (!matchesQueryTerms(query, combinedText)) return null

        val price = obj.optDouble("offerPrice", 0.0)
        val oldPrice = obj.optDouble("offerOldPrice", 0.0)
        var pct = obj.optInt("offerDiscontPercentage", 0).coerceIn(0, 95)
        if (pct == 0 && oldPrice > price && price > 0.0 && oldPrice > 1.0) {
            pct = (((oldPrice - price) / oldPrice) * 100.0).toInt().coerceIn(1, 95)
        }

        val store = StoreFilter.fromText("$storeNameRaw $storeDomain $title")
        val finalStoreName = if (store != StoreFilter.ALL) store.displayName else storeNameRaw.ifBlank { "Loja Online" }
        val slug = obj.optString("offerSlug").trim()
        val fullUrl = when {
            slug.startsWith("http") -> slug
            slug.startsWith("/") -> "https://www.promobit.com.br$slug"
            slug.isNotBlank() -> "https://www.promobit.com.br/oferta/$slug"
            else -> "https://www.promobit.com.br/"
        }

        val photoRaw = obj.optString("offerPhoto").trim()
        val photoUrl = when {
            photoRaw.startsWith("http") -> photoRaw
            photoRaw.startsWith("/") -> "https://www.promobit.com.br$photoRaw"
            else -> null
        }

        val currentPriceFormatted = if (price > 0.0) currencyFormat.format(price) else null
        val oldPriceFormatted = if (oldPrice > price && oldPrice > 1.0) currencyFormat.format(oldPrice) else null

        val discountLabel = when {
            pct > 0 -> "$pct% OFF"
            couponCode != null -> "Com Cupom"
            else -> "Oferta"
        }

        return DealEntity(
            id = stableDealId(store.key, title, couponCode ?: fullUrl),
            title = title,
            description = buildString {
                append("Oferta em $finalStoreName")
                if (couponCode != null) append(" • Use o cupom $couponCode")
            },
            storeName = finalStoreName,
            storeKey = store.key,
            kind = DealKind.FLASH_DEAL.value,
            couponCode = couponCode,
            discountLabel = discountLabel,
            discountPercent = pct,
            currentPrice = currentPriceFormatted,
            originalPrice = oldPriceFormatted,
            url = fullUrl,
            imageUrl = photoUrl,
            sourceName = "Promobit",
            sourceDomain = "promobit.com.br",
            verifiedScore = 90,
            isFlash = true,
            expiresHint = if (pct >= 25) "Relâmpago • Destaque" else "Oferta recente"
        )
    }

    private suspend fun fetchCuponomiaStores(query: String, monitoredStores: Set<String>): SourceResult {
        val deals = mutableListOf<DealEntity>()
        val snippets = mutableListOf<String>()
        val urls = mutableListOf<String>()

        val slugMap = mapOf(
            StoreFilter.MERCADO_LIVRE.key to "mercado-livre",
            StoreFilter.SHOPEE.key to "shopee",
            StoreFilter.AMAZON.key to "amazon",
            StoreFilter.MAGALU.key to "magazineluiza",
            StoreFilter.ALIEXPRESS.key to "aliexpress",
            StoreFilter.KABUM.key to "kabum",
            StoreFilter.CASAS_BAHIA.key to "casas-bahia",
            StoreFilter.SHEIN.key to "shein"
        )

        val queriedStore = StoreFilter.fromText(query)
        val isFreeShippingQuery = "frete" in query.lowercase()
        val targetStores = if (queriedStore != StoreFilter.ALL && queriedStore.key in slugMap) {
            listOf(queriedStore.key)
        } else if (isFreeShippingQuery) {
            listOf(
                StoreFilter.SHOPEE.key,
                StoreFilter.MERCADO_LIVRE.key,
                StoreFilter.ALIEXPRESS.key,
                StoreFilter.SHEIN.key,
                StoreFilter.AMAZON.key,
                StoreFilter.MAGALU.key
            )
        } else {
            val priority = listOf(
                StoreFilter.MERCADO_LIVRE.key,
                StoreFilter.SHOPEE.key,
                StoreFilter.AMAZON.key,
                StoreFilter.MAGALU.key
            ).filter { it in monitoredStores || monitoredStores.isEmpty() }
            priority.ifEmpty { listOf(StoreFilter.MERCADO_LIVRE.key, StoreFilter.SHOPEE.key) }
        }

        coroutineScope {
            val limit = if (isFreeShippingQuery) 6 else 4
            val jobs = targetStores.take(limit).mapNotNull { storeKey ->
                val slug = slugMap[storeKey] ?: return@mapNotNull null
                async {
                    val pageUrl = "https://www.cuponomia.com.br/desconto/$slug"
                    val storeFilter = StoreFilter.fromKey(storeKey)
                    val localDeals = mutableListOf<DealEntity>()
                    val localSnippets = mutableListOf<String>()
                    try {
                        val html = fetchUrl(pageUrl) ?: return@async Triple(emptyList<DealEntity>(), emptyList<String>(), pageUrl)
                        val doc = Jsoup.parse(html)
                        val items = doc.select("li.item[data-type]")
                        for (item in items.take(8)) {
                            val title = item.selectFirst("h3, h2")?.text()?.trim().orEmpty()
                            if (title.length < 6) continue

                            val code = item.selectFirst(".js-itemCode")?.text()?.trim()
                                ?.takeIf { it.isNotBlank() && it.length in 3..24 }
                                ?.uppercase()
                            val status = item.select(".couponStatus-item")
                                .joinToString(" • ") { it.text().trim() }
                                .ifBlank { "Verificado no Cuponomia" }
                            val desc = item.selectFirst(".item-description, p")?.text()?.trim()
                                ?.takeIf { it.isNotBlank() }
                                ?: status

                            val combined = "$title $desc ${storeFilter.displayName} ${code.orEmpty()}"
                            // When query is generic store query, keep all store coupons; when product query, still include store coupons as snippets
                            val pct = extractDiscountPercent("$title $desc")
                            val discountLabel = when {
                                pct > 0 -> "$pct% OFF"
                                "frete" in title.lowercase() -> "Frete Grátis"
                                else -> extractBrlPrice(title) ?: "Cupom"
                            }

                            localSnippets += "[Cuponomia ${storeFilter.displayName}] $title | Código: ${code ?: "Link"} | $status"

                            if (code != null || matchesQueryTerms(query, combined) || queriedStore == storeFilter) {
                                localDeals += DealEntity(
                                    id = stableDealId(storeFilter.key, title, code ?: pageUrl),
                                    title = title,
                                    description = desc,
                                    storeName = storeFilter.displayName,
                                    storeKey = storeFilter.key,
                                    kind = DealKind.COUPON.value,
                                    couponCode = code,
                                    discountLabel = discountLabel,
                                    discountPercent = pct,
                                    currentPrice = null,
                                    originalPrice = null,
                                    url = pageUrl,
                                    imageUrl = null,
                                    sourceName = "Cuponomia",
                                    sourceDomain = "cuponomia.com.br",
                                    verifiedScore = if (code != null) 94 else 85,
                                    isFlash = pct >= 30,
                                    expiresHint = status.take(40)
                                )
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Cuponomia fetch failed for $slug: ${e.message}")
                    }
                    Triple(localDeals, localSnippets, pageUrl)
                }
            }

            jobs.forEach { deferred ->
                val (d, s, u) = deferred.await()
                deals += d
                snippets += s
                if (s.isNotEmpty()) urls += u
            }
        }

        return SourceResult(
            deals = deals.distinctBy { it.id },
            snippets = snippets,
            urls = urls,
            summary = "Cuponomia: ${deals.size} cupons"
        )
    }

    private fun fetchBingNewsCouponsRss(query: String, monitoredStores: Set<String>): SourceResult {
        val snippets = mutableListOf<String>()
        val urls = mutableListOf<String>()

        val storeNames = monitoredStores.mapNotNull { key ->
            StoreFilter.fromKey(key).takeIf { it != StoreFilter.ALL }?.displayName
        }.take(4).joinToString(" ")

        val searchTerm = if (query.isNotBlank()) {
            "$query cupom desconto promocao brasil"
        } else {
            "cupom desconto $storeNames promocao relampago"
        }

        return try {
            val rssUrl = "https://www.bing.com/news/search?q=${encode(searchTerm)}&format=rss&mkt=pt-BR"
            val xml = fetchUrl(rssUrl) ?: return SourceResult(summary = "Notícias BR: indisponível")
            val doc = Jsoup.parse(xml, "", Parser.xmlParser())
            val items = doc.select("item")
            for (item in items.take(14)) {
                val title = item.selectFirst("title")?.text()?.trim().orEmpty()
                val rawLink = item.selectFirst("link")?.text()?.trim().orEmpty()
                val resolvedLink = unwrapBingRedirectUrl(rawLink)
                val desc = item.selectFirst("description")?.text()?.trim().orEmpty()
                if (title.isNotBlank()) {
                    snippets += "[Portal BR] $title — ${desc.take(140)} | URL: $resolvedLink"
                    if (resolvedLink.startsWith("http")) urls += resolvedLink
                }
            }
            SourceResult(snippets = snippets, urls = urls, summary = "Portais BR: ${snippets.size} notícias")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Bing News RSS failed: ${e.message}")
            SourceResult(summary = "Portais BR: erro")
        }
    }

    private fun unwrapBingRedirectUrl(rawUrl: String): String {
        val idx = rawUrl.indexOf("url=")
        if (idx >= 0) {
            val encoded = rawUrl.substring(idx + 4).substringBefore("&")
            return runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(rawUrl)
        }
        return rawUrl
    }

    private fun matchesQueryTerms(query: String, targetText: String): Boolean {
        val clean = query.trim()
        if (clean.isBlank()) return true
        val ignoreWords = setOf("cupom", "cupons", "desconto", "oferta", "ofertas", "promocao", "promoção", "relampago", "relâmpago", "hoje", "para", "com")
        val meaningfulTerms = clean.lowercase()
            .split(Regex("\\s+"))
            .filter { it.length >= 2 && it !in ignoreWords }
        if (meaningfulTerms.isEmpty()) return true
        val lowerTarget = targetText.lowercase()
        return meaningfulTerms.any { it in lowerTarget }
    }

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

    companion object {
        private const val TAG = "DeepWebCrawler"

        private val COUPON_REGEX = Regex(
            "(?i:cupom|c[oó]digo|code|use|aplique)[:\\s#\"']*([A-Z0-9][A-Z0-9_-]{3,17})\\b"
        )
        private val DISCOUNT_PCT_REGEX = Regex("(\\d{1,2})\\s*%\\s*(?:off|de desconto|desconto)?", RegexOption.IGNORE_CASE)
        private val BRL_PRICE_REGEX = Regex("R\\$\\s*\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?")

        fun extractCouponCode(text: String): String? {
            val match = COUPON_REGEX.find(text) ?: return null
            val candidate = match.groupValues[1]
            val blacklist = setOf("DESCONTO", "PROMOCAO", "RELAMPAGO", "GRATIS", "HOJE", "LINK", "OFERTA", "CUPOM", "ONLINE", "LOJA")
            return if (candidate in blacklist || candidate.length < 4) null else candidate
        }

        fun extractDiscountPercent(text: String): Int {
            val match = DISCOUNT_PCT_REGEX.find(text) ?: return 0
            return match.groupValues[1].toIntOrNull()?.coerceIn(1, 95) ?: 0
        }

        fun extractBrlPrice(text: String): String? = BRL_PRICE_REGEX.find(text)?.value

        fun extractDomain(url: String): String? = runCatching {
            URI(url).host?.removePrefix("www.")
        }.getOrNull()

        fun stableDealId(storeKey: String, title: String, anchor: String): String {
            val raw = "${storeKey.lowercase()}|${title.lowercase().take(70)}|${anchor.lowercase().take(90)}"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }
    }
}
