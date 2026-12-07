package com.example.scanner

import android.util.Log
import com.example.data.model.DealEntity
import com.example.data.model.DealKind
import com.example.data.model.GroundingSource
import com.example.data.model.StoreFilter
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.GroundingMetadata
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

data class GeminiSearchResult(
    val deals: List<DealEntity>,
    val groundingSources: List<GroundingSource>,
    val searchEntryPointHtml: String?,
    val summary: String
)

class GeminiDeepSearchService {

    private val dealsSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Resumo curto da pesquisa"),
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Nome curto do cupom ou oferta"),
                        "description" to Schema.string(description = "Regras de uso ou detalhes"),
                        "storeName" to Schema.string(description = "Mercado Livre, Shopee, Amazon, Magalu, AliExpress, KaBuM!, Casas Bahia ou Shein"),
                        "kind" to Schema.enumeration(listOf("COUPON", "FLASH_DEAL")),
                        "couponCode" to Schema.string(description = "Código do cupom ou vazio", nullable = true),
                        "discountLabel" to Schema.string(description = "Ex: 20% OFF ou R$ 40 OFF"),
                        "discountPercent" to Schema.integer(description = "Percentual inteiro 0-95"),
                        "currentPrice" to Schema.string(description = "Preço atual formatado ou vazio", nullable = true),
                        "originalPrice" to Schema.string(description = "Preço antigo ou vazio", nullable = true),
                        "url" to Schema.string(description = "URL da oferta ou loja"),
                        "sourceName" to Schema.string(description = "Nome da fonte"),
                        "expiresHint" to Schema.string(description = "Validade curta", nullable = true),
                        "verifiedScore" to Schema.integer(description = "Confiança 50-99")
                    ),
                    optionalProperties = listOf("couponCode", "currentPrice", "originalPrice", "expiresHint")
                ),
                description = "Lista de cupons e promoções encontrados"
            )
        )
    )

    private fun createGroundedModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            tools = listOf(Tool.googleSearch()),
            systemInstruction = content {
                text(
                    """
                    Você é o motor de busca profunda do aplicativo CupomRadar (Brasil).
                    Use o Google Search para pesquisar AGORA na internet por cupons ativos (Mercado Livre, Shopee, Amazon Brasil, Magalu, AliExpress, KaBuM!, Casas Bahia, Shein) e promoções relâmpago de produtos.
                    Também analise os trechos coletados pelo crawler web.
                    Nunca invente cupons ou URLs falsas; reporte apenas o que encontrar no Google Search ou nos trechos fornecidos.
                    Responda preferencialmente em JSON válido com "summary" e "items".
                    """.trimIndent()
                )
            }
        )

    private fun createStructuredExtractorModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dealsSchema
                maxOutputTokens = 6144
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryGroundedModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createGroundedModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackGroundedModel: GenerativeModel by lazy {
        createGroundedModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryExtractorModel: GenerativeModel by lazy {
        createStructuredExtractorModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val fallbackExtractorModel: GenerativeModel by lazy {
        createStructuredExtractorModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun isAppCheckOrAuthError(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return "app check" in msg || "403" in msg || "401" in msg || "permission" in msg
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun searchAndSynthesizeDeals(
        query: String,
        monitoredStores: Set<String>,
        watchlistKeywords: List<String>,
        crawlBundle: WebCrawlBundle
    ): GeminiSearchResult {
        val storeLabels = monitoredStores
            .map { StoreFilter.fromKey(it) }
            .filter { it != StoreFilter.ALL }
            .joinToString(", ") { it.displayName }
            .ifBlank { "Mercado Livre, Shopee, Amazon, Magalu, AliExpress, KaBuM!" }

        val watchlistText = if (watchlistKeywords.isNotEmpty()) {
            watchlistKeywords.take(8).joinToString(", ")
        } else {
            "eletrônicos, smartphones, notebooks, air fryer, fones bluetooth"
        }

        val isFreeShippingQuery = "frete" in query.lowercase()
        val prompt = buildString {
            appendLine("Pesquise profundamente no Google Search por ofertas e cupons válidos no Brasil:")
            if (isFreeShippingQuery) {
                appendLine("- FOCO EXCLUSIVO EM FRETE GRÁTIS: \"$query\"")
                appendLine("- Busque cupons e vouchers ativos de FRETE GRÁTIS (envio grátis / entrega grátis / frete zero) para Shopee, Mercado Livre, Amazon, Magalu, AliExpress, Shein, KaBuM! e Casas Bahia.")
                appendLine("- Inclua no discountLabel 'Frete Grátis' (ou valor mínimo de frete grátis) e o código exato quando houver.")
            } else if (query.isNotBlank()) {
                appendLine("- Busca específica do usuário: \"$query\"")
                appendLine("- Encontre cupons e promoções relâmpago reais relacionados a \"$query\" em $storeLabels.")
            } else {
                appendLine("- Busque cupons ativos (incluindo cupons de frete grátis) para: $storeLabels")
                appendLine("- Busque promoções relâmpago atuais para: $watchlistText")
            }
            if (crawlBundle.webSnippetsDigest.isNotBlank()) {
                appendLine("\nDados reais coletados pelo crawler web:")
                appendLine(crawlBundle.webSnippetsDigest.take(5500))
            }
            appendLine(
                """

                Retorne um objeto JSON válido com "summary" e "items" (até 14 itens), onde cada item tem:
                title, description, storeName, kind ("COUPON" ou "FLASH_DEAL"), couponCode (ou null), discountLabel, discountPercent (int), currentPrice (ou null), originalPrice (ou null), url, sourceName, expiresHint, verifiedScore (int).
                """.trimIndent()
            )
        }

        var latestGrounding: GroundingMetadata? = null
        var groundedRawText: String? = null
        var groundingToolUnsupportedError: Exception? = null

        try {
            groundedRawText = runWithFallback(primaryGroundedModel, fallbackGroundedModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                    chunk.candidates.firstOrNull()?.groundingMetadata?.let { meta ->
                        latestGrounding = meta
                    }
                }
                buffer.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckOrAuthError(e)) {
                throw e
            }
            // If Google Search tool returns HTTP 400 or fails in this environment, fall back to structured synthesis over crawled web snippets
            Log.w(TAG, "Grounded search failed, falling back to structured extraction on web crawl data", e)
            groundingToolUnsupportedError = e
        }

        val groundingSources = latestGrounding?.groundingChunks
            ?.mapNotNull { chunk ->
                val web = chunk.web ?: return@mapNotNull null
                val uri = web.uri?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = web.title?.takeIf { it.isNotBlank() }
                    ?: DeepWebCrawler.extractDomain(uri)
                    ?: "Fonte Web"
                GroundingSource(title = title, uri = uri)
            }
            ?.distinctBy { it.uri }
            .orEmpty()
        val searchEntryPointHtml = latestGrounding?.searchEntryPoint?.renderedContent

        // Try direct tolerant JSON parse first
        if (!groundedRawText.isNullOrBlank()) {
            val directParsed = runCatching {
                parseGeminiJson(
                    rawText = groundedRawText,
                    groundingSources = groundingSources,
                    searchEntryPointHtml = searchEntryPointHtml
                )
            }.getOrNull()

            if (directParsed != null && directParsed.deals.isNotEmpty()) {
                return directParsed
            }
        }

        // Fallback Pass: Structured JSON extraction via responseSchema (guaranteed valid JSON)
        val extractionSource = buildString {
            if (!groundedRawText.isNullOrBlank()) {
                appendLine("=== RESULTADO DA BUSCA GOOGLE ===")
                appendLine(groundedRawText.take(6000))
            }
            if (crawlBundle.webSnippetsDigest.isNotBlank()) {
                appendLine("=== DADOS DO CRAWLER WEB ===")
                appendLine(crawlBundle.webSnippetsDigest.take(5500))
            }
        }

        if (extractionSource.isBlank()) {
            throw groundingToolUnsupportedError
                ?: IllegalStateException("Nenhum dado encontrado na busca profunda.")
        }

        val structuredJson = runWithFallback(primaryExtractorModel, fallbackExtractorModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(
                "Extraia e estruture todos os cupons e promoções relâmpago reais para a busca \"$query\" a partir das informações abaixo. Não invente dados.\n\n$extractionSource"
            ).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (structuredJson.isBlank()) {
            throw IllegalStateException("O modelo retornou uma resposta vazia na extração.")
        }

        return parseGeminiJson(
            rawText = structuredJson,
            groundingSources = groundingSources,
            searchEntryPointHtml = searchEntryPointHtml
        )
    }

    internal fun parseGeminiJson(
        rawText: String,
        groundingSources: List<GroundingSource>,
        searchEntryPointHtml: String?
    ): GeminiSearchResult {
        val cleaned = extractJsonPayload(rawText)
        val root: JSONObject
        val items: JSONArray

        if (cleaned.startsWith("[")) {
            items = JSONArray(cleaned)
            root = JSONObject()
        } else {
            root = JSONObject(cleaned)
            items = root.optJSONArray("items") ?: JSONArray()
        }

        val summary = root.optString("summary").trim()
            .ifBlank { "Busca profunda concluída com fontes reais da web." }
        val parsedDeals = mutableListOf<DealEntity>()

        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue

            val rawStore = obj.optString("storeName").trim()
            val url = obj.optString("url").trim().ifBlank {
                groundingSources.firstOrNull()?.uri
                    ?: "https://www.google.com/search?q=${java.net.URLEncoder.encode(title, "UTF-8")}"
            }
            val detectedStore = StoreFilter.fromText("$rawStore $title $url")
            val storeName = if (detectedStore != StoreFilter.ALL) detectedStore.displayName else rawStore.ifBlank { "Loja Online" }
            val storeKey = detectedStore.key

            val rawCode = obj.optString("couponCode").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) && !it.equals("none", ignoreCase = true) }
                ?.uppercase()
            val rawKind = obj.optString("kind").trim()
            val kind = if (rawCode != null || rawKind.equals("COUPON", ignoreCase = true)) {
                DealKind.COUPON
            } else {
                DealKind.FLASH_DEAL
            }

            val pct = obj.optInt("discountPercent", 0).coerceIn(0, 95)
            val discountLabel = obj.optString("discountLabel").trim()
                .ifBlank {
                    when {
                        pct > 0 -> "$pct% OFF"
                        rawCode != null -> "Cupom Ativo"
                        else -> "Oferta Web"
                    }
                }
            val currentPrice = obj.optString("currentPrice").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val originalPrice = obj.optString("originalPrice").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val sourceName = obj.optString("sourceName").trim().ifBlank { "Google Search AI" }
            val expiresHint = obj.optString("expiresHint").trim()
                .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            val verifiedScore = obj.optInt("verifiedScore", 82).coerceIn(40, 99)

            parsedDeals += DealEntity(
                id = DeepWebCrawler.stableDealId(storeKey, title, rawCode ?: url),
                title = title,
                description = obj.optString("description").trim().ifBlank { "Encontrado na varredura profunda da web." },
                storeName = storeName,
                storeKey = storeKey,
                kind = kind.value,
                couponCode = rawCode,
                discountLabel = discountLabel,
                discountPercent = pct,
                currentPrice = currentPrice,
                originalPrice = originalPrice,
                url = url,
                imageUrl = null,
                sourceName = sourceName,
                sourceDomain = DeepWebCrawler.extractDomain(url),
                verifiedScore = verifiedScore,
                isFlash = kind == DealKind.FLASH_DEAL || pct >= 25,
                expiresHint = expiresHint
            )
        }

        return GeminiSearchResult(
            deals = parsedDeals.distinctBy { it.id },
            groundingSources = groundingSources,
            searchEntryPointHtml = searchEntryPointHtml,
            summary = summary
        )
    }

    internal fun extractJsonPayload(raw: String): String {
        var text = raw.trim()
        // Strip markdown code fences if present
        if (text.contains("```")) {
            val fenceRegex = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
            val match = fenceRegex.find(text)
            if (match != null) {
                text = match.groupValues[1].trim()
            }
        }
        val firstObj = text.indexOf('{')
        val firstArr = text.indexOf('[')
        return when {
            firstArr >= 0 && (firstObj < 0 || firstArr < firstObj) -> {
                val lastArr = text.lastIndexOf(']')
                if (lastArr > firstArr) text.substring(firstArr, lastArr + 1) else text
            }
            firstObj >= 0 -> {
                val lastObj = text.lastIndexOf('}')
                if (lastObj > firstObj) text.substring(firstObj, lastObj + 1) else text
            }
            else -> text
        }
    }

    companion object {
        private const val TAG = "GeminiDeepSearch"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
