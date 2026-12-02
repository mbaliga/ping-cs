package com.asoc.ping.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.asoc.ping.ui.theme.PingTokens
import com.asoc.ping.ui.theme.toMaterial
import com.asystemofcells.hyle.RadiantHues
import com.asystemofcells.hyle.theme.darkHyleColors
import com.asystemofcells.hyle.theme.lightHyleColors
import org.junit.Assert.assertTrue
import org.junit.Test

/** Both themes AA (04-ROOMS-UX §8): text ≥ 4.5:1 on every surface it sits on, as Ping maps Hyle's palette. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun aa(name: String, fg: Color, bg: Color, min: Double = 4.5) {
        val r = ratio(fg, bg)
        assertTrue("$name: %.2f:1 < $min".format(r), r >= min)
    }

    @Test fun `dark theme text, error and provenance pass AA on ink and raised`() {
        val c = darkHyleColors(); val m = c.toMaterial(dark = true)
        for ((bgName, bg) in listOf("ink" to c.ink, "raised" to c.raised)) {
            aa("textHigh/$bgName", c.textHigh, bg)
            aa("textMid/$bgName", c.textMid, bg)
            aa("error/$bgName", m.error, bg)
            aa("radium/$bgName", Color(RadiantHues.RADIUM), bg)
            aa("cyan/$bgName", Color(RadiantHues.COLD_CYAN), bg)
            aa("violet/$bgName", c.violet, bg)
        }
        aa("onPrimary/primary", m.onPrimary, m.primary)
    }

    @Test fun `light theme text, error and provenance pass AA on ink and raised`() {
        val c = lightHyleColors(); val m = c.toMaterial(dark = false)
        for ((bgName, bg) in listOf("ink" to c.ink, "raised" to c.raised)) {
            aa("textHigh/$bgName", c.textHigh, bg)
            aa("textMid/$bgName", c.textMid, bg)
            aa("error/$bgName", m.error, bg)
            aa("radium/$bgName", PingTokens.LightRadium, bg)
            aa("cyan/$bgName", PingTokens.LightCyan, bg)
            aa("violet/$bgName", c.violet, bg)
        }
        aa("onPrimary/primary", m.onPrimary, m.primary)
    }
}
