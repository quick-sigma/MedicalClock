package com.quicksigma.medicalclock

import com.quicksigma.medicalclock.data.InjectionSites
import com.quicksigma.medicalclock.data.Inventory
import com.quicksigma.medicalclock.data.InventoryLogic
import com.quicksigma.medicalclock.data.MedForm
import com.quicksigma.medicalclock.data.SkipReasons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryUnitTest {
    @Test
    fun effectiveExpiryUsesEarlierOfExpiryAndPostOpen() {
        val opened = 1_800_000_000_000L
        val expiry = opened + 100 * 86_400_000L
        val inv = Inventory("treatment", 1, quantity = 10.0, expiryAt = expiry, openedAt = opened, postOpenDays = 28)
        assertEquals(opened + 28 * 86_400_000L, inv.effectiveExpiry())
        assertTrue(inv.effectiveExpiryLabel()!!.contains("apertura"))
        val onlyExpiry = inv.copy(openedAt = null, postOpenDays = null)
        assertEquals(expiry, onlyExpiry.effectiveExpiry())
        assertEquals("caducidad", onlyExpiry.effectiveExpiryLabel())
        val onlyOpen = inv.copy(expiryAt = null)
        assertEquals(opened + 28 * 86_400_000L, onlyOpen.effectiveExpiry())
        assertEquals(null, inv.copy(expiryAt = null, openedAt = null, postOpenDays = null).effectiveExpiry())
    }

    @Test
    fun quantityFormattingAndLowStock() {
        assertEquals("2", InventoryLogic.fmtQty(2.0))
        assertEquals("0,5", InventoryLogic.fmtQty(0.5))
        assertEquals("1,25", InventoryLogic.fmtQty(1.25))
        val low = Inventory("treatment", 1, quantity = 3.0, lowThreshold = 5.0)
        assertTrue(InventoryLogic.isLow(low))
        assertFalse(InventoryLogic.isLow(low.copy(quantity = 6.0)))
        assertTrue(InventoryLogic.isLow(low.copy(quantity = 0.0, lowThreshold = 0.0)))
    }

    @Test
    fun formsAndUnits() {
        assertEquals(10, MedForm.ALL.size)
        assertEquals("comprimido(s)", MedForm.unit(MedForm.COMPRIMIDO))
        assertEquals("inyección(es)", MedForm.unit(MedForm.INYECCION))
        assertTrue(MedForm.isInjectable(MedForm.INYECCION))
        assertFalse(MedForm.isInjectable(MedForm.COMPRIMIDO))
        assertTrue(MedForm.defaultDose(MedForm.GOTAS).contains("gota"))
        assertEquals(8, InjectionSites.ALL.size)
        assertEquals("Muslo izq.", InjectionSites.short("Muslo izquierdo"))
        assertNotNull(InjectionSites.ALL.firstOrNull { it == "Abdomen derecho" })
    }

    @Test
    fun justifiedSkipReasons() {
        assertEquals(8, SkipReasons.ALL.size)
        assertTrue(SkipReasons.FASTING in SkipReasons.JUSTIFIED)
        assertTrue(SkipReasons.DOCTOR in SkipReasons.JUSTIFIED)
        assertFalse(SkipReasons.FORGOT in SkipReasons.JUSTIFIED)
        assertFalse(SkipReasons.DID_NOT_TAKE in SkipReasons.JUSTIFIED)
        assertFalse(SkipReasons.WONT_TAKE in SkipReasons.JUSTIFIED)
        assertFalse(SkipReasons.OTHER in SkipReasons.JUSTIFIED)
        assertEquals("No me lo tomé", SkipReasons.label(SkipReasons.DID_NOT_TAKE))
        assertEquals("No lo voy a tomar", SkipReasons.label(SkipReasons.WONT_TAKE))
    }
}