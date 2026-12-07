package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CupomRadarDatabase
import com.example.data.model.DealEntity
import com.example.data.model.DeepScanTelemetry
import com.example.data.model.GroundingSource
import com.example.data.model.ScanLogEntity
import com.example.data.model.StoreFilter
import com.example.data.model.WatchlistAlertEntity
import com.example.data.preferences.RadarPreferences
import com.example.data.preferences.UserPreferencesRepository
import com.example.notifications.DealNotificationHelper
import com.example.scanner.DeepScanOrchestrator
import com.example.worker.RadarWorkScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CupomRadarViewModel(application: Application) : AndroidViewModel(application) {

    private val db = CupomRadarDatabase.getInstance(application)
    private val dealDao = db.dealDao()
    private val prefsRepo = UserPreferencesRepository(application)
    private val orchestrator = DeepScanOrchestrator(application)
    private val notificationHelper = DealNotificationHelper(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedStore = MutableStateFlow(StoreFilter.ALL)
    val selectedStore: StateFlow<StoreFilter> = _selectedStore.asStateFlow()

    private val _onlyFavorites = MutableStateFlow(false)
    val onlyFavorites: StateFlow<Boolean> = _onlyFavorites.asStateFlow()

    private val _telemetry = MutableStateFlow(DeepScanTelemetry())
    val telemetry: StateFlow<DeepScanTelemetry> = _telemetry.asStateFlow()

    private val _selectedDeal = MutableStateFlow<DealEntity?>(null)
    val selectedDeal: StateFlow<DealEntity?> = _selectedDeal.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val preferences: StateFlow<RadarPreferences> = prefsRepo.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RadarPreferences())

    val allDeals: StateFlow<List<DealEntity>> = dealDao.observeAllDeals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val coupons: StateFlow<List<DealEntity>> = dealDao.observeCoupons()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val freeShippingCoupons: StateFlow<List<DealEntity>> = allDeals
        .combine(_selectedStore) { deals, _ ->
            deals.filter { deal ->
                val text = "${deal.title} ${deal.description} ${deal.discountLabel} ${deal.couponCode.orEmpty()}".lowercase()
                "frete gr" in text ||
                    "frete zero" in text ||
                    "entrega gr" in text ||
                    "envio gr" in text ||
                    "free shipping" in text ||
                    "frete" in deal.discountLabel.lowercase()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val flashDeals: StateFlow<List<DealEntity>> = dealDao.observeFlashDeals()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredRadarDeals: StateFlow<List<DealEntity>> = combine(
        allDeals,
        searchQuery,
        selectedStore,
        onlyFavorites
    ) { deals, query, store, favOnly ->
        val q = query.trim()
        val ignoreWords = setOf("cupom", "cupons", "desconto", "oferta", "ofertas", "promocao", "promoção", "relampago", "relâmpago", "hoje", "para", "com")
        val terms = q.lowercase().split(Regex("\\s+")).filter { it.length >= 2 && it !in ignoreWords }
        deals.filter { deal ->
            val storeOk = store == StoreFilter.ALL || deal.storeKey == store.key
            val favOk = !favOnly || deal.isFavorite
            val searchable = "${deal.title} ${deal.description} ${deal.storeName} ${deal.couponCode.orEmpty()}".lowercase()
            val queryOk = q.isBlank() || terms.isEmpty() || terms.any { it in searchable }
            storeOk && favOk && queryOk
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val watchlistAlerts: StateFlow<List<WatchlistAlertEntity>> = dealDao.observeWatchlistAlerts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanLogs: StateFlow<List<ScanLogEntity>> = dealDao.observeRecentScanLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestScanLog: StateFlow<ScanLogEntity?> = dealDao.observeLatestScanLog()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val latestGroundingSources: StateFlow<List<GroundingSource>> = combine(latestScanLog) { logs ->
        DeepScanOrchestrator.decodeGroundingSources(logs.firstOrNull()?.groundingSourcesJson)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activeScanJob: Job? = null

    init {
        notificationHelper.ensureChannelsCreated()
        viewModelScope.launch {
            val prefs = prefsRepo.preferencesFlow.first()
            RadarWorkScheduler.syncPeriodicSchedule(
                context = getApplication(),
                enabled = prefs.autoScanEnabled,
                intervalMinutes = prefs.scanIntervalMinutes
            )
            // Kick off initial live internet scan if database has no cached deals yet
            if (dealDao.getAllDealIds().isEmpty()) {
                runDeepScan(query = "", notifyOnNew = false, cancelRunning = false)
            }
        }
    }

    fun updateSearchQuery(value: String) {
        _searchQuery.value = value
    }

    fun selectStore(store: StoreFilter) {
        _selectedStore.value = store
    }

    fun toggleOnlyFavorites() {
        _onlyFavorites.value = !_onlyFavorites.value
    }

    fun openDealSheet(deal: DealEntity) {
        _selectedDeal.value = deal
        if (deal.isNew) {
            viewModelScope.launch { dealDao.markSeen(deal.id) }
        }
    }

    fun openDealById(dealId: String) {
        viewModelScope.launch {
            val found = dealDao.getDealsByIds(listOf(dealId)).firstOrNull()
            if (found != null) {
                _selectedDeal.value = found
            }
        }
    }

    fun dismissDealSheet() {
        _selectedDeal.value = null
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(message: String) {
        _snackbarMessage.value = message
    }

    fun runDeepScan(
        query: String = _searchQuery.value,
        notifyOnNew: Boolean = true,
        cancelRunning: Boolean = true
    ) {
        if (activeScanJob?.isActive == true) {
            if (!cancelRunning) return
            activeScanJob?.cancel()
        }
        activeScanJob = viewModelScope.launch {
            try {
                val effectiveQuery = buildString {
                    append(query.trim())
                    if (query.isBlank() && _selectedStore.value != StoreFilter.ALL) {
                        append(_selectedStore.value.displayName)
                    }
                }
                val outcome = orchestrator.runDeepScan(
                    query = effectiveQuery,
                    notifyOnNew = notifyOnNew,
                    useAiGrounding = true
                ) { state ->
                    _telemetry.value = state
                }

                _snackbarMessage.value = when {
                    outcome.newDealsCount > 0 ->
                        "${outcome.newDealsCount} novas ofertas/cupons descobertos na web!"
                    outcome.aiErrorMessage != null && outcome.totalParsed == 0 ->
                        "Erro na busca profunda: ${outcome.aiErrorMessage}"
                    outcome.aiErrorMessage != null ->
                        "Crawler encontrou ${outcome.totalParsed} itens (IA indisponível: ${outcome.aiErrorMessage})"
                    else ->
                        "Varredura concluída: ${outcome.totalParsed} ofertas verificadas."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep scan failed", e)
                _telemetry.value = _telemetry.value.copy(
                    isScanning = false,
                    lastError = e.localizedMessage ?: "Falha na varredura profunda."
                )
                _snackbarMessage.value = e.localizedMessage ?: "Falha ao vasculhar a web."
            }
        }
    }

    fun scanFreeShippingCoupons(store: StoreFilter) {
        val query = if (store == StoreFilter.ALL) {
            "cupom frete gratis shopee mercado livre amazon magalu aliexpress shein hoje"
        } else {
            "cupom frete gratis ${store.displayName} hoje"
        }
        runDeepScan(query = query, notifyOnNew = true, cancelRunning = true)
    }

    fun toggleFavorite(deal: DealEntity) {
        viewModelScope.launch {
            val next = !deal.isFavorite
            dealDao.updateFavorite(deal.id, next)
            if (_selectedDeal.value?.id == deal.id) {
                _selectedDeal.value = deal.copy(isFavorite = next)
            }
        }
    }

    fun markAllSeen() {
        viewModelScope.launch {
            dealDao.markAllSeen()
        }
    }

    fun addWatchlistAlert(keyword: String, storeKey: String, minDiscount: Int) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            dealDao.insertWatchlistAlert(
                WatchlistAlertEntity(
                    keyword = clean,
                    storeKey = storeKey,
                    minDiscountPercent = minDiscount.coerceIn(5, 80)
                )
            )
            _snackbarMessage.value = "Alerta criado para \"$clean\""
        }
    }

    fun toggleWatchlistAlert(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            dealDao.setWatchlistEnabled(id, enabled)
        }
    }

    fun deleteWatchlistAlert(id: Long) {
        viewModelScope.launch {
            dealDao.deleteWatchlistAlert(id)
        }
    }

    fun setAutoScanEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setAutoScanEnabled(enabled)
            val interval = preferences.value.scanIntervalMinutes
            RadarWorkScheduler.syncPeriodicSchedule(getApplication(), enabled, interval)
        }
    }

    fun setScanIntervalMinutes(minutes: Int) {
        viewModelScope.launch {
            prefsRepo.setScanIntervalMinutes(minutes)
            RadarWorkScheduler.syncPeriodicSchedule(
                getApplication(),
                preferences.value.autoScanEnabled,
                minutes
            )
        }
    }

    fun setNotifyAllNewDiscounts(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotifyAllNewDiscounts(enabled) }
    }

    fun setNotifyCoupons(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotifyCoupons(enabled) }
    }

    fun setNotifyFlashDeals(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setNotifyFlashDeals(enabled) }
    }

    fun setMinNotifyDiscount(percent: Int) {
        viewModelScope.launch { prefsRepo.setMinNotifyDiscount(percent) }
    }

    fun toggleMonitoredStore(storeKey: String) {
        viewModelScope.launch { prefsRepo.toggleMonitoredStore(storeKey) }
    }

    fun triggerBackgroundWorkerScan() {
        RadarWorkScheduler.triggerImmediateBackgroundScan(getApplication(), _searchQuery.value)
        _snackbarMessage.value = "Varredura em segundo plano agendada! Você receberá push se houver novidades."
    }

    fun testPushNotificationFromLatestDeal() {
        val topDeal = allDeals.value.firstOrNull()
        if (topDeal == null) {
            _snackbarMessage.value = "Faça uma varredura primeiro para testar com uma oferta real."
            return
        }
        if (!notificationHelper.hasNotificationPermission()) {
            _snackbarMessage.value = "Conceda permissão de notificações primeiro."
            return
        }
        notificationHelper.notifyDealDiscovered(topDeal)
        _snackbarMessage.value = "Notificação push enviada para ${topDeal.storeName}!"
    }

    companion object {
        private const val TAG = "CupomRadarViewModel"
    }
}
