package com.vakit.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.LocalTime

/** İstanbul (Diyanet 9541) 3 ve 4 Aralık 2026 vakitleriyle. Kerahat: 16:58 → 17:43. */
class CountdownTest {
    private val today = listOf("06:33", "08:04", "12:59", "15:22", "17:43", "19:09").map(LocalTime::parse)
    private val tomorrow = listOf("06:34", "08:05", "12:59", "15:22", "17:43", "19:09").map(LocalTime::parse)

    private fun at(hhmmss: String) = LocalDateTime.of(2026, 12, 3, 0, 0).with(LocalTime.parse(hhmmss))
    private fun info(hhmmss: String) = Countdown.info(at(hhmmss), today, tomorrow)

    // Labels'ın Türkçe metinleriyle aynı; Labels Android kaynaklarına bağlı olduğu için burada kopyası var.
    private val names = listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı")

    /** Widget'ta görünen: sıradaki vakit, saati ve varsa kerahat yazısı. */
    private fun shown(hhmmss: String): String? = info(hhmmss)?.let { i ->
        val kerahat = when {
            i.kerahatAt != null -> "Kerahat ${i.kerahatAt.toLocalTime()}"
            i.inKerahat -> "Kerahat vakti"
            else -> null
        }
        listOfNotNull("${names[i.nextIndex]} ${i.nextAt}", kerahat).joinToString(" · ")
    }

    // Widget ve bildirim yalnızca nextChange anında yenilenir.
    private fun change(hhmmss: String) = info(hhmmss)!!.nextChange

    @Test fun sabahVaktinde() = assertEquals("Güneş 2026-12-03T08:04", shown("07:00"))

    @Test fun gunesDogduktanSonra_kerahatYok() = assertEquals("Öğle 2026-12-03T12:59", shown("08:30"))

    @Test fun ogledenOnce_kerahatYok() = assertEquals("Öğle 2026-12-03T12:59", shown("12:55"))

    @Test fun ogledenSonra_kerahatGosterilmez() = assertEquals("İkindi 2026-12-03T15:22", shown("13:30"))

    @Test fun sonSaniyeler_halaAyniVakit() = assertEquals("İkindi 2026-12-03T15:22", shown("15:21:59"))

    @Test fun ikindiGirdigiAn_kerahatSaatiGorunur() =
        assertEquals("Akşam 2026-12-03T17:43 · Kerahat 16:58", shown("15:22"))

    @Test fun kerahattenHemenOnce() = assertEquals("Akşam 2026-12-03T17:43 · Kerahat 16:58", shown("16:57:59"))

    @Test fun kerahatBaslangicAni() = assertEquals("Akşam 2026-12-03T17:43 · Kerahat vakti", shown("16:58"))

    @Test fun kerahatVaktinde() = assertEquals("Akşam 2026-12-03T17:43 · Kerahat vakti", shown("17:00"))

    @Test fun aksamGirince_kerahatBiter() = assertEquals("Yatsı 2026-12-03T19:09", shown("17:43:01"))

    @Test fun yatsidanSonra_yarininImsakinaSayar() = assertEquals("İmsak 2026-12-04T06:34", shown("21:35"))

    @Test fun yatsidanSonra_yarinVerisiYoksaNull() = assertNull(Countdown.info(at("21:35"), today, null))

    @Test fun geceYarisindanSonra_imsakaSayar() = assertEquals("İmsak 2026-12-03T06:33", shown("03:00"))

    @Test fun degisim_ogledenSonra_ikindiGirince() = assertEquals(at("15:22"), change("13:30"))

    @Test fun degisim_ikindide_kerahatBaslayinca() = assertEquals(at("16:58"), change("16:00"))

    @Test fun degisim_kerahatte_aksamGirince() = assertEquals(at("17:43"), change("16:58"))

    @Test fun degisim_yatsidanSonra_yarinImsakta() = assertEquals(at("06:34").plusDays(1), change("21:35"))
}
