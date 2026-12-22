package com.androidwalesir.accuratemoneytracker.ui.feature.smartadd

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceTest {
    @Test fun heardWordsBecomeOneMorePiece() {
        assertEquals("chai 20", appendHeard("", "chai 20"))
        assertEquals("chai 20, auto 80", appendHeard("chai 20", "auto 80"))
        assertEquals("chai 20, auto 80", appendHeard("chai 20, ", "auto 80"))
        assertEquals("auto 80", appendHeard("   ", "auto 80"))
    }
}
