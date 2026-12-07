package com.example.notifications

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast

class CouponCopyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val code = intent.getStringExtra(EXTRA_COUPON_CODE) ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Cupom CupomRadar", code))
        Toast.makeText(context, "Cupom $code copiado!", Toast.LENGTH_SHORT).show()
    }

    companion object {
        const val EXTRA_COUPON_CODE = "extra_coupon_code"
    }
}
