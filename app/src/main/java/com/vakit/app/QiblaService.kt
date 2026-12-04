package com.vakit.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Kıble pusulası. Sadece widget'taki düğmeyle başlar; şu durumlardan biri olunca kendini kapatır:
 * [AUTO_STOP_MS] doldu, ekran kapandı, "Durdur"a basıldı. Kapalıyken hiçbir sensör dinlenmez.
 */
class QiblaService : Service(), SensorEventListener {

    companion object {
        const val ACTION_START = "com.vakit.app.QIBLA_START"
        const val ACTION_STOP = "com.vakit.app.QIBLA_STOP"

        @Volatile
        var running = false
            private set

        private const val AUTO_STOP_MS = 60_000L
        private const val NOTIF_ID = 1
        private const val CHANNEL_ID = "qibla"
        private const val MIN_INTERVAL_MS = 80L // widget'a en fazla ~12 kare/sn
        private const val MIN_STEP_DEG = 1.5 // bundan küçük oynamalar gönderilmez
        private const val ALIGNED_DEG = 5.0
        private const val SMOOTH = 0.3
        private const val TAG = "VakitQibla"
    }

    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopCompass() }
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = stopCompass()
    }

    private val rot = FloatArray(9)

    // Teşhis (yalnızca debug APK): yön değerlerini logcat'e yazar.
    private val diag by lazy { applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 }
    private val rotAm = FloatArray(9)
    private val grav = FloatArray(3)
    private val geomag = FloatArray(3)
    private var lastDiagAt = 0L
    private var qibla = 0.0
    private var declinationRad = 0.0
    private var sinAvg = 0.0
    private var cosAvg = 0.0
    private var hasAvg = false
    private var lastNeedle = Double.NaN
    private var lastPushAt = 0L
    private var lastStatus: String? = null
    private var lowAccuracy = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // startForegroundService ile çağrıldık: durduracak olsak bile önce bu şart.
        goForeground()

        if (intent?.action != ACTION_START) {
            stopCompass()
            return START_NOT_STICKY
        }
        if (running) {
            restartTimer()
            return START_NOT_STICKY
        }

        val loc = Store(this).location() ?: return fail(getString(R.string.qibla_need_location))
        val sm = getSystemService(SensorManager::class.java)
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
            ?: return fail(getString(R.string.qibla_no_sensor))

        qibla = Qibla.bearing(loc[0], loc[1])
        // Sensör manyetik kuzeyi verir; kıble açısı gerçek kuzeye göre. Türkiye'de fark ~5-6°.
        declinationRad = Math.toRadians(
            GeomagneticField(loc[0].toFloat(), loc[1].toFloat(), 0f, System.currentTimeMillis())
                .declination.toDouble(),
        )
        hasAvg = false
        lastNeedle = Double.NaN
        lastStatus = null
        lowAccuracy = false

        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        if (diag) {
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
            Log.i(TAG, "start sensor=${sensor.name} type=${sensor.type} qibla=%.1f decl=%.1f".format(qibla, Math.toDegrees(declinationRad)))
        }
        registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))
        running = true
        QiblaWidget.showRunning(this)
        restartTimer()
        return START_NOT_STICKY
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> { event.values.copyInto(grav, endIndex = 3); return }
            Sensor.TYPE_MAGNETIC_FIELD -> { event.values.copyInto(geomag, endIndex = 3); return }
        }
        SensorManager.getRotationMatrixFromVector(rot, event.values)
        // Telefonun üst kenarı (+Y) ile arka yüzünün (−Z) yatay izdüşümlerinin toplamı:
        // telefon masada düz de dursa elde dik de tutulsa kararlı bir yön verir.
        val east = (rot[1] - rot[2]).toDouble()
        val north = (rot[4] - rot[5]).toDouble()
        if (east * east + north * north < 1e-4) return

        val heading = atan2(east, north) + declinationRad
        if (!hasAvg) {
            sinAvg = sin(heading)
            cosAvg = cos(heading)
            hasAvg = true
        } else {
            sinAvg += (sin(heading) - sinAvg) * SMOOTH
            cosAvg += (cos(heading) - cosAvg) * SMOOTH
        }
        val headingDeg = Math.toDegrees(atan2(sinAvg, cosAvg))
        val needle = ((qibla - headingDeg) % 360.0 + 360.0) % 360.0

        val off = min(needle, 360.0 - needle)
        val status = when {
            lowAccuracy -> getString(R.string.qibla_calibrate)
            off <= ALIGNED_DEG -> getString(R.string.qibla_aligned)
            else -> getString(R.string.qibla_turn)
        }

        val now = SystemClock.uptimeMillis()
        if (diag && now - lastDiagAt >= 500) {
            lastDiagAt = now
            // Bağımsız karşılaştırma: ivmeölçer + manyetometreden klasik yön (aynı üst+arka izdüşümüyle).
            val am = if (SensorManager.getRotationMatrix(rotAm, null, grav, geomag)) {
                (Math.toDegrees(atan2((rotAm[1] - rotAm[2]).toDouble(), (rotAm[4] - rotAm[5]).toDouble())) + 360) % 360
            } else {
                Double.NaN
            }
            Log.i(
                TAG,
                "rv=%.0f am=%.0f (manyetik) | gercek=%.0f qibla=%.0f needle=%.0f up=%.2f acc=%s".format(
                    (Math.toDegrees(atan2(east, north)) + 360) % 360, am,
                    (headingDeg + 360) % 360, qibla, needle, rot[7], if (lowAccuracy) "DUSUK" else "ok",
                ),
            )
        }
        val statusChanged = status != lastStatus
        val moved = lastNeedle.isNaN() || angleDiff(needle, lastNeedle) >= MIN_STEP_DEG
        if (statusChanged || (moved && now - lastPushAt >= MIN_INTERVAL_MS)) {
            QiblaWidget.pushNeedle(
                this,
                (needle / 360.0 * 10_000).roundToInt(),
                if (statusChanged) status else null,
                aligned = !lowAccuracy && off <= ALIGNED_DEG,
            )
            lastNeedle = needle
            lastPushAt = now
            lastStatus = status
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (diag) Log.i(TAG, "accuracy ${sensor.name} = $accuracy")
        if (sensor.type == Sensor.TYPE_ACCELEROMETER || sensor.type == Sensor.TYPE_MAGNETIC_FIELD) return
        lowAccuracy = accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE ||
            accuracy == SensorManager.SENSOR_STATUS_ACCURACY_LOW
    }

    override fun onDestroy() {
        if (running) stopCompass()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun angleDiff(a: Double, b: Double): Double {
        val d = abs(a - b) % 360.0
        return min(d, 360.0 - d)
    }

    private fun restartTimer() {
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, AUTO_STOP_MS)
    }

    private fun fail(message: String): Int {
        QiblaWidget.showIdle(this, message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        return START_NOT_STICKY
    }

    private fun stopCompass() {
        if (running) {
            running = false
            getSystemService(SensorManager::class.java).unregisterListener(this)
            runCatching { unregisterReceiver(screenOff) }
        }
        handler.removeCallbacks(autoStop)
        QiblaWidget.showIdle(this, null)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_qibla), NotificationManager.IMPORTANCE_LOW),
        )
        val stop = PendingIntent.getForegroundService(
            this,
            3,
            Intent(this, QiblaService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle(getString(R.string.qibla_running_title))
            .setContentText(getString(R.string.qibla_running_text, (AUTO_STOP_MS / 1000).toInt()))
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notif),
                    getString(R.string.stop),
                    stop,
                ).build(),
            )
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }
}
