package com.walletto.mt

import com.walletto.mt.core.localization.isRtlLanguage
import com.walletto.mt.core.localization.localizedPeriodLabel
import com.walletto.mt.core.localization.stringsForLanguage
import com.walletto.mt.core.utils.DateFilterPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalizationTest {

    @Test
    fun `stringsForLanguage returns distinct translations for English, Malayalam, and Arabic`() {
        val en = stringsForLanguage("en")
        val ml = stringsForLanguage("ml")
        val ar = stringsForLanguage("ar")

        assertEquals("en", en.languageCode)
        assertEquals("ml", ml.languageCode)
        assertEquals("ar", ar.languageCode)

        assertTrue(ml.navHome.isNotBlank())
        assertTrue(ar.navHome.isNotBlank())
        assertNotEquals(en.navHome, ml.navHome)
        assertNotEquals(en.navHome, ar.navHome)
        assertNotEquals(ml.navHome, ar.navHome)

        assertNotEquals(en.availableWalletBalance, ml.availableWalletBalance)
        assertNotEquals(en.availableWalletBalance, ar.availableWalletBalance)
        assertNotEquals(en.languageAndLocalization, ml.languageAndLocalization)
        assertNotEquals(en.languageAndLocalization, ar.languageAndLocalization)
    }

    @Test
    fun `isRtlLanguage enables RTL only for Arabic`() {
        assertFalse(isRtlLanguage("en"))
        assertFalse(isRtlLanguage("ml"))
        assertTrue(isRtlLanguage("ar"))
        assertTrue(isRtlLanguage("AR"))
    }

    @Test
    fun `localizedPeriodLabel translates filter periods across languages`() {
        val en = stringsForLanguage("en")
        val ml = stringsForLanguage("ml")
        val ar = stringsForLanguage("ar")

        assertNotEquals(
            localizedPeriodLabel(DateFilterPeriod.THIS_MONTH, en),
            localizedPeriodLabel(DateFilterPeriod.THIS_MONTH, ml)
        )
        assertNotEquals(
            localizedPeriodLabel(DateFilterPeriod.THIS_MONTH, en),
            localizedPeriodLabel(DateFilterPeriod.THIS_MONTH, ar)
        )
    }
}
