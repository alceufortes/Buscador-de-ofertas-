package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DealEntity
import com.example.data.model.DeepScanTelemetry
import com.example.data.model.StoreFilter
import com.example.ui.components.CouponTicketCard
import com.example.ui.components.copyCouponToClipboard
import com.example.ui.components.openExternalUrl

@Composable
fun FreeShippingScreen(
    freeShippingDeals: List<DealEntity>,
    telemetry: DeepScanTelemetry,
    onScanFreeShipping: (StoreFilter) -> Unit,
    onToggleFavorite: (DealEntity) -> Unit,
    onOpenDealSheet: (DealEntity) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedStore by remember { mutableStateOf(StoreFilter.ALL) }
    var onlyWithCode by remember { mutableStateOf(false) }

    val displayed = remember(freeShippingDeals, selectedStore, onlyWithCode) {
        freeShippingDeals.filter { deal ->
            val storeOk = selectedStore == StoreFilter.ALL || deal.storeKey == selectedStore.key
            val codeOk = !onlyWithCode || !deal.couponCode.isNullOrBlank()
            storeOk && codeOk
        }.sortedWith(
            compareByDescending<DealEntity> { !it.couponCode.isNullOrBlank() }
                .thenByDescending { it.verifiedScore }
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
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondary,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalShipping,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cupons de Frete Grátis",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Shopee, Mercado Livre, Amazon, Magalu, AliExpress & Shein",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = { onScanFreeShipping(selectedStore) },
                        enabled = !telemetry.isScanning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scan_free_shipping_btn"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        if (telemetry.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onSecondary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Vasculhando cupons de frete grátis…")
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedStore == StoreFilter.ALL) {
                                    "Vasculhar Frete Grátis na Web"
                                } else {
                                    "Buscar Frete Grátis ${selectedStore.displayName}"
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            AnimatedVisibility(visible = telemetry.isScanning) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = telemetry.activeStep.ifBlank { "Buscando cupons de frete grátis…" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = MaterialTheme.colorScheme.secondary
                    )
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
                    selected = onlyWithCode,
                    onClick = { onlyWithCode = !onlyWithCode },
                    label = { Text("Com Código") },
                    leadingIcon = {
                        Icon(Icons.Filled.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    modifier = Modifier.testTag("free_shipping_only_code_chip")
                )

                StoreFilter.entries.forEach { store ->
                    FilterChip(
                        selected = selectedStore == store,
                        onClick = { selectedStore = store },
                        label = { Text(store.displayName) },
                        modifier = Modifier.testTag("free_shipping_store_${store.key}")
                    )
                }
            }
        }

        item {
            Text(
                text = "Frete Grátis Encontrados (${displayed.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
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
                            imageVector = Icons.Filled.LocalShipping,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(42.dp)
                        )
                        Text(
                            text = "Nenhum cupom de frete grátis carregado",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Toque abaixo para varrer a internet em busca de cupons de frete grátis ativos agora.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { onScanFreeShipping(selectedStore) },
                            enabled = !telemetry.isScanning,
                            modifier = Modifier.testTag("free_shipping_empty_scan_btn")
                        ) {
                            Text("Buscar Frete Grátis Agora")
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
