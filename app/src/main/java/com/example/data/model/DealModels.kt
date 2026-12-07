package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class StoreFilter(
    val key: String,
    val displayName: String,
    val shortCode: String,
    val domainHint: String
) {
    ALL("all", "Todas", "ALL", ""),
    MERCADO_LIVRE("mercadolivre", "Mercado Livre", "ML", "mercadolivre.com.br"),
    SHOPEE("shopee", "Shopee", "SHP", "shopee.com.br"),
    AMAZON("amazon", "Amazon", "AMZ", "amazon.com.br"),
    MAGALU("magalu", "Magalu", "MGL", "magazineluiza.com.br"),
    ALIEXPRESS("aliexpress", "AliExpress", "ALI", "aliexpress.com"),
    KABUM("kabum", "KaBuM!", "KBM", "kabum.com.br"),
    CASAS_BAHIA("casasbahia", "Casas Bahia", "CB", "casasbahia.com.br"),
    SHEIN("shein", "Shein", "SHN", "shein.com");

    companion object {
        val monitoredStores: List<StoreFilter> = entries.filter { it != ALL }

        fun fromText(text: String): StoreFilter {
            val lower = text.lowercase()
            return when {
                "mercado livre" in lower || "mercadolivre" in lower || "meli" in lower || "mlb" in lower -> MERCADO_LIVRE
                "shopee" in lower -> SHOPEE
                "amazon" in lower -> AMAZON
                "magalu" in lower || "magazine luiza" in lower -> MAGALU
                "aliexpress" in lower || "ali express" in lower -> ALIEXPRESS
                "kabum" in lower -> KABUM
                "casas bahia" in lower || "casasbahia" in lower -> CASAS_BAHIA
                "shein" in lower -> SHEIN
                else -> ALL
            }
        }

        fun fromKey(key: String): StoreFilter =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ALL
    }
}

enum class DealKind(val value: String) {
    COUPON("COUPON"),
    FLASH_DEAL("FLASH_DEAL");

    companion object {
        fun fromValue(value: String): DealKind =
            entries.firstOrNull { it.value.equals(value, ignoreCase = true) } ?: FLASH_DEAL
    }
}

@Entity(tableName = "deals")
data class DealEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val storeName: String,
    val storeKey: String,
    val kind: String,
    val couponCode: String?,
    val discountLabel: String,
    val discountPercent: Int,
    val currentPrice: String?,
    val originalPrice: String?,
    val url: String,
    val imageUrl: String?,
    val sourceName: String,
    val sourceDomain: String?,
    val verifiedScore: Int,
    val isFlash: Boolean,
    val isFavorite: Boolean = false,
    val isNew: Boolean = true,
    val foundAtMillis: Long = System.currentTimeMillis(),
    val expiresHint: String? = null
)

@Entity(tableName = "watchlist_alerts")
data class WatchlistAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val keyword: String,
    val storeKey: String = StoreFilter.ALL.key,
    val minDiscountPercent: Int = 15,
    val notifyEnabled: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val lastMatchedCount: Int = 0
)

@Entity(tableName = "scan_logs")
data class ScanLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAtMillis: Long,
    val finishedAtMillis: Long,
    val queryText: String,
    val sourcesChecked: Int,
    val newDealsFound: Int,
    val totalDealsParsed: Int,
    val groundingSourcesJson: String? = null,
    val searchEntryPointHtml: String? = null,
    val status: String,
    val summary: String
)

data class GroundingSource(
    val title: String,
    val uri: String
)

data class DeepScanTelemetry(
    val isScanning: Boolean = false,
    val activeStep: String = "",
    val sourcesCompleted: Int = 0,
    val totalSources: Int = 6,
    val rawCandidatesFound: Int = 0,
    val lastError: String? = null
)
