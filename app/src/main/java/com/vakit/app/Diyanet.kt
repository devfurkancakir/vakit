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

    data class Item(val id: String, val name: String) {
        override fun toString() = name
    }

    fun countries() = items("/ulkeler", "UlkeAdi", "UlkeID", pretty = false)
    fun cities(countryId: String) = items("/sehirler/$countryId", "SehirAdi", "SehirID", pretty = true)
    fun districts(cityId: String) = items("/ilceler/$cityId", "IlceAdi", "IlceID", pretty = true)

    /** Gün -> "imsak,güneş,öğle,ikindi,akşam,yatsı" (yaklaşık 30 gün). */
    fun times(districtId: String): Map<LocalDate, String> {
        val arr = JSONArray(get("/vakitler/$districtId"))
        val out = LinkedHashMap<LocalDate, String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val date = LocalDate.parse(o.getString("MiladiTarihKisa"), DATE)
            out[date] = KEYS.joinToString(",") { LocalTime.parse(o.getString(it)).toString() }
        }
        if (out.isEmpty()) throw IOException("Boş yanıt")
        return out
    }

    private fun items(path: String, nameKey: String, idKey: String, pretty: Boolean): List<Item> {
        val arr = JSONArray(get(path))
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val name = o.getString(nameKey)
            Item(o.getString(idKey), if (pretty) titleCase(name) else name)
        }
    }

    /** "ÜSKÜDAR" -> "Üsküdar" (Türkçe i/İ kurallarıyla). */
    private fun titleCase(s: String) =
        s.lowercase(TR).split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(TR) } }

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
