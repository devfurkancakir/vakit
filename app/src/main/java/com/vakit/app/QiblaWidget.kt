package com.vakit.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import kotlin.math.roundToInt

/**
 * Boştayken hiçbir şey hesaplamaz: sadece kayıtlı konumdan bulunan sabit kıble açısını yazar.
 * Dokununca [QiblaService] sensörleri kısa süreliğine açar ve oku döndürür.
 */
class QiblaWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) =
        refresh(context)

    companion object {
        private const val DIAL_COLOR = 0xFFFFFFFF.toInt()
        private const val ALIGNED_COLOR = 0xFF4CAF50.toInt()

        fun refresh(context: Context) {
            if (QiblaService.running) showRunning(context) else showIdle(context, null)
        }

        fun showIdle(context: Context, message: String?) = render(context, running = false, message)

        fun showRunning(context: Context) = render(context, running = true, message = null)

        private fun render(context: Context, running: Boolean, message: String?) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = ids(context, mgr)
            if (ids.isNotEmpty()) mgr.updateAppWidget(ids, build(context, running, message))
        }

        private fun build(context: Context, running: Boolean, message: String?): RemoteViews {
            val rv = RemoteViews(context.packageName, R.layout.widget_qibla)
            // Widget'a dokunma, Android 12+ arka plan kısıtına rağmen ön plan servisi başlatmaya izin verir.
            val pi = PendingIntent.getForegroundService(
                context,
                if (running) 2 else 1,
                Intent(context, QiblaService::class.java)
                    .setAction(if (running) QiblaService.ACTION_STOP else QiblaService.ACTION_START),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            rv.setOnClickPendingIntent(R.id.button, pi)
            rv.setOnClickPendingIntent(R.id.dial_frame, pi)
            rv.setTextViewText(R.id.button, context.getString(if (running) R.string.stop else R.string.show_qibla))
            rv.setContentDescription(R.id.needle, context.getString(R.string.qibla_needle_desc))

            if (running) {
                rv.setViewVisibility(R.id.needle, View.VISIBLE)
                rv.setViewVisibility(R.id.center, View.GONE)
                rv.setTextViewText(R.id.status, context.getString(R.string.qibla_finding))
            } else {
                val loc = Store(context).location()
                rv.setViewVisibility(R.id.needle, View.INVISIBLE)
                rv.setViewVisibility(R.id.center, View.VISIBLE)
                rv.setTextViewText(
                    R.id.center,
                    if (loc == null) "?" else "${Qibla.bearing(loc[0], loc[1]).roundToInt()}°",
                )
                rv.setTextViewText(
                    R.id.status,
                    message ?: context.getString(
                        if (loc == null) R.string.qibla_widget_no_location else R.string.qibla_widget_hint,
                    ),
                )
            }
            return rv
        }

        /**
         * Yalnızca oku döndüren küçük, kısmi güncelleme. [status] yalnızca değiştiğinde gelir; o zaman
         * yazı ve kadran rengi de güncellenir (kıbleye dönülünce kadran yeşil olur).
         */
        fun pushNeedle(context: Context, level: Int, status: String?, aligned: Boolean) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = ids(context, mgr)
            if (ids.isEmpty()) return
            val rv = RemoteViews(context.packageName, R.layout.widget_qibla)
            rv.setInt(R.id.needle, "setImageLevel", level)
            if (status != null) {
                rv.setInt(R.id.dial, "setColorFilter", if (aligned) ALIGNED_COLOR else DIAL_COLOR)
                rv.setTextViewText(R.id.status, status)
            }
            mgr.partiallyUpdateAppWidget(ids, rv)
        }

        private fun ids(context: Context, mgr: AppWidgetManager): IntArray =
            mgr.getAppWidgetIds(ComponentName(context, QiblaWidget::class.java))
    }
}
