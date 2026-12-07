package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.notifications.DealNotificationHelper
import com.example.scanner.configureAppCheck
import com.example.ui.components.DealDetailBottomSheet
import com.example.ui.components.copyCouponToClipboard
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.CouponsScreen
import com.example.ui.screens.FlashDealsScreen
import com.example.ui.screens.FreeShippingScreen
import com.example.ui.screens.RadarScreen
import com.example.ui.theme.CupomRadarTheme
import com.example.ui.viewmodel.CupomRadarViewModel

const val ROUTE_RADAR = "radar"
const val ROUTE_COUPONS = "coupons"
const val ROUTE_FREE_SHIPPING = "free_shipping"
const val ROUTE_FLASH_DEALS = "flash_deals"
const val ROUTE_ALERTS = "alerts"

private data class RadarNavItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    RadarNavItem(
        route = ROUTE_RADAR,
        labelRes = R.string.nav_radar,
        selectedIcon = Icons.Filled.Radar,
        unselectedIcon = Icons.Outlined.Radar,
        testTag = "nav_tab_radar"
    ),
    RadarNavItem(
        route = ROUTE_COUPONS,
        labelRes = R.string.nav_coupons,
        selectedIcon = Icons.Filled.ConfirmationNumber,
        unselectedIcon = Icons.Outlined.ConfirmationNumber,
        testTag = "nav_tab_coupons"
    ),
    RadarNavItem(
        route = ROUTE_FREE_SHIPPING,
        labelRes = R.string.nav_free_shipping,
        selectedIcon = Icons.Filled.LocalShipping,
        unselectedIcon = Icons.Outlined.LocalShipping,
        testTag = "nav_tab_free_shipping"
    ),
    RadarNavItem(
        route = ROUTE_FLASH_DEALS,
        labelRes = R.string.nav_flash_deals,
        selectedIcon = Icons.Filled.Bolt,
        unselectedIcon = Icons.Outlined.Bolt,
        testTag = "nav_tab_flash_deals"
    ),
    RadarNavItem(
        route = ROUTE_ALERTS,
        labelRes = R.string.nav_alerts,
        selectedIcon = Icons.Filled.NotificationsActive,
        unselectedIcon = Icons.Outlined.Notifications,
        testTag = "nav_tab_alerts"
    )
)

class MainActivity : ComponentActivity() {

    private val viewModel: CupomRadarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val initialDealId = intent?.getStringExtra(DealNotificationHelper.EXTRA_DEAL_ID)

        setContent {
            CupomRadarTheme {
                CupomRadarApp(
                    viewModel = viewModel,
                    initialDealId = initialDealId
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(DealNotificationHelper.EXTRA_DEAL_ID)?.let { dealId ->
            viewModel.openDealById(dealId)
        }
    }
}

@Composable
fun CupomRadarApp(
    viewModel: CupomRadarViewModel,
    initialDealId: String? = null
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_RADAR

    val radarDeals by viewModel.filteredRadarDeals.collectAsStateWithLifecycle()
    val coupons by viewModel.coupons.collectAsStateWithLifecycle()
    val freeShippingCoupons by viewModel.freeShippingCoupons.collectAsStateWithLifecycle()
    val flashDeals by viewModel.flashDeals.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedStore by viewModel.selectedStore.collectAsStateWithLifecycle()
    val onlyFavorites by viewModel.onlyFavorites.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val latestScanLog by viewModel.latestScanLog.collectAsStateWithLifecycle()
    val groundingSources by viewModel.latestGroundingSources.collectAsStateWithLifecycle()
    val watchlistAlerts by viewModel.watchlistAlerts.collectAsStateWithLifecycle()
    val scanLogs by viewModel.scanLogs.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val selectedDeal by viewModel.selectedDeal.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(initialDealId) {
        if (!initialDealId.isNullOrBlank()) {
            viewModel.openDealById(initialDealId)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    val newDealsBadgeCount = remember(radarDeals) {
        radarDeals.count { it.isNew }
    }

    val navigateTo: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    NavTabIcon(
                                        item = item,
                                        selected = selected,
                                        newCount = newDealsBadgeCount,
                                        freeShippingCount = freeShippingCoupons.size,
                                        watchlistCount = watchlistAlerts.count { it.notifyEnabled }
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item.route) },
                                modifier = Modifier.testTag(item.testTag),
                                icon = {
                                    NavTabIcon(
                                        item = item,
                                        selected = selected,
                                        newCount = newDealsBadgeCount,
                                        freeShippingCount = freeShippingCoupons.size,
                                        watchlistCount = watchlistAlerts.count { it.notifyEnabled }
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_RADAR
                    ) {
                        composable(ROUTE_RADAR) {
                            RadarScreen(
                                deals = radarDeals,
                                totalCouponsCount = coupons.size,
                                totalFlashCount = flashDeals.size,
                                searchQuery = searchQuery,
                                selectedStore = selectedStore,
                                onlyFavorites = onlyFavorites,
                                telemetry = telemetry,
                                latestScanLog = latestScanLog,
                                groundingSources = groundingSources,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onSelectStore = viewModel::selectStore,
                                onToggleFavoritesFilter = viewModel::toggleOnlyFavorites,
                                onRunDeepScan = { q -> viewModel.runDeepScan(q, notifyOnNew = true) },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenDealSheet = viewModel::openDealSheet,
                                onMonitorDeal = { deal ->
                                    val keyword = deal.title.split(" ").take(3).joinToString(" ")
                                    viewModel.addWatchlistAlert(keyword, deal.storeKey, 15)
                                },
                                onShowMessage = viewModel::postMessage,
                                onMarkAllSeen = viewModel::markAllSeen
                            )
                        }

                        composable(ROUTE_COUPONS) {
                            CouponsScreen(
                                coupons = coupons,
                                isScanning = telemetry.isScanning,
                                onRefreshCoupons = { q -> viewModel.runDeepScan(q, notifyOnNew = true) },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenDealSheet = viewModel::openDealSheet,
                                onShowMessage = viewModel::postMessage
                            )
                        }

                        composable(ROUTE_FREE_SHIPPING) {
                            FreeShippingScreen(
                                freeShippingDeals = freeShippingCoupons,
                                telemetry = telemetry,
                                onScanFreeShipping = viewModel::scanFreeShippingCoupons,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenDealSheet = viewModel::openDealSheet,
                                onShowMessage = viewModel::postMessage
                            )
                        }

                        composable(ROUTE_FLASH_DEALS) {
                            FlashDealsScreen(
                                flashDeals = flashDeals,
                                isScanning = telemetry.isScanning,
                                onRefreshFlash = { q -> viewModel.runDeepScan(q, notifyOnNew = true) },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onOpenDealSheet = viewModel::openDealSheet,
                                onMonitorDeal = { deal ->
                                    val keyword = deal.title.split(" ").take(3).joinToString(" ")
                                    viewModel.addWatchlistAlert(keyword, deal.storeKey, 20)
                                }
                            )
                        }

                        composable(ROUTE_ALERTS) {
                            AlertsScreen(
                                preferences = preferences,
                                watchlistAlerts = watchlistAlerts,
                                scanLogs = scanLogs,
                                onSetAutoScan = viewModel::setAutoScanEnabled,
                                onSetIntervalMinutes = viewModel::setScanIntervalMinutes,
                                onSetNotifyAllNew = viewModel::setNotifyAllNewDiscounts,
                                onSetNotifyCoupons = viewModel::setNotifyCoupons,
                                onSetNotifyFlash = viewModel::setNotifyFlashDeals,
                                onSetMinDiscount = viewModel::setMinNotifyDiscount,
                                onToggleMonitoredStore = viewModel::toggleMonitoredStore,
                                onAddWatchlistAlert = viewModel::addWatchlistAlert,
                                onToggleWatchlistAlert = viewModel::toggleWatchlistAlert,
                                onDeleteWatchlistAlert = viewModel::deleteWatchlistAlert,
                                onTriggerBackgroundScan = viewModel::triggerBackgroundWorkerScan,
                                onTestPushNotification = viewModel::testPushNotificationFromLatestDeal,
                                onShowMessage = viewModel::postMessage
                            )
                        }
                    }
                }
            }
        }
    }

    selectedDeal?.let { deal ->
        DealDetailBottomSheet(
            deal = deal,
            onDismiss = viewModel::dismissDealSheet,
            onCopyCode = { code ->
                copyCouponToClipboard(context, code)
                viewModel.postMessage("Cupom $code copiado!")
            },
            onToggleFavorite = { viewModel.toggleFavorite(deal) },
            onMonitorProduct = {
                val keyword = deal.title.split(" ").take(3).joinToString(" ")
                viewModel.addWatchlistAlert(keyword, deal.storeKey, 15)
                viewModel.dismissDealSheet()
            }
        )
    }
}

@Composable
private fun NavTabIcon(
    item: RadarNavItem,
    selected: Boolean,
    newCount: Int,
    freeShippingCount: Int,
    watchlistCount: Int
) {
    val badgeValue = when (item.route) {
        ROUTE_RADAR -> newCount.takeIf { it > 0 }
        ROUTE_FREE_SHIPPING -> freeShippingCount.takeIf { it > 0 }
        ROUTE_ALERTS -> watchlistCount.takeIf { it > 0 }
        else -> null
    }
    val icon = if (selected) item.selectedIcon else item.unselectedIcon
    if (badgeValue != null) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (badgeValue > 99) "99+" else badgeValue.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(item.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(item.labelRes))
    }
}
