package com.example

import com.example.data.model.DealKind
import com.example.data.model.GroundingSource
import com.example.data.model.StoreFilter
import com.example.scanner.DeepScanOrchestrator
import com.example.scanner.DeepWebCrawler
import com.example.scanner.GeminiDeepSearchService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DeepScannerLogicTest {

    @Test
    fun storeFilter_detectsMajorRetailers() {
        assertEquals(StoreFilter.MERCADO_LIVRE, StoreFilter.fromText("Cupom Mercado Livre R$ 40 OFF"))
        assertEquals(StoreFilter.SHOPEE, StoreFilter.fromText("Frete grátis Shopee 20% OFF"))
        assertEquals(StoreFilter.AMAZON, StoreFilter.fromText("Oferta relâmpago Amazon Brasil"))
        assertEquals(StoreFilter.MAGALU, StoreFilter.fromText("Magazine Luiza Air Fryer"))
        assertEquals(StoreFilter.KABUM, StoreFilter.fromText("RTX 4060 na KaBuM!"))
    }

    @Test
    fun couponExtraction_parsesValidCodesAndIgnoresNoise() {
        assertEquals("MELI40", DeepWebCrawler.extractCouponCode("Use o cupom: MELI40 para R$ 40 OFF"))
        assertEquals("SHOPEE25", DeepWebCrawler.extractCouponCode("Aplique código SHOPEE25 no checkout"))
        assertNull(DeepWebCrawler.extractCouponCode("Sem cupom necessário, apenas desconto hoje"))
    }

    @Test
    fun discountAndPriceExtraction_parsesBrlFormats() {
        assertEquals(45, DeepWebCrawler.extractDiscountPercent("Super oferta com 45% OFF hoje!"))
        assertEquals("R$ 1.299,90", DeepWebCrawler.extractBrlPrice("Baixou para R$ 1.299,90 à vista"))
    }

    @Test
    fun stableDealId_isDeterministicAndCollisionResistant() {
        val id1 = DeepWebCrawler.stableDealId("mercadolivre", "Air Fryer 4L", "MELI20")
        val id2 = DeepWebCrawler.stableDealId("mercadolivre", "Air Fryer 4L", "MELI20")
        val id3 = DeepWebCrawler.stableDealId("shopee", "Air Fryer 4L", "MELI20")
        assertEquals(id1, id2)
        assertNotEquals(id1, id3)
    }

    @Test
    fun groundingSources_roundTripJson() {
        val sources = listOf(
            GroundingSource("Cuponomia", "https://www.cuponomia.com.br"),
            GroundingSource("Pelando", "https://www.pelando.com.br")
        )
        val encoded = DeepScanOrchestrator.encodeGroundingSources(sources)
        val decoded = DeepScanOrchestrator.decodeGroundingSources(encoded)
        assertEquals(sources, decoded)
    }

    @Test
    fun geminiJsonParser_handlesMarkdownFencesAndArrays() {
        val service = GeminiDeepSearchService()
        val fencedArray = """
            Aqui estão os cupons encontrados:
            ```json
            [
              {
                "title": "Cupom 25% OFF Mercado Livre",
                "description": "Válido acima de R$ 100",
                "storeName": "Mercado Livre",
                "kind": "COUPON",
                "couponCode": "GARANTIDO25",
                "discountLabel": "25% OFF",
                "discountPercent": 25,
                "url": "https://www.mercadolivre.com.br",
                "sourceName": "Cuponomia",
                "verifiedScore": 92
              }
            ]
            ```
        """.trimIndent()

        val result = service.parseGeminiJson(
            rawText = fencedArray,
            groundingSources = emptyList(),
            searchEntryPointHtml = null
        )

        assertEquals(1, result.deals.size)
        assertEquals("GARANTIDO25", result.deals[0].couponCode)
        assertEquals(DealKind.COUPON.value, result.deals[0].kind)
        assertEquals(StoreFilter.MERCADO_LIVRE.key, result.deals[0].storeKey)
    }
}
