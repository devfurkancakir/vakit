package com.vakit.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Kilit ekranında ve bildirim panelinde sıradaki vakte geri sayım.
 *
 * Saniyeleri sistem kendisi sayar (Chronometer), uygulama çalışmaz. Bildirim yalnızca gösterilen
 * şey değişince (kerahat başlayınca, vakit girince) yenilenir. O an uygulama kapatılmış ve alarmı
 * silinmişse bildirim eksi süre göstermek yerine kendiliğinden kalkar; uygulama yeniden
 * çalıştığında (uygulama açılınca, telefon yeniden başlayınca) geri gelir.
 */
object CountdownNotification {
    private const val CHANNEL_ID = "countdown_lock"
    private const val OLD_CHANNEL_ID = "countdown"
    private const val ID = 2 // 1: kıble pusulası
    private const val KERAHAT_COLOR = 0xFFF57C00.toInt() // açık ve koyu panelde okunur turuncu

    /** Aynı içeriği her dakika yeniden göndermemek için son gönderilen. */
    @Volatile private var lastKey: String? = null

    /**
     * Bildirimi gösterir, gerekmiyorsa kaldırır.
     * @return bildirim gösteriliyorsa true: o zaman [Countdown.Info.nextChange] anında yeniden çağrılmalı.
     */
    fun update(context: Context, enabled: Boolean, place: String?, info: Countdown.Info?, exact: Boolean): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!enabled || info == null || !nm.areNotificationsEnabled()) {
            cancel(context)
            return false
        }

        val kerahatLabel = Labels.kerahat(context, info)
        val title = "${Labels.prayerNames(context)[info.nextIndex]} ${info.nextAt.toLocalTime()}"
        // Dil değişince de yeniden gönderilsin: anahtar görünen yazılardan kurulur.
        val key = "${info.nextAt}|$title|$kerahatLabel|$place"
        if (key == lastKey && nm.activeNotifications.any { it.id == ID }) return true

        createChannel(context, nm)

        val sub = SpannableStringBuilder(place ?: "")
        kerahatLabel?.let { kerahat ->
            if (sub.isNotEmpty()) sub.append(" · ")
            // Kerahat girince turuncu; öncesinde yalnızca başlangıç saati.
            if (info.inKerahat) {
                sub.append(kerahat, ForegroundColorSpan(KERAHAT_COLOR), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            } else {
                sub.append(kerahat)
            }
        }

        val nowMs = System.currentTimeMillis()
        val nextAtMs = millis(info.nextAt)
        val rv = RemoteViews(context.packageName, R.layout.notif_countdown)
        rv.setTextViewText(R.id.title, title)
        rv.setTextViewText(R.id.sub, sub)
        rv.setChronometer(R.id.chrono, PrayerUpdater.elapsedBase(info.nextAt), null, true)
        rv.setChronometerCountDown(R.id.chrono, true)

        // Vakit girdiğinde yenilenmezse kalksın. Tam alarm yoksa güncelleme 10 dk'ya kadar gecikebilir.
        val grace = if (exact) 60_000L else 11 * 60_000L

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(title)
            .setContentText(sub)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(rv)
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setTimeoutAfter((nextAtMs - nowMs).coerceAtLeast(0) + grace)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .build()
        nm.notify(ID, notification)
        lastKey = key
        return true
    }

    /**
     * Sessiz (düşük önemli) bildirimleri HyperOS kilit ekranında hiç göstermiyor
     * (SystemUI: hideSilentNotificationsOnLockscreen). Bu yüzden varsayılan önem, ama ses ve
     * titreşim yok. Kanalın önemi sonradan değiştirilemediği için ilk sürümün sessiz kanalı silinir.
     */
    private fun createChannel(context: Context, nm: NotificationManager) {
        if (nm.getNotificationChannel(OLD_CHANNEL_ID) != null) nm.deleteNotificationChannel(OLD_CHANNEL_ID)
        // Aynı kimlikle yeniden oluşturmak yalnızca adı ve açıklamayı günceller: dil değişince ayarlarda da değişir.
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.channel_countdown),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.channel_countdown_desc)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID)
        lastKey = null
    }

    private fun millis(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}
