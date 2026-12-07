package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DealEntity
import com.example.data.model.DealKind
import com.example.data.model.DeepScanTelemetry
import com.example.data.model.GroundingSource
import com.example.data.model.ScanLogEntity
import com.example.data.model.StoreFilter
import com.example.ui.components.CouponTicketCard
import com.example.ui.components.FlashDealCard
import com.example.ui.components.GroundingComplianceBar
import com.example.ui.components.copyCouponToClipboard
import com.example.ui.components.openExternalUrl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RadarScreen(
    deals: List<DealEntity>,
    totalCouponsCount: Int,
    totalFlashCount: Int,
    searchQuery: String,
    selectedStore: StoreFilter,
    onlyFavorites: Boolean,
    telemetry: DeepScanTelemetry,
    latestScanLog: ScanLogEntity?,
    groundingSources: List<GroundingSource>,
    onSearchQueryChange: (String) -> Unit,
    onSelectStore: (StoreFilter) -> Unit,
    onToggleFavoritesFilter: () -> Unit,
    onRunDeepScan: (String) -> Unit,
    onToggleFavorite: (DealEntity) -> Unit,
    onOpenDealSheet: (DealEntity) -> Unit,
    onMonitorDeal: (DealEntity) -> Unit,
    onShowMessage: (String) -> Unit,
    onMarkAllSeen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val quickSuggestions = listOf(
        "Cupom Mercado Livre",
        "Cupom Shopee",
        "Air Fryer",
        "Smartphone",
        "SSD NVMe",
        "Amazon Ofertas"
    )

    val newDealsCount = deals.count { it.isNew }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Hero Radar Banner
        item {
            RadarHeroCard(
                isScanning = telemetry.isScanning,
                totalCoupons = totalCouponsCount,
                totalFlash = totalFlashCount,
                newCount = newDealsCount,
                latestScanLog = latestScanLog,
                onScanNow = {
                    keyboardController?.hide()
                    onRunDeepScan(searchQuery)
                }
            )
        }

        // 2. Deep Web Search Input + Action
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("radar_search_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search_placeholder),
                                maxLines = 1
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("clear_search_btn")
                                ) {
                                    Icon(Icons.Filled.Clear, contentDescription = "Limpar busca")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                keyboardController?.hide()
                                onRunDeepScan(searchQuery)
                            }
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )

                    Button(
                        onClick = {
                            keyboardController?.hide()
                            onRunDeepScan(searchQuery)
                        },
                        enabled = !telemetry.isScanning,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("deep_scan_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        if (telemetry.isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Filled.TravelExplore, contentDescription = "Vasculhar internet")
                        }
                    }
                }

                // Quick Deep-Search Suggestions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickSuggestions.forEachIndexed { idx, suggestion ->
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .testTag("quick_search_chip_$idx"),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                            onClick = {
                                onSearchQueryChange(suggestion)
                                onRunDeepScan(suggestion)
                            }
                        ) {
                            Text(
                                text = suggestion,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // 3. Live Deep Scan Telemetry Banner
        item {
            AnimatedVisibility(visible = telemetry.isScanning) {
                DeepScanProgressCard(telemetry = telemetry)
            }
        }

        // 4. Transparent AI/Crawler Error Banner (if any)
        if (!telemetry.isScanning && !telemetry.lastError.isNullOrBlank()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Busca IA: ${telemetry.lastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // 5. Store Filter Strip + Favorites Toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = onlyFavorites,
                    onClick = onToggleFavoritesFilter,
                    label = { Text("Salvos") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Bookmark,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("filter_favorites_chip")
                )

                StoreFilter.entries.forEach { store ->
                    FilterChip(
                        selected = selectedStore == store,
                        onClick = { onSelectStore(store) },
                        label = { Text(store.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("store_filter_${store.key}")
                    )
                }
            }
        }

        // 6. Section Header with Mark Seen button
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Achados na Internet (${deals.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (newDealsCount > 0) {
                    TextButton(
                        onClick = onMarkAllSeen,
                        modifier = Modifier.testTag("mark_all_seen_btn")
                    ) {
                        Text("Marcar $newDealsCount como vistos")
                    }
                }
            }
        }

        // 7. Grounding Compliance Sources Bar
        if (groundingSources.isNotEmpty() || !latestScanLog?.searchEntryPointHtml.isNullOrBlank()) {
            item {
                GroundingComplianceBar(
                    sources = groundingSources,
                    searchEntryPointHtml = latestScanLog?.searchEntryPointHtml
                )
            }
        }

        // 8. Empty State or Deal Cards
        if (deals.isEmpty() && !telemetry.isScanning) {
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
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Radar,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = stringResource(R.string.empty_deals_title),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.empty_deals_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { onRunDeepScan(searchQuery) },
                            modifier = Modifier.testTag("empty_state_scan_btn")
                        ) {
                            Text(stringResource(R.string.action_deep_scan))
                        }
                    }
                }
            }
        } else {
            items(deals, key = { it.id }) { deal ->
                if (deal.kind == DealKind.COUPON.value || !deal.couponCode.isNullOrBlank()) {
                    CouponTicketCard(
                        deal = deal,
                        onCopyCode = { code ->
                            copyCouponToClipboard(context, code)
                            onShowMessage("Cupom $code copiado!")
                        },
                        onOpenDeal = { openExternalUrl(context, deal.url) },
                        onToggleFavorite = { onToggleFavorite(deal) },
                        onInspect = { onOpenDealSheet(deal) }
                    )
                } else {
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
}

@Composable
private fun RadarHeroCard(
    isScanning: Boolean,
    totalCoupons: Int,
    totalFlash: Int,
    newCount: Int,
    latestScanLog: ScanLogEntity?,
    onScanNow: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radarPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_radar_banner_1796645064060),
                contentDescription = "Radar de cupons e promoções",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xF00B1120),
                                Color(0xCC0B1120),
                                Color(0x660B1120)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = if (isScanning) Color(0xFF10B981).copy(alpha = 0.25f) else Color(0x33FFFFFF),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(if (isScanning) pulseAlpha else 1f)
                                    .clip(CircleShape)
                                    .background(if (isScanning) Color(0xFF34D399) else Color(0xFFFF7A50))
                            )
                            Text(
                                text = if (isScanning) "VARREDURA ATIVA" else "RADAR PROFUNDO",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (latestScanLog != null) {
                        val timeText = SimpleDateFormat("HH:mm", Locale.getDefault())
                            .format(Date(latestScanLog.finishedAtMillis))
                        Text(
                            text = "Atualizado $timeText",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "CupomRadar",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Mercado Livre, Shopee, Amazon, Magalu & toda a web",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFCBD5E1)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatBadge(label = "Cupons", value = totalCoupons.toString())
                        StatBadge(label = "Relâmpago", value = totalFlash.toString())
                        if (newCount > 0) {
                            StatBadge(label = "Novos", value = "+$newCount", highlight = true)
                        }
                    }

                    Surface(
                        onClick = onScanNow,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFFF5722),
                        modifier = Modifier.testTag("hero_scan_now_btn")
                    ) {
                        Text(
                            text = if (isScanning) "Buscando…" else "Vasculhar",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Column {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = if (highlight) Color(0xFF34D399) else Color.White,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF94A3B8)
        )
    }
}

@Composable
private fun DeepScanProgressCard(telemetry: DeepScanTelemetry) {
    val progress = if (telemetry.totalSources > 0) {
        (telemetry.sourcesCompleted.toFloat() / telemetry.totalSources.toFloat()).coerceIn(0.08f, 1f)
    } else 0.2f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = telemetry.activeStep.ifBlank { "Vasculhando fontes da internet…" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "${telemetry.sourcesCompleted}/${telemetry.totalSources}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Text(
                text = "Candidatos coletados até agora: ${telemetry.rawCandidatesFound}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
