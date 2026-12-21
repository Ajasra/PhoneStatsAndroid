package com.phonestats

import org.junit.Assert.assertEquals
import org.junit.Test

class SanityTest {
    @Test
    fun dailyFifteenMinuteSlotsEquals96() {
        val slotsPerDay = 24 * (60 / 15)
        assertEquals(96, slotsPerDay)
    }
}
