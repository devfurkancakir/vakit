package com.vakit.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Çevirilerin varsayılan (İngilizce) metinlerle aynı anahtarları ve aynı yer tutucuları taşıdığını denetler.
 * Eksik bir anahtar o dilde İngilizce görünür; yer tutucu farkı ise getString çağrısında çökme demektir.
 */
class StringResourcesTest {
    // Birim testleri modül klasöründe (app/) çalışır.
    private val res = File("src/main/res")
    private val placeholder = Regex("""%\d+\$[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z]""")

    private fun strings(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(res, "$folder/strings.xml"))
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).map { nodes.item(it) as Element }
            .filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private val default = strings("values")
    private val languages = res.listFiles { f -> f.name.startsWith("values-") && File(f, "strings.xml").exists() }!!
        .map { it.name }.sorted()

    @Test fun onIkiCeviriVar() = assertEquals(
        listOf("ar", "az", "bs", "de", "es", "fr", "in", "nl", "ru", "sq", "tr", "ur").map { "values-$it" },
        languages,
    )

    @Test fun herDildeAyniAnahtarlar() {
        for (lang in languages) assertEquals(lang, default.keys.sorted(), strings(lang).keys.sorted())
    }

    @Test fun herDildeAyniYerTutucular() {
        for (lang in languages) {
            for ((key, text) in strings(lang)) {
                assertEquals(
                    "$lang/$key",
                    placeholder.findAll(default.getValue(key)).map { it.value }.sorted().toList(),
                    placeholder.findAll(text).map { it.value }.sorted().toList(),
                )
            }
        }
    }

    @Test fun bosMetinYok() {
        for (lang in listOf("values") + languages) {
            for ((key, text) in strings(lang)) assertTrue("$lang/$key", text.isNotBlank())
        }
    }

    /** Kıble widget'ının ipucu tek satır: telefonda 24 harf sığıyor, daha uzunu "…" ile kesiliyordu. */
    @Test fun kibleIpucuWidgetaSigar() {
        for (lang in listOf("values") + languages) {
            val hint = strings(lang).getValue("qibla_widget_hint")
            assertTrue("$lang: \"$hint\" ${hint.length} harf", hint.length <= 24)
        }
    }

    /** Bu dillerde tarih noktayla biter ("30. decembar 2026.", "30 декабря 2026 г."): ardından nokta gelirse çift olur. */
    @Test fun noktaylaBitenTarihtenSonraNoktaYok() {
        for (lang in listOf("values-bs", "values-ru")) {
            val text = strings(lang).getValue("status_saved_until")
            assertTrue("$lang: $text", !text.contains("%2\$s."))
        }
    }

    /** aapt kaçışsız kesme işaretini yutar ya da derlemeyi kırar: "widget'ta" -> "widget\'ta". */
    @Test fun kesmeIsaretleriKacisli() {
        for (lang in listOf("values") + languages) {
            for ((key, text) in strings(lang)) {
                assertTrue("$lang/$key: $text", Regex("""(?<!\\)['"]""").find(text) == null)
            }
        }
    }
}
