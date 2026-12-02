package com.asoc.ping.ui.theme

import androidx.compose.ui.graphics.toArgb
import com.asystemofcells.crashrecovery.CrashRecoveryStyle
import com.asystemofcells.hyle.theme.darkHyleColors
import com.asystemofcells.hyle.theme.lightHyleColors

/**
 * Ping's Hyle violet, translated for the design-system-agnostic crash-recovery module
 * (`CrashRecoveryStyle` takes plain `@ColorInt` accent pairs and has no Hyle/Compose dependency, so
 * the recovery screen still renders if Compose is what crashed). Values come from Hyle's palette.
 */
val CsAppCrashRecoveryStyle: CrashRecoveryStyle = run {
    val dark = darkHyleColors()
    val light = lightHyleColors()
    CrashRecoveryStyle.accent(
        light = light.violet.toArgb(),
        onLight = light.onViolet.toArgb(),
        dark = dark.violet.toArgb(),
        onDark = dark.onViolet.toArgb(),
    )
}
