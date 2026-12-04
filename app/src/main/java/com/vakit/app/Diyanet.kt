package com.vakit.app

import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Diyanet vakitlerini sunan, resmi olmayan ezanvakti.emushaf.net API'si.
 * Tüm çağrılar ağ yapar: ana thread'den çağırmayın.
 */
object Diyanet {
    private const val BASE = "https://ezanvakti.emushaf.net"
    private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val KEYS = listOf("Imsak", "Gunes", "Ogle", "Ikindi", "Aksam", "Yatsi")
    private val TR = Locale.forLanguageTag("tr")

    const val TURKEY_ID = "2"
    private const val NORTHERN_CYPRUS_ID = "1"

    data class Item(val id: String, val name: String) {
        override fun toString() = name
    }

    /**
     * Ülke adları büyük harfle kalır. Uygulama Türkçe değilse API'nin İngilizce adları kullanılır
     * ("ALMANYA" yerine "GERMANY").
     */
    fun countries(turkish: Boolean) = items("/ulkeler", if (turkish) "UlkeAdi" else "UlkeAdiEn", "UlkeID") { it }

    fun cities(countryId: String, turkish: Boolean) =
        items("/sehirler/$countryId", nameKey(countryId, turkish, "SehirAdi"), "SehirID") { titleCase(it, countryId) }

    fun districts(countryId: String, cityId: String, turkish: Boolean) =
        items("/ilceler/$cityId", nameKey(countryId, turkish, "IlceAdi"), "IlceID") { titleCase(it, countryId) }

    /**
     * Türkiye ve KKTC'de yer adları hep Türkçe (İngilizce alanı yalnızca harfleri sadeleştirilmiş hali:
     * "BEYLIKDUZU"). Başka ülkelerde Türkçe olmayan arayüzde İngilizce adlar ("BOSNIA-HERZEGOVINA").
     */
    private fun nameKey(countryId: String, turkish: Boolean, key: String) =
        if (turkish || isTurkishPlace(countryId)) key else key + "En"

    private fun isTurkishPlace(countryId: String) = countryId == TURKEY_ID || countryId == NORTHERN_CYPRUS_ID

    /** Gün -> "imsak,güneş,öğle,ikindi,akşam,yatsı" (yaklaşık 30 gün). */
    fun times(districtId: String): Map<LocalDate, String> {
        val arr = JSONArray(get("/vakitler/$districtId"))
        val out = LinkedHashMap<LocalDate, String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val date = LocalDate.parse(o.getString("MiladiTarihKisa"), DATE)
            out[date] = KEYS.joinToString(",") { LocalTime.parse(o.getString(it)).toString() }
        }
        if (out.isEmpty()) throw IOException("Empty response")
        return out
    }

    private fun items(path: String, nameKey: String, idKey: String, display: (String) -> String): List<Item> {
        val arr = JSONArray(get(path))
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            // İngilizce ad boş gelirse Türkçesi.
            val name = o.optString(nameKey).ifBlank { o.getString(nameKey.removeSuffix("En")) }
            Item(o.getString(idKey), display(name))
        }
    }

    /**
     * "ÜSKÜDAR" -> "Üsküdar", "NORDRHEIN-WESTFALEN" -> "Nordrhein-Westfalen". Türkçe i/İ kuralları
     * yalnızca Türkiye ve KKTC'deki adlara uygulanır; yoksa "BERLIN" "Berlın" olurdu.
     */
    internal fun titleCase(s: String, countryId: String): String {
        val locale = if (isTurkishPlace(countryId)) TR else Locale.ROOT
        val lower = (if (locale == TR) s else s.replace('İ', 'I')).lowercase(locale)
        val out = StringBuilder(lower.length)
        var startOfWord = true
        for (c in lower) {
            out.append(if (startOfWord) c.titlecase(locale) else c.toString())
            startOfWord = c == ' ' || c == '-'
        }
        return out.toString()
    }

    private fun get(path: String): String {
        val c = URL(BASE + path).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        try {
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}
