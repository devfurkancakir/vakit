package com.vakit.app

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

/** Tek SharedPreferences dosyası: seçilen ilçe, kıble için konum ve vakit önbelleği. */
class Store(context: Context) {

    data class Place(val countryId: String, val cityId: String, val districtId: String, val label: String)

    private val p = context.applicationContext.getSharedPreferences("vakit", Context.MODE_PRIVATE)

    fun place(): Place? {
        val district = p.getString(K_DISTRICT, null) ?: return null
        return Place(
            p.getString(K_COUNTRY, "")!!,
            p.getString(K_CITY, "")!!,
            district,
            p.getString(K_LABEL, "")!!,
        )
    }

    /** İlçe değişince eski ilçenin vakitleri silinir. */
    fun savePlace(place: Place) {
        p.edit()
            .putString(K_COUNTRY, place.countryId)
            .putString(K_CITY, place.cityId)
            .putString(K_DISTRICT, place.districtId)
            .putString(K_LABEL, place.label)
            .remove(K_TIMES)
            .remove(K_LAST_FETCH)
            .apply()
    }

    /** [enlem, boylam] ya da null. */
    fun location(): DoubleArray? {
        val lat = p.getString(K_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = p.getString(K_LON, null)?.toDoubleOrNull() ?: return null
        return doubleArrayOf(lat, lon)
    }

    fun saveLocation(lat: Double, lon: Double) {
        p.edit().putString(K_LAT, lat.toString()).putString(K_LON, lon.toString()).apply()
    }

    /** O günün 6 vakti (imsak, güneş, öğle, ikindi, akşam, yatsı) ya da null. */
    fun times(date: LocalDate): List<LocalTime>? {
        val raw = cache().optString(date.toString(), "")
        if (raw.isEmpty()) return null
        return runCatching { raw.split(',').map(LocalTime::parse) }.getOrNull()?.takeIf { it.size == 6 }
    }

    fun lastDate(): LocalDate? =
        cache().keys().asSequence().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.maxOrNull()

    val lastFetchMillis: Long get() = p.getLong(K_LAST_FETCH, 0L)

    /** Kullanıcı kilit ekranı geri sayım bildirimini açtı mı. */
    var countdownNotification: Boolean
        get() = p.getBoolean(K_NOTIFY, false)
        set(value) = p.edit().putBoolean(K_NOTIFY, value).apply()

    /** Yeni günleri eskilerle birleştirir, dünden eski günleri atar. */
    fun saveTimes(days: Map<LocalDate, String>, today: LocalDate) {
        val keepFrom = today.minusDays(1)
        val merged = JSONObject()
        val old = cache()
        for (key in old.keys()) {
            val d = runCatching { LocalDate.parse(key) }.getOrNull() ?: continue
            if (!d.isBefore(keepFrom)) merged.put(key, old.getString(key))
        }
        for ((d, t) in days) if (!d.isBefore(keepFrom)) merged.put(d.toString(), t)
        p.edit()
            .putString(K_TIMES, merged.toString())
            .putLong(K_LAST_FETCH, System.currentTimeMillis())
            .apply()
    }

    private fun cache(): JSONObject =
        runCatching { JSONObject(p.getString(K_TIMES, "{}")!!) }.getOrElse { JSONObject() }

    private companion object {
        const val K_COUNTRY = "country"
        const val K_CITY = "city"
        const val K_DISTRICT = "district"
        const val K_LABEL = "label"
        const val K_LAT = "lat"
        const val K_LON = "lon"
        const val K_TIMES = "times"
        const val K_LAST_FETCH = "last_fetch"
        const val K_NOTIFY = "notify"
    }
}
