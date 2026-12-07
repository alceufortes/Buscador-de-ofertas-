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
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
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
import com.example.ui.components.CouponTicketCard
import com.example.ui.components.copyCouponToClipboard
import com.example.ui.components.openExternalUrl

@Composable
fun CouponsScreen(
    coupons: List<DealEntity>,
    isScanning: Boolean,
    onRefreshCoupons: (String) -> Unit,
    onToggleFavorite: (DealEntity) -> Unit,
    onOpenDealSheet: (DealEntity) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedStore by remember { mutableStateOf(StoreFilter.ALL) }
    var sortByDiscount by remember { mutableStateOf(true) }

    val displayed = remember(coupons, selectedStore, sortByDiscount) {
        val filtered = if (selectedStore == StoreFilter.ALL) {
            coupons
        } else {
            coupons.filter { it.storeKey == selectedStore.key }
        }
        if (sortByDiscount) {
            filtered.sortedWith(
                compareByDescending<DealEntity> { !it.couponCode.isNullOrBlank() }
                    .thenByDescending { it.discountPercent }
                    .thenByDescending { it.foundAtMillis }
            )
        } else {
            filtered.sortedByDescending { it.foundAtMillis }
        }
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
                        text = "Central de Cupons",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Mercado Livre, Shopee, Amazon e grandes lojas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = {
                        val query = if (selectedStore == StoreFilter.ALL) {
                            "cupons ativos mercado livre shopee amazon magalu hoje"
                        } else {
                            "cupons ativos ${selectedStore.displayName} hoje"
                        }
                        onRefreshCoupons(query)
                    },
                    enabled = !isScanning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("coupons_refresh_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = sortByDiscount,
                    onClick = { sortByDiscount = !sortByDiscount },
                    label = { Text(if (sortByDiscount) "Maior Desconto" else "Mais Recentes") },
                    leadingIcon = {
                        Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("coupons_sort_chip")
                )

                StoreFilter.entries.forEach { store ->
                    FilterChip(
                        selected = selectedStore == store,
                        onClick = { selectedStore = store },
                        label = { Text(store.displayName) },
                        modifier = Modifier.testTag("coupons_store_chip_${store.key}")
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
                            imageVector = Icons.Filled.ConfirmationNumber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Nenhum cupom para ${selectedStore.displayName}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Toque abaixo para buscar cupons ativos na internet agora.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = {
                                val query = if (selectedStore == StoreFilter.ALL) {
                                    "cupom mercado livre shopee hoje"
                                } else {
                                    "cupom desconto ${selectedStore.displayName} hoje"
                                }
                                onRefreshCoupons(query)
                            },
                            enabled = !isScanning,
                            modifier = Modifier.testTag("coupons_empty_scan_btn")
                        ) {
                            Text(if (isScanning) "Vasculhando…" else "Buscar Cupons Agora")
                        }
                    }
                }
            }
        } else {
            items(displayed, key = { it.id }) { coupon ->
                CouponTicketCard(
                    deal = coupon,
                    onCopyCode = { code ->
                        copyCouponToClipboard(context, code)
                        onShowMessage("Cupom $code copiado!")
                    },
                    onOpenDeal = { openExternalUrl(context, coupon.url) },
                    onToggleFavorite = { onToggleFavorite(coupon) },
                    onInspect = { onOpenDealSheet(coupon) }
                )
            }
        }
    }
}
