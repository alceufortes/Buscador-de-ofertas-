package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DealEntity
import com.example.data.model.StoreFilter
import com.example.ui.components.FlashDealCard
import com.example.ui.components.openExternalUrl

@Composable
fun FlashDealsScreen(
    flashDeals: List<DealEntity>,
    isScanning: Boolean,
    onRefreshFlash: (String) -> Unit,
    onToggleFavorite: (DealEntity) -> Unit,
    onOpenDealSheet: (DealEntity) -> Unit,
    onMonitorDeal: (DealEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var minDiscountFilter by remember { mutableIntStateOf(0) }
    var selectedStore by remember { mutableStateOf(StoreFilter.ALL) }

    val displayed = remember(flashDeals, minDiscountFilter, selectedStore) {
        flashDeals.filter { deal ->
            val storeOk = selectedStore == StoreFilter.ALL || deal.storeKey == selectedStore.key
            val discOk = deal.discountPercent >= minDiscountFilter
            storeOk && discOk
        }.sortedWith(
            compareByDescending<DealEntity> { it.discountPercent }
                .thenByDescending { it.foundAtMillis }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ofertas Relâmpago",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Quedas reais de preço encontradas em tempo real",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = {
                        onRefreshFlash("promocao relampago menor preco hoje mercado livre shopee amazon")
                    },
                    enabled = !isScanning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("flash_refresh_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Minimum Discount Filter
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0 to "Todos", 20 to "20%+ OFF", 35 to "35%+ OFF", 50 to "50%+ OFF").forEach { (pct, label) ->
                    FilterChip(
                        selected = minDiscountFilter == pct,
                        onClick = { minDiscountFilter = pct },
                        label = { Text(label) },
                        modifier = Modifier.testTag("flash_discount_chip_$pct")
                    )
                }
            }
        }

        // Store Filter
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StoreFilter.entries.forEach { store ->
                    FilterChip(
                        selected = selectedStore == store,
                        onClick = { selectedStore = store },
                        label = { Text(store.displayName) },
                        modifier = Modifier.testTag("flash_store_chip_${store.key}")
                    )
                }
            }
        }

        if (displayed.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Nenhuma oferta relâmpago com esse filtro",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Reduza o filtro de desconto ou faça uma nova varredura na web.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                onRefreshFlash("promocao relampago hoje mercado livre shopee amazon")
                            },
                            enabled = !isScanning,
                            modifier = Modifier.testTag("flash_empty_scan_btn")
                        ) {
                            Text(if (isScanning) "Vasculhando…" else "Buscar Relâmpago")
                        }
                    }
                }
            }
        } else {
            items(displayed, key = { it.id }) { deal ->
                FlashDealCard(
                    deal = deal,
                    onOpenDeal = { openExternalUrl(context, deal.url) },
                    onToggleFavorite = { onToggleFavorite(deal) },
                    onMonitorKeyword = { onMonitorDeal(deal) },
                    onInspect = { onOpenDealSheet(deal) }
                )
            }
        }
    }
}
