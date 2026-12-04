package com.vakit.app

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Açılış, güncelleme, saat/saat dilimi değişimi, tam alarm izni değişimi: alarmı yeniden kur.
 * Dil değişimi (telefonun ya da Android 13+ ayarlarında yalnızca bu uygulamanın): widget'lar yeni dille
 * hemen yeniden çizilsin; yoksa uygulama açılana ya da sıradaki vakte kadar eski dilde kalıyorlardı.
 */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        PrayerUpdater.updateAll(context)
        QiblaWidget.refresh(context)
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_LOCALE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}
