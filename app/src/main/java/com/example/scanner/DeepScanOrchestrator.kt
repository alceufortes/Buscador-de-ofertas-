package com.example.scanner

import android.content.Context
import android.util.Log
import com.example.data.local.CupomRadarDatabase
import com.example.data.model.DealEntity
import com.example.data.model.DealKind
import com.example.data.model.DeepScanTelemetry
import com.example.data.model.GroundingSource
import com.example.data.model.ScanLogEntity
import com.example.data.model.StoreFilter
import com.example.data.preferences.UserPreferencesRepository
import com.example.notifications.DealNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

data class ScanOutcome(
    val totalParsed: Int,
    val newDealsCount: Int,
    val groundingSources: List<GroundingSource>,
    val searchEntryPointHtml: String?,
    val aiErrorMessage: String?,
    val summary: String
)

class DeepScanOrchestrator(private val context: Context) {

    private val db = CupomRadarDatabase.getInstance(context)
    private val dealDao = db.dealDao()
    private val prefsRepo = UserPreferencesRepository(context)
    private val crawler = DeepWebCrawler()
    private val geminiService = GeminiDeepSearchService()
    private val notificationHelper = DealNotificationHelper(context)

    suspend fun runDeepScan(
        query: String,
        notifyOnNew: Boolean,
        useAiGrounding: Boolean = true,
        onTelemetry: suspend (DeepScanTelemetry) -> Unit = {}
    ): ScanOutcome {
        val startedAt = System.currentTimeMillis()
        val prefs = prefsRepo.preferencesFlow.first()
        val activeWatchlist = dealDao.getActiveWatchlistAlerts()
        val watchlistKeywords = activeWatchlist.map { it.keyword }

        onTelemetry(
            DeepScanTelemetry(
                isScanning = true,
                activeStep = "Iniciando rastreamento em múltiplas fontes da internet…",
                sourcesCompleted = 0,
                totalSources = 6,
                rawCandidatesFound = 0
            )
        )

        val crawlBundle = crawler.crawlDeepWeb(
            query = query,
            monitoredStores = prefs.monitoredStoreKeys
        ) { step, completed, total, found ->
            onTelemetry(
                DeepScanTelemetry(
                    isScanning = true,
                    activeStep = step,
                    sourcesCompleted = completed,
                    totalSources = total + 1,
                    rawCandidatesFound = found
                )
            )
        }

        var aiResult: GeminiSearchResult? = null
        var aiError: String? = null

        if (useAiGrounding) {
            onTelemetry(
                DeepScanTelemetry(
                    isScanning = true,
                    activeStep = "Pesquisa profunda Google Search AI + análise de cupons…",
                    sourcesCompleted = crawlBundle.sourcesChecked,
                    totalSources = crawlBundle.sourcesChecked + 1,
                    rawCandidatesFound = crawlBundle.directDeals.size
                )
            )
            try {
                aiResult = geminiService.searchAndSynthesizeDeals(
                    query = query,
                    monitoredStores = prefs.monitoredStoreKeys,
                    watchlistKeywords = watchlistKeywords,
                    crawlBundle = crawlBundle
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini deep search failed", e)
                aiError = e.localizedMessage ?: "Falha na busca profunda com IA."
            }
        }

        // Combine AI grounded deals + direct HTTP/API deals, preserving AI enriched items first
        val combinedDeals = buildList {
            aiResult?.deals?.let { addAll(it) }
            addAll(crawlBundle.directDeals)
        }.distinctBy { it.id }

        val existingIds = dealDao.getAllDealIds().toHashSet()
        val trulyNewDeals = combinedDeals.filter { it.id !in existingIds }

        if (trulyNewDeals.isNotEmpty()) {
            dealDao.insertNewDealsIgnore(trulyNewDeals)
        }

        // Dispatch notifications for truly new deals matching preferences or watchlist
        if (notifyOnNew && trulyNewDeals.isNotEmpty()) {
            dispatchNotificationsForNewDeals(
                newDeals = trulyNewDeals,
                watchlist = activeWatchlist,
                notifyAllNew = prefs.notifyAllNewDiscounts,
                notifyCoupons = prefs.notifyCoupons,
                notifyFlash = prefs.notifyFlashDeals,
                minDiscount = prefs.minNotifyDiscount,
                monitoredStores = prefs.monitoredStoreKeys
            )
        }

        val groundingSources = aiResult?.groundingSources.orEmpty()
        val groundingJson = encodeGroundingSources(groundingSources)
        val finishedAt = System.currentTimeMillis()

        val status = when {
            aiError != null && combinedDeals.isEmpty() -> "ERROR"
            aiError != null -> "PARTIAL"
            else -> "SUCCESS"
        }

        val summaryText = buildString {
            if (aiResult != null) {
                append(aiResult.summary)
            } else {
                append("Crawler web: ${crawlBundle.sourceSummaries.joinToString(" • ")}")
            }
            if (trulyNewDeals.isNotEmpty()) {
                append(" (${trulyNewDeals.size} novas descobertas)")
            }
        }

        dealDao.insertScanLog(
            ScanLogEntity(
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                queryText = query.ifBlank { "Varredura Geral" },
                sourcesChecked = crawlBundle.sourcesChecked + if (aiResult != null) 1 else 0,
                newDealsFound = trulyNewDeals.size,
                totalDealsParsed = combinedDeals.size,
                groundingSourcesJson = groundingJson,
                searchEntryPointHtml = aiResult?.searchEntryPointHtml,
                status = status,
                summary = summaryText
            )
        )

        // Prune un-favorited deals older than 7 days to keep local cache clean
        val sevenDaysAgo = System.currentTimeMillis() - (7L * 24 * 60 * 60 * 1000)
        dealDao.pruneOldDeals(sevenDaysAgo)

        onTelemetry(
            DeepScanTelemetry(
                isScanning = false,
                activeStep = summaryText,
                sourcesCompleted = crawlBundle.sourcesChecked + 1,
                totalSources = crawlBundle.sourcesChecked + 1,
                rawCandidatesFound = combinedDeals.size,
                lastError = aiError
            )
        )

        return ScanOutcome(
            totalParsed = combinedDeals.size,
            newDealsCount = trulyNewDeals.size,
            groundingSources = groundingSources,
            searchEntryPointHtml = aiResult?.searchEntryPointHtml,
            aiErrorMessage = aiError,
            summary = summaryText
        )
    }

    private suspend fun dispatchNotificationsForNewDeals(
        newDeals: List<DealEntity>,
        watchlist: List<com.example.data.model.WatchlistAlertEntity>,
        notifyAllNew: Boolean,
        notifyCoupons: Boolean,
        notifyFlash: Boolean,
        minDiscount: Int,
        monitoredStores: Set<String>
    ) {
        val notifiedDealIds = mutableSetOf<String>()

        // 1. High-priority Watchlist keyword matches
        for (alert in watchlist) {
            val kw = alert.keyword.trim()
            if (kw.isBlank()) continue
            val matches = newDeals.filter { deal ->
                val textMatch = deal.title.contains(kw, ignoreCase = true) ||
                    deal.description.contains(kw, ignoreCase = true) ||
                    deal.storeName.contains(kw, ignoreCase = true) ||
                    (deal.couponCode?.contains(kw, ignoreCase = true) == true)
                val storeMatch = alert.storeKey == StoreFilter.ALL.key || deal.storeKey == alert.storeKey
                val discountMatch = deal.discountPercent >= alert.minDiscountPercent || deal.couponCode != null
                textMatch && storeMatch && discountMatch
            }
            if (matches.isNotEmpty()) {
                dealDao.incrementWatchlistMatches(alert.id, matches.size)
                val topMatch = matches.maxByOrNull { it.discountPercent } ?: matches.first()
                notificationHelper.notifyDealDiscovered(topMatch, matchedKeyword = kw)
                notifiedDealIds += topMatch.id
            }
        }

        // 2. General new discount / coupon alerts
        if (!notifyAllNew) return
        val eligible = newDeals.filter { deal ->
            if (deal.id in notifiedDealIds) return@filter false
            val storeOk = deal.storeKey == StoreFilter.ALL.key || deal.storeKey in monitoredStores
            val isCoupon = deal.kind == DealKind.COUPON.value || !deal.couponCode.isNullOrBlank()
            val typeOk = (isCoupon && notifyCoupons) || (!isCoupon && notifyFlash)
            val discountOk = deal.discountPercent >= minDiscount || isCoupon
            storeOk && typeOk && discountOk
        }

        if (eligible.isEmpty()) return

        // Send individual rich notifications for top 2 highlights, plus summary if many found
        eligible
            .sortedWith(compareByDescending<DealEntity> { !it.couponCode.isNullOrBlank() }.thenByDescending { it.discountPercent })
            .take(2)
            .forEach { deal ->
                notificationHelper.notifyDealDiscovered(deal)
            }

        if (eligible.size > 2) {
            notificationHelper.notifyBatchSummary(
                newCount = eligible.size,
                topDeal = eligible.maxByOrNull { it.discountPercent }
            )
        }
    }

    companion object {
        private const val TAG = "DeepScanOrchestrator"

        fun encodeGroundingSources(sources: List<GroundingSource>): String? {
            if (sources.isEmpty()) return null
            val array = JSONArray()
            sources.forEach { src ->
                array.put(
                    JSONObject().apply {
                        put("title", src.title)
                        put("uri", src.uri)
                    }
                )
            }
            return array.toString()
        }

        fun decodeGroundingSources(json: String?): List<GroundingSource> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(json)
                (0 until array.length()).mapNotNull { idx ->
                    val obj = array.optJSONObject(idx) ?: return@mapNotNull null
                    val title = obj.optString("title").trim()
                    val uri = obj.optString("uri").trim()
                    if (uri.isNotBlank()) GroundingSource(title.ifBlank { uri }, uri) else null
                }
            }.getOrDefault(emptyList())
        }
    }
}
