package com.lightxin.core.designsystem.component

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LxAdaptiveTest {

    @Test
    fun widthClassBoundariesFollowMaterial3() {
        assertEquals(LxWindowWidthClass.Compact, LxWindowWidthClass.fromWidth(0.dp))
        assertEquals(LxWindowWidthClass.Compact, LxWindowWidthClass.fromWidth(599.dp))
        assertEquals(LxWindowWidthClass.Medium, LxWindowWidthClass.fromWidth(600.dp))
        assertEquals(LxWindowWidthClass.Medium, LxWindowWidthClass.fromWidth(839.dp))
        assertEquals(LxWindowWidthClass.Expanded, LxWindowWidthClass.fromWidth(840.dp))
        assertEquals(LxWindowWidthClass.Expanded, LxWindowWidthClass.fromWidth(1200.dp))
    }

    @Test
    fun widthClassCapabilitiesMatchSpec() {
        assertFalse(LxWindowWidthClass.Compact.useSidebar)
        assertFalse(LxWindowWidthClass.Compact.supportsTwoPane)

        assertTrue(LxWindowWidthClass.Medium.useSidebar)
        assertFalse(LxWindowWidthClass.Medium.supportsTwoPane)

        assertTrue(LxWindowWidthClass.Expanded.useSidebar)
        assertTrue(LxWindowWidthClass.Expanded.supportsTwoPane)
    }
}
