package com.vakit.app

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Sıradaki vakit ve kerahat durumu. Android'e bağlı değil; birim testleri doğrudan çalıştırır.
 * Kalan süreyi ekranda Chronometer kendisi sayar; burası yalnızca neye sayılacağını ve gösterilenin
 * ne zaman değişeceğini bulur.
 *
 * Kerahat olarak yalnızca akşamdan önceki [KERAHAT_MIN] dakika sayılır
 * (Diyanet listesindeki Akşam saatinden geriye).
 */
object Countdown {
    const val KERAHAT_MIN = 45L
    const val KERAHAT_NOW = "Kerahat vakti"

    val NAMES = arrayOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı")

    /** Geri sayım başlığı için: "İkindiye 1:52:10". */
    val DATIVE = arrayOf("İmsaka", "Güneşe", "Öğleye", "İkindiye", "Akşama", "Yatsıya")
    private const val AKSAM = 4

    /**
     * @param nextIndex sıradaki vaktin indeksi (0 = imsak). Yatsıdan sonra yarının imsakı.
     * @param kerahatAt sıradaki vakit akşamsa ve kerahat henüz başlamadıysa başlangıcı, yoksa null.
     * @param inKerahat şu an kerahat vakti mi.
     */
    data class Info(
        val nextIndex: Int,
        val nextAt: LocalDateTime,
        val kerahatAt: LocalDateTime?,
        val inKerahat: Boolean,
    ) {
        /** Gösterilenin değiştiği ilk an: kerahatin başlaması ya da sıradaki vaktin girmesi. */
        val nextChange: LocalDateTime get() = kerahatAt ?: nextAt

        /** "Kerahat 16:58" (başlamadan önce), "Kerahat vakti" ya da null. */
        val kerahatLabel: String?
            get() = when {
                kerahatAt != null -> "Kerahat ${kerahatAt.toLocalTime()}"
                inKerahat -> KERAHAT_NOW
                else -> null
            }
    }

    /** O günün kerahat aralığı, [başlangıç, bitiş = akşam). */
    fun kerahat(day: LocalDate, times: List<LocalTime>): Pair<LocalDateTime, LocalDateTime> {
        val aksam = day.atTime(times[AKSAM])
        return aksam.minusMinutes(KERAHAT_MIN) to aksam
    }

    /** Yarının verisi gerekip de yoksa null. */
    fun info(now: LocalDateTime, today: List<LocalTime>, tomorrow: List<LocalTime>?): Info? {
        val date = now.toLocalDate()
        val idx = today.indexOfFirst { date.atTime(it).isAfter(now) }
        val nextIndex: Int
        val nextAt: LocalDateTime
        when {
            idx >= 0 -> {
                nextIndex = idx
                nextAt = date.atTime(today[idx])
            }
            tomorrow != null -> {
                nextIndex = 0
                nextAt = date.plusDays(1).atTime(tomorrow[0])
            }
            else -> return null
        }

        // Sıradaki vakit akşamsa kerahat ya başlamıştır ya da akşamdan önce başlayacaktır.
        val start = if (idx == AKSAM) kerahat(date, today).first else null
        return Info(
            nextIndex = nextIndex,
            nextAt = nextAt,
            kerahatAt = start?.takeIf { now.isBefore(it) },
            inKerahat = start != null && !now.isBefore(start),
        )
    }
}
