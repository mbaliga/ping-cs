package com.asoc.ping.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import com.asoc.ping.CsAppApplication
import com.asoc.ping.ui.nav.CsAppNavHost
import com.asoc.ping.ui.nav.handleShortcut
import com.asoc.ping.ui.theme.CsAppCrashRecoveryStyle
import com.asoc.ping.ui.theme.CsAppTheme
import com.asoc.ping.widget.WidgetTap
import com.asystemofcells.crashrecovery.CrashRecovery

class MainActivity : ComponentActivity() {
    /** Where a home-screen widget tap asked to land; consumed once the nav host has navigated. */
    private val widgetTap = mutableStateOf<WidgetTap?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A fresh launch from a widget (not a re-creation after rotation, which keeps its back stack).
        if (savedInstanceState == null) widgetTap.value = tapOf(intent)

        // If the previous run crashed (or AppContainer failed to build during
        // Application.onCreate, which also lands a report via CrashRecovery.captureInitError),
        // show the shared recovery screen — NOT the app — instead of touching the (possibly
        // uninitialised) container. This finishes this Activity, so a device-only launch crash
        // can't brick the install.
        if (CrashRecovery.maybeShowRecovery(this, appLabel = "Ping", style = CsAppCrashRecoveryStyle)) return

        val container = (application as CsAppApplication).container
        setContent {
            val nav = rememberNavController()
            val rooms = com.asoc.ping.ui.rooms.rememberRoomState()
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val guidance = container.guidance.collectAsState().value
            val haptics = container.haptics.collectAsState().value
            // Hyle's haptics call View.performHapticFeedback, which honours the view's own setting.
            val view = androidx.compose.ui.platform.LocalView.current
            androidx.compose.runtime.SideEffect { view.isHapticFeedbackEnabled = haptics }
            CsAppTheme {
                androidx.compose.runtime.CompositionLocalProvider(com.asoc.ping.ui.guidance.LocalGuidance provides guidance) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    // Cap content width so wide freeform/desktop windows do not stretch one column;
                    // a no-op at phone widths.
                    Box(
                        modifier = Modifier.fillMaxSize().onPreviewKeyEvent { nav.handleShortcut(it, rooms, rtl) },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(modifier = Modifier.fillMaxHeight().widthIn(max = 840.dp).fillMaxWidth()) {
                            CsAppNavHost(container, nav, widgetTap = widgetTap.value, onWidgetTapHandled = { widgetTap.value = null }, rooms = rooms)
                        }
                    }
                }
                }
            }
            // Reached only if the nav host composed without throwing → clear the crash flag so
            // the next launch is normal. A composition crash skips this, keeping the flag set.
            LaunchedEffect(Unit) { CrashRecovery.clear(applicationContext) }
        }
    }

    /** A widget tap while the app is already open (CLEAR_TOP | SINGLE_TOP) arrives here. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tapOf(intent)?.let { widgetTap.value = it }
    }

    /** Reopening from Recents replays the original intent; that is not a new widget tap. */
    private fun tapOf(intent: Intent?): WidgetTap? =
        intent?.takeIf { it.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }
            ?.let { WidgetTap.parse(it.getStringExtra(WidgetTap.EXTRA_DEST), it.getStringExtra(WidgetTap.EXTRA_ARG)) ?: com.asoc.ping.ui.nav.DeepLinks.parse(it.dataString) }
}
