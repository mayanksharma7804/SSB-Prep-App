package com.ssbprep.core.model

import com.ssbprep.core.billing.BillingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ModelsTest {

    @Test fun freeSetsAreAlwaysOpen() {
        val e = Entitlements()
        assertTrue(e.isUnlocked(1))
        assertTrue(e.isUnlocked(2))
        assertFalse(e.isUnlocked(3))
        assertEquals(2, e.openSetCount)
        assertEquals(3, e.nextLockedSet)
    }

    @Test fun unlockCardOffersTheNextSet() {
        assertEquals(4, Entitlements(unlockedSets = setOf(3)).nextLockedSet)
        assertEquals(3, Entitlements(unlockedSets = setOf(4, 5)).nextLockedSet)
        assertNull(Entitlements(unlockedSets = setOf(3, 4, 5, 6)).nextLockedSet)
        assertEquals(6, Entitlements(unlockedSets = setOf(3, 4, 5, 6)).openSetCount)
    }

    @Test fun productIdsRoundTrip() {
        assertEquals("practice_set_3", Catalog.productIdFor(3))
        assertEquals(5, Catalog.setForProductId("practice_set_5"))
        assertNull(Catalog.setForProductId("tat_set_3"))
    }

    /** Must equal server/worker accountIdFor(): SHA-256 hex of the uid (test vector for "abc"). */
    @Test fun obfuscatedAccountIdMatchesServer() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", BillingRepository.accountIdFor("abc"))
    }

    /** Must equal server fileSafeName(), so the file name shown matches what the assessor expects. */
    @Test fun dossierFileNames() {
        assertEquals("Rahul_K_Sharma", fileSafeName("Rahul K. Sharma"))
        assertEquals("Candidate", fileSafeName("  ../../ "))
        assertEquals("Anaya-Singh", fileSafeName("Anaya-Singh"))
    }

    @Test fun slotIdsAndLabelsMatchServer() {
        val d = LocalDate.of(2026, 12, 14)
        assertEquals("mayank-sharma_2026-12-14_2100", Slots.docId("mayank-sharma", d, "21:00"))
        assertEquals("9:00 PM", Slots.label("21:00"))
        assertEquals("10:15 PM", Slots.label("22:15"))
        // 21:00 IST = 15:30 UTC
        assertEquals("2026-12-14T15:30:00Z", Slots.startOf(d, "21:00").toString())
    }

    @Test fun requestReferenceAndStatus() {
        assertEquals(RequestStatus.Paid, RequestStatus.from("paid"))
        assertEquals(RequestStatus.AwaitingPayment, RequestStatus.from("weird"))
        assertEquals(Service.DossierAnalysis, Service.from("DOSSIER_ANALYSIS"))
    }
}
