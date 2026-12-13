package com.ssbprep.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicalsFormTest {
    @Test fun validValuesHaveNoError() {
        val f = PhysicalsForm(height = "175", weight = "68", attempts = "0")
        assertNull(f.heightError)
        assertNull(f.weightError)
        assertNull(f.attemptsError)
        assertTrue(f.valid)
        assertEquals(22.2, f.bmi!!, 0.05)
    }

    @Test fun emptyIsAllowed() = assertTrue(PhysicalsForm().valid)

    @Test fun outOfRangeIsRejected() {
        val f = PhysicalsForm(height = "99", weight = "250", attempts = "31")
        assertEquals("Enter height in cm (120–230)", f.heightError)
        assertEquals("Enter weight in kg (30–200)", f.weightError)
        assertEquals("Enter 0–30", f.attemptsError)
        assertNull(f.bmi)
    }
}
