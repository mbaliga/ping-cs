package com.asoc.ping.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The few values Ping needs that Hyle does not carry. Everything else comes from the Hyle
 * library (`com.asystemofcells.hyle`): the dark/light palette ([com.asystemofcells.hyle.theme.HyleColors])
 * and the provenance hues ([com.asystemofcells.hyle.RadiantHues]). Do not inline colour literals
 * elsewhere; add them here.
 */
object PingTokens {
    /** Provenance on the light (print) theme: Hyle's radiant hues are dark-ground glows, too
     *  pale for text on light. These pass 4.5:1 on Hyle's light ink. */
    val LightRadium = Color(0xFF3F5A00)
    val LightCyan = Color(0xFF005F7A)

    /** Hyle's error red is 4.3:1 on its dark raised surface; error *text* on dark needs AA. */
    val DarkErrorText = Color(0xFFFF6B61)

    /** Hyle's error red is 3.9:1 on its light ink; error *text* on light needs AA. */
    val LightErrorText = Color(0xFF9C1C1C)
}
