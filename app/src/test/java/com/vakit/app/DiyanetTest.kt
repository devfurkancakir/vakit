package com.vakit.app

import org.junit.Assert.assertEquals
import org.junit.Test

/** API yer adlarını büyük harfle verir; ekranda ülkenin yazım kurallarıyla küçültülür. */
class DiyanetTest {
    private val germany = "13"
    private val bosnia = "9"
    private val northernCyprus = "1"

    @Test fun turkiyede_turkceKurallar() {
        assertEquals("Üsküdar", Diyanet.titleCase("ÜSKÜDAR", Diyanet.TURKEY_ID))
        assertEquals("İzmir", Diyanet.titleCase("İZMİR", Diyanet.TURKEY_ID))
        assertEquals("Isparta", Diyanet.titleCase("ISPARTA", Diyanet.TURKEY_ID))
        assertEquals("Ağrı", Diyanet.titleCase("AĞRI", Diyanet.TURKEY_ID))
        assertEquals("Afyon Karahisar", Diyanet.titleCase("AFYON KARAHİSAR", Diyanet.TURKEY_ID))
    }

    @Test fun kktcde_turkceKurallar() = assertEquals("Lefkoşa", Diyanet.titleCase("LEFKOŞA", northernCyprus))

    @Test fun baskaUlkede_noktasizIOlmaz() {
        assertEquals("Berlin", Diyanet.titleCase("BERLIN", germany))
        assertEquals("Sarajevo", Diyanet.titleCase("SARAJEVO", bosnia))
    }

    @Test fun baskaUlkede_noktaliBuyukIDuzelir() = assertEquals("Istanbul", Diyanet.titleCase("İSTANBUL", germany))

    @Test fun tireVeBoslukSonrasiBuyukHarf() =
        assertEquals("Nordrhein-Westfalen", Diyanet.titleCase("NORDRHEIN-WESTFALEN", germany))
}
