package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.ScanLogEntity
import com.example.data.model.StoreFilter
import com.example.data.model.WatchlistAlertEntity
import com.example.data.preferences.RadarPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AlertsScreen(
    preferences: RadarPreferences,
    watchlistAlerts: List<WatchlistAlertEntity>,
    scanLogs: List<ScanLogEntity>,
    onSetAutoScan: (Boolean) -> Unit,
    onSetIntervalMinutes: (Int) -> Unit,
    onSetNotifyAllNew: (Boolean) -> Unit,
    onSetNotifyCoupons: (Boolean) -> Unit,
    onSetNotifyFlash: (Boolean) -> Unit,
    onSetMinDiscount: (Int) -> Unit,
    onToggleMonitoredStore: (String) -> Unit,
    onAddWatchlistAlert: (String, String, Int) -> Unit,
    onToggleWatchlistAlert: (Long, Boolean) -> Unit,
    onDeleteWatchlistAlert: (Long) -> Unit,
    onTriggerBackgroundScan: () -> Unit,
    onTestPushNotification: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var hasNotifPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
        onShowMessage(
            if (granted) "Notificações push ativadas!"
            else "Permissão negada. Ative nas configurações do sistema para receber alertas."
        )
    }

    var newKeyword by remember { mutableStateOf("") }
    var newAlertStore by remember { mutableStateOf(StoreFilter.ALL) }
    var newAlertMinDiscount by remember { mutableIntStateOf(20) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Radar Push & Alertas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Monitoramento automático em segundo plano com notificações push",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 1. Push Notification Permission Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (hasNotifPermission) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)
                    } else {
                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)
                    }
                ),
                border = BorderStroke(
                    1.dp,
                    if (hasNotifPermission) MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (hasNotifPermission) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                            contentDescription = null,
                            tint = if (hasNotifPermission) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasNotifPermission) "Notificações Push Ativadas" else "Permissão de Push Necessária",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (hasNotifPermission) {
                                    "Você será notificado sempre que um novo cupom ou promoção relâmpago surgir."
                                } else {
                                    "Autorize o app a enviar alertas na barra de notificações quando achar descontos."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("grant_notifications_btn")
                            ) {
                                Text(stringResource(R.string.action_enable_notifications))
                            }
                        } else {
                            OutlinedButton(
                                onClick = onTestPushNotification,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("test_push_btn")
                            ) {
                                Text("Testar Push")
                            }
                            Button(
                                onClick = onTriggerBackgroundScan,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("trigger_bg_scan_btn")
                            ) {
                                Text("Varrer em 2º Plano")
                            }
                        }
                    }
                }
            }
        }

        // 2. Background Scanner Settings
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Varredura Automática (WorkManager)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Vasculha a internet mesmo com o app fechado",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferences.autoScanEnabled,
                            onCheckedChange = onSetAutoScan,
                            modifier = Modifier.testTag("auto_scan_switch")
                        )
                    }

                    Text(
                        text = "Frequência do radar",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15 to "15 min", 30 to "30 min", 60 to "1 hora", 180 to "3 horas").forEach { (mins, label) ->
                            FilterChip(
                                selected = preferences.scanIntervalMinutes == mins,
                                onClick = { onSetIntervalMinutes(mins) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("interval_chip_$mins")
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Notificar todo novo desconto encontrado", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = preferences.notifyAllNewDiscounts,
                            onCheckedChange = onSetNotifyAllNew,
                            modifier = Modifier.testTag("notify_all_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Alertar novos cupons", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = preferences.notifyCoupons,
                            onCheckedChange = onSetNotifyCoupons,
                            modifier = Modifier.testTag("notify_coupons_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Alertar promoções relâmpago", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = preferences.notifyFlashDeals,
                            onCheckedChange = onSetNotifyFlash,
                            modifier = Modifier.testTag("notify_flash_switch")
                        )
                    }

                    Column {
                        Text(
                            text = "Desconto mínimo para push: ${preferences.minNotifyDiscount}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = preferences.minNotifyDiscount.toFloat(),
                            onValueChange = { onSetMinDiscount((it / 5f).roundToInt() * 5) },
                            valueRange = 5f..70f,
                            modifier = Modifier.testTag("min_discount_slider")
                        )
                    }

                    Text(
                        text = "Lojas monitoradas",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StoreFilter.monitoredStores.forEach { store ->
                            val active = store.key in preferences.monitoredStoreKeys
                            FilterChip(
                                selected = active,
                                onClick = { onToggleMonitoredStore(store.key) },
                                label = { Text(store.displayName) },
                                modifier = Modifier.testTag("monitored_store_${store.key}")
                            )
                        }
                    }
                }
            }
        }

        // 3. Watchlist Creator
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Monitorar Produto ou Cupom Específico",
                        style = MaterialTheme.typography.titleSmall
                    )
                    OutlinedTextField(
                        value = newKeyword,
                        onValueChange = { newKeyword = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("watchlist_keyword_input"),
                        placeholder = { Text("Ex: RTX 4060, iPhone 15, Cupom Shopee…") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StoreFilter.entries.forEach { store ->
                            FilterChip(
                                selected = newAlertStore == store,
                                onClick = { newAlertStore = store },
                                label = { Text(store.displayName) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Desconto mínimo: $newAlertMinDiscount%",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                if (newKeyword.isNotBlank()) {
                                    onAddWatchlistAlert(newKeyword, newAlertStore.key, newAlertMinDiscount)
                                    newKeyword = ""
                                }
                            },
                            enabled = newKeyword.isNotBlank(),
                            modifier = Modifier.testTag("add_watchlist_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Monitorar")
                        }
                    }
                }
            }
        }

        // 4. Active Watchlist Items
        item {
            Text(
                text = "Palavras Monitoradas (${watchlistAlerts.size})",
                style = MaterialTheme.typography.titleMedium
            )
        }

        if (watchlistAlerts.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer
                ) {
                    Text(
                        text = "Nenhum alerta específico ainda. Adicione um produto acima ou toque no sino de qualquer oferta.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(watchlistAlerts, key = { it.id }) { alert ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = alert.keyword,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            val storeName = StoreFilter.fromKey(alert.storeKey).displayName
                            Text(
                                text = "$storeName • Min ${alert.minDiscountPercent}% • ${alert.lastMatchedCount} achados",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = alert.notifyEnabled,
                                onCheckedChange = { onToggleWatchlistAlert(alert.id, it) }
                            )
                            IconButton(
                                onClick = { onDeleteWatchlistAlert(alert.id) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("delete_watchlist_${alert.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Remover alerta ${alert.keyword}",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Recent Scan History Logs
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    text = "Histórico de Varreduras (${scanLogs.size})",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }

        if (scanLogs.isEmpty()) {
            item {
                Text(
                    text = "As execuções do radar aparecerão aqui.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(scanLogs.take(8), key = { it.id }) { log ->
                val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Radar,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = log.queryText,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Text(
                                text = dateFmt.format(Date(log.finishedAtMillis)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${log.sourcesChecked} fontes • ${log.newDealsFound} novos • ${log.totalDealsParsed} total (${log.status})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = log.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
