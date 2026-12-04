package com.vakit.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** 2×2 vakit widget'ı: "İkindiye" ("Until Asr") üstte, ortada dev geri sayım, altında altı vakit. */
class PrayerBigWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        PrayerUpdater.updateAll(context)

    // Son widget kalktı: bildirim açık değilse alarm da iptal edilir.
    override fun onDisabled(context: Context) = PrayerUpdater.updateAll(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == PrayerUpdater.ACTION_TICK) PrayerUpdater.updateAll(context)
    }
}

/**
 * Güç politikası: sistemin periyodik güncellemesi yok (updatePeriodMillis=0). Kalan sürenin
 * saniyelerini ana ekran ve bildirim kendisi sayar (Chronometer); uygulama yalnızca gösterilen şey
 * değişince çalışır: vakit girince, kerahat başlayınca ve (widget'taki tarih için) gece yarısı.
 * Bunlar cihazı UYANDIRMAYAN (RTC) tek bir alarmla yapılır: ekran kapalıyken bekler, açılınca
 * teslim edilir. Kaç widget olursa olsun alarm tektir.
 *  - Tam alarm izni varsa: tam o dakikada.
 *  - İzin yoksa: sistem 10 dk'ya kadar geciktirebilir; o arada geri sayım eksiye düşebilir.
 * Sistem uygulamayı zorla kapatırsa alarm silinir ve widget uygulama yeniden açılana kadar eskide
 * kalır. HyperOS bunu ekran kilitlenince yapabiliyor; uygulamanın pil kısıtlaması kaldırılıp otomatik
 * başlatması açılmalı.
 */
object PrayerUpdater {
    const val ACTION_TICK = "com.vakit.app.TICK"

    /** Bir güncellemede widget'ların ve bildirimin paylaştığı veri. */
    private class State(
        val place: Store.Place?,
        val now: LocalDateTime,
        /** Bugünün vakitleri. Liste gece yarısına kadar hep bugünü gösterir (Diyanet sitesiyle aynı). */
        val times: List<LocalTime>?,
        /** Bugünün listesinde sıradaki vakit; yatsıdan sonra -1 (vurgu yok). */
        val next: Int,
        /** Sıradaki vakit (yatsıdan sonra yarının imsakı) ve kalan süre. */
        val info: Countdown.Info?,
        val exact: Boolean,
    )

    private val COLS = intArrayOf(R.id.col0, R.id.col1, R.id.col2, R.id.col3, R.id.col4, R.id.col5)
    private val NAMES = intArrayOf(R.id.name0, R.id.name1, R.id.name2, R.id.name3, R.id.name4, R.id.name5)
    private val TIMES = intArrayOf(R.id.time0, R.id.time1, R.id.time2, R.id.time3, R.id.time4, R.id.time5)
    private const val AMBER = 0xFFFFD54F.toInt()

    fun updateAll(context: Context) {
        val mgr = AppWidgetManager.getInstance(context)
        val ids = mgr.getAppWidgetIds(ComponentName(context, PrayerBigWidget::class.java))
        val store = Store(context)
        val notify = store.countdownNotification
        if (ids.isEmpty() && !notify) {
            cancelAlarm(context)
            CountdownNotification.cancel(context)
            return
        }

        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val times = store.times(today)
        val s = State(
            place = store.place(),
            now = now,
            times = times,
            next = times?.indexOfFirst { it.isAfter(now.toLocalTime()) } ?: -1,
            info = times?.let { Countdown.info(now, it, store.times(today.plusDays(1))) },
            exact = canExact(context),
        )
        if (ids.isNotEmpty()) mgr.updateAppWidget(ids, build(context, s))
        val shown = CountdownNotification.update(context, notify, s.place?.label, s.info, s.exact)

        // Bir sonraki güncelleme: gösterilenin değiştiği an (vakit girişi, kerahat başlangıcı); widget
        // varsa tarih için en geç gece yarısı. Veri hiç yoksa alarm yok: indirme bitince zaten güncellenir.
        val midnight = today.plusDays(1).atStartOfDay()
        val widgetAt = if (ids.isEmpty() || times == null) null else minOf(s.info?.nextChange ?: midnight, midnight)
        val notifyAt = if (shown) s.info?.nextChange else null
        schedule(context, listOfNotNull(widgetAt, notifyAt).minOrNull(), s.exact)

        if (s.place != null) FetchJob.scheduleIfNeeded(context, store, today)
    }

    private fun build(context: Context, s: State): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_prayer_big)
        rv.setOnClickPendingIntent(
            R.id.root,
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
        val info = s.info
        // Kerahat sol üstte yer adının yerinde, turuncu.
        val kerahat = info?.let { Labels.kerahat(context, it) }
        rv.setTextViewText(R.id.place, kerahat?.let(::amber) ?: s.place?.label ?: context.getString(R.string.app_name))
        rv.setTextViewText(
            R.id.date,
            when {
                s.times != null -> Labels.dayMonth(context, s.now.toLocalDate())
                s.place == null -> context.getString(R.string.widget_pick_district)
                else -> context.getString(R.string.widget_downloading)
            },
        )
        // Vakit adları da koddan: widget'ın tüm yazıları uygulamanın o anki dilinde olsun.
        val names = Labels.prayerNames(context)
        for (i in 0 until Countdown.COUNT) {
            rv.setTextViewText(NAMES[i], names[i])
            rv.setTextViewText(TIMES[i], s.times?.get(i)?.toString() ?: "--:--")
            rv.setInt(COLS[i], "setBackgroundResource", if (i == s.next) R.drawable.bg_highlight else 0)
        }

        rv.setTextViewText(R.id.next_label, info?.let { Labels.nextLabel(context, it.nextIndex) } ?: "")
        // Saniyeleri ana ekran kendisi sayar. Veri yokken sayaç yerine aynı görünüşte düz yazı çıkar.
        if (info != null) {
            rv.setChronometer(R.id.countdown, elapsedBase(info.nextAt), null, true)
            rv.setChronometerCountDown(R.id.countdown, true)
        }
        rv.setViewVisibility(R.id.countdown, if (info == null) View.GONE else View.VISIBLE)
        rv.setViewVisibility(R.id.hero_text, if (info == null) View.VISIBLE else View.GONE)
        return rv
    }

    private fun amber(text: String): CharSequence =
        SpannableStringBuilder().append(text, ForegroundColorSpan(AMBER), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    /** [at] anının Chronometer tabanı, açılıştan beri geçen süre cinsinden. Saat elle değişirse SystemReceiver yeniden kurar. */
    fun elapsedBase(at: LocalDateTime): Long =
        SystemClock.elapsedRealtime() +
            (at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() - System.currentTimeMillis())

    fun cancelAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(tickIntent(context))
    }

    private fun tickIntent(context: Context) = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, PrayerBigWidget::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun canExact(context: Context) =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    private fun schedule(context: Context, at: LocalDateTime?, exact: Boolean) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = tickIntent(context)
        if (at == null) {
            am.cancel(pi)
            return
        }
        val t = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1_000
        if (exact) {
            am.setExact(AlarmManager.RTC, t, pi)
        } else {
            // Tam alarm izni yoksa: en fazla 10 dk gecikebilen pencere (yine uyandırmaz).
            am.setWindow(AlarmManager.RTC, t, 10 * 60_000L, pi)
        }
    }
}
