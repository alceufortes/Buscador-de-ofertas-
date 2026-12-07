package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.DealEntity
import com.example.data.model.ScanLogEntity
import com.example.data.model.WatchlistAlertEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DealDao {
    @Query("SELECT * FROM deals ORDER BY isNew DESC, foundAtMillis DESC, discountPercent DESC")
    fun observeAllDeals(): Flow<List<DealEntity>>

    @Query("SELECT * FROM deals WHERE kind = 'COUPON' OR couponCode IS NOT NULL ORDER BY isNew DESC, foundAtMillis DESC, discountPercent DESC")
    fun observeCoupons(): Flow<List<DealEntity>>

    @Query("SELECT * FROM deals WHERE isFlash = 1 OR kind = 'FLASH_DEAL' ORDER BY isNew DESC, discountPercent DESC, foundAtMillis DESC")
    fun observeFlashDeals(): Flow<List<DealEntity>>

    @Query("SELECT * FROM deals WHERE isFavorite = 1 ORDER BY foundAtMillis DESC")
    fun observeFavoriteDeals(): Flow<List<DealEntity>>

    @Query("SELECT id FROM deals")
    suspend fun getAllDealIds(): List<String>

    @Query("SELECT * FROM deals WHERE id IN (:ids)")
    suspend fun getDealsByIds(ids: List<String>): List<DealEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNewDealsIgnore(deals: List<DealEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeals(deals: List<DealEntity>)

    @Query("UPDATE deals SET isFavorite = :isFavorite WHERE id = :dealId")
    suspend fun updateFavorite(dealId: String, isFavorite: Boolean)

    @Query("UPDATE deals SET isNew = 0 WHERE isNew = 1")
    suspend fun markAllSeen()

    @Query("UPDATE deals SET isNew = 0 WHERE id = :dealId")
    suspend fun markSeen(dealId: String)

    @Query("DELETE FROM deals WHERE foundAtMillis < :cutoffMillis AND isFavorite = 0")
    suspend fun pruneOldDeals(cutoffMillis: Long)

    // Watchlist Alerts
    @Query("SELECT * FROM watchlist_alerts ORDER BY createdAtMillis DESC")
    fun observeWatchlistAlerts(): Flow<List<WatchlistAlertEntity>>

    @Query("SELECT * FROM watchlist_alerts WHERE notifyEnabled = 1")
    suspend fun getActiveWatchlistAlerts(): List<WatchlistAlertEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWatchlistAlert(alert: WatchlistAlertEntity): Long

    @Query("UPDATE watchlist_alerts SET notifyEnabled = :enabled WHERE id = :id")
    suspend fun setWatchlistEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE watchlist_alerts SET lastMatchedCount = lastMatchedCount + :increment WHERE id = :id")
    suspend fun incrementWatchlistMatches(id: Long, increment: Int)

    @Query("DELETE FROM watchlist_alerts WHERE id = :id")
    suspend fun deleteWatchlistAlert(id: Long)

    // Scan Logs
    @Query("SELECT * FROM scan_logs ORDER BY startedAtMillis DESC LIMIT 25")
    fun observeRecentScanLogs(): Flow<List<ScanLogEntity>>

    @Query("SELECT * FROM scan_logs ORDER BY startedAtMillis DESC LIMIT 1")
    fun observeLatestScanLog(): Flow<ScanLogEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertScanLog(log: ScanLogEntity): Long
}
