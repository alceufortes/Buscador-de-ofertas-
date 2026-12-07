package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.DealEntity
import com.example.data.model.DealKind

class DealNotificationHelper(private val context: Context) {

    fun ensureChannelsCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val flashChannel = NotificationChannel(
            CHANNEL_FLASH,
            context.getString(R.string.channel_flash_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_flash_desc)
            enableVibration(true)
        }

        val couponChannel = NotificationChannel(
            CHANNEL_COUPONS,
            context.getString(R.string.channel_coupons_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_coupons_desc)
        }

        val watchlistChannel = NotificationChannel(
            CHANNEL_WATCHLIST,
            context.getString(R.string.channel_watchlist_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_watchlist_desc)
            enableVibration(true)
        }

        manager.createNotificationChannels(listOf(flashChannel, couponChannel, watchlistChannel))
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyDealDiscovered(deal: DealEntity, matchedKeyword: String? = null) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()

        val channelId = when {
            matchedKeyword != null -> CHANNEL_WATCHLIST
            deal.isFlash || deal.kind == DealKind.FLASH_DEAL.value -> CHANNEL_FLASH
            else -> CHANNEL_COUPONS
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DEAL_ID, deal.id)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            deal.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val titlePrefix = when {
            matchedKeyword != null -> "Alerta \"$matchedKeyword\""
            deal.couponCode != null -> "Cupom ${deal.storeName}"
            else -> "Relâmpago ${deal.storeName}"
        }
        val notificationTitle = "$titlePrefix • ${deal.discountLabel}"

        val bodyText = buildString {
            append(deal.title)
            if (!deal.currentPrice.isNullOrBlank()) {
                append(" por ${deal.currentPrice}")
            }
            if (!deal.couponCode.isNullOrBlank()) {
                append(" • Use: ${deal.couponCode}")
            }
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(notificationTitle)
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$bodyText\n${deal.description}"))
            .setPriority(
                if (channelId == CHANNEL_COUPONS) NotificationCompat.PRIORITY_DEFAULT
                else NotificationCompat.PRIORITY_HIGH
            )
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)

        if (!deal.couponCode.isNullOrBlank()) {
            val copyIntent = Intent(context, CouponCopyReceiver::class.java).apply {
                putExtra(CouponCopyReceiver.EXTRA_COUPON_CODE, deal.couponCode)
            }
            val copyPendingIntent = PendingIntent.getBroadcast(
                context,
                deal.couponCode.hashCode(),
                copyIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                android.R.drawable.ic_menu_edit,
                "Copiar ${deal.couponCode}",
                copyPendingIntent
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(deal.id.hashCode(), builder.build())
        }
    }

    fun notifyBatchSummary(newCount: Int, topDeal: DealEntity?) {
        if (!hasNotificationPermission() || newCount <= 0) return
        ensureChannelsCreated()

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "$newCount novos descontos encontrados!"
        val text = topDeal?.let {
            "Destaque: ${it.storeName} (${it.discountLabel}) — ${it.title}"
        } ?: "Toque para ver os novos cupons e ofertas relâmpago no radar."

        val notification = NotificationCompat.Builder(context, CHANNEL_FLASH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(SUMMARY_NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val CHANNEL_FLASH = "cupom_radar_flash"
        const val CHANNEL_COUPONS = "cupom_radar_coupons"
        const val CHANNEL_WATCHLIST = "cupom_radar_watchlist"
        const val EXTRA_DEAL_ID = "extra_deal_id"
        private const val SUMMARY_NOTIFICATION_ID = 9001
    }
}
