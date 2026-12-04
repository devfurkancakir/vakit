package com.vakit.app

import android.content.Context
import android.text.format.DateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Widget'ta, bildirimde ve uygulamada görünen, dile bağlı yazılar. Dil, uygulamanın o anki dilidir
 * (Android 13+ uygulamaya özel dil seçimi dahil); widget yazılarının hepsi koddan, bu dille konur.
 */
object Labels {
    fun locale(context: Context): Locale = context.resources.configuration.locales[0]

    /** Uygulama Türkçe mi: yer adları o zaman API'nin Türkçe adlarıyla gösterilir. */
    fun isTurkish(context: Context) = locale(context).language == "tr"

    /** Altı vaktin adı, [Countdown.COUNT] sırasıyla. */
    fun prayerNames(context: Context): Array<String> = context.resources.getStringArray(R.array.prayer_names)

    /** Geri sayımın üstündeki başlık: "İkindiye", "Until Asr". */
    fun nextLabel(context: Context, index: Int): String = context.resources.getStringArray(R.array.next_labels)[index]

    /** Kerahat başlamadan önce başlangıç saati, girince "kerahat vakti"; ilgisizse null. */
    fun kerahat(context: Context, info: Countdown.Info): String? = when {
        info.kerahatAt != null -> context.getString(R.string.kerahat_at, info.kerahatAt.toLocalTime().toString())
        info.inKerahat -> context.getString(R.string.kerahat_now)
        else -> null
    }

    /** Dilin kendi gün-ay sırasıyla: "4 Aralık", "December 4". */
    fun dayMonth(context: Context, date: LocalDate): String = format(context, date, "dMMMM")

    fun dayMonthYear(context: Context, date: LocalDate): String = format(context, date, "dMMMMyyyy")

    private fun format(context: Context, date: LocalDate, skeleton: String): String {
        val locale = locale(context)
        return date.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale))
    }
}
