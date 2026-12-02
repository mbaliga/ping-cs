package com.asoc.ping.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.asoc.ping.domain.model.SignalType
import com.asoc.ping.ui.components.ClusterGeometry
import com.asoc.ping.ui.components.HOLD_TO_CONFIRM_MS
import com.asoc.ping.ui.components.HoldToConfirm
import com.asoc.ping.ui.theme.CsAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Send is a hold (04-ROOMS-UX §4): an early release sends nothing; a full hold confirms exactly once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HoldToConfirmTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var confirmed = 0
    private val button = hasContentDescription("Send reply to Google Play; hold to confirm")

    private fun show(enabled: Boolean = true) = rule.setContent {
        CsAppTheme(useDarkTheme = true) { HoldToConfirm("Hold to send", "Send reply to Google Play", onConfirm = { confirmed++ }, enabled = enabled) }
    }

    @Test fun `a tap or an early release sends nothing`() {
        show()
        rule.mainClock.autoAdvance = false
        rule.onNode(button).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(HOLD_TO_CONFIRM_MS / 2L)
        rule.onNode(button).performTouchInput { up() }
        rule.mainClock.advanceTimeBy(HOLD_TO_CONFIRM_MS * 2L)
        assertEquals(0, confirmed)
    }

    @Test fun `holding until the ring closes confirms once`() {
        show()
        rule.mainClock.autoAdvance = false
        rule.onNode(button).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(HOLD_TO_CONFIRM_MS + 100L)
        rule.onNode(button).performTouchInput { up() }
        rule.mainClock.advanceTimeBy(500)
        assertEquals(1, confirmed)
    }

    @Test fun `TalkBack's double-tap-and-hold is the same confirmation`() {
        show()
        rule.onNode(button).performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(1, confirmed)
    }

    @Test fun `disabled offers no action`() {
        show(enabled = false)
        val node = rule.onNode(button).fetchSemanticsNode()
        assertEquals(false, node.config.contains(SemanticsActions.OnLongClick))
        rule.onNode(button).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(HOLD_TO_CONFIRM_MS * 2L)
        assertEquals(0, confirmed)
    }

    @Test fun `cluster geometry is deterministic per incident and segments follow the sources`() {
        assertEquals(ClusterGeometry.membrane("inc_1"), ClusterGeometry.membrane("inc_1"))
        assertNotEquals(ClusterGeometry.membrane("inc_1"), ClusterGeometry.membrane("inc_2"))
        ClusterGeometry.membrane("x").forEach { (x, y) -> val r = kotlin.math.sqrt(x * x + y * y); assert(r in 0.77f..1.01f) }
        val segs = ClusterGeometry.segments(listOf(SignalType.GITHUB_ISSUE, SignalType.PLAY_REVIEW, SignalType.PLAY_REVIEW, SignalType.EMAIL))
        assertEquals(listOf(SignalType.PLAY_REVIEW, SignalType.GITHUB_ISSUE, SignalType.EMAIL), segs.map { it.first })
        assertEquals(0.5f, segs[0].second)
        assertEquals("Cluster of 4 signals from Play review, GitHub issue, Email", ClusterGeometry.describe(listOf(SignalType.GITHUB_ISSUE, SignalType.PLAY_REVIEW, SignalType.PLAY_REVIEW, SignalType.EMAIL)))
        assertEquals("Cluster of 1 signal from Manual", ClusterGeometry.describe(listOf(SignalType.MANUAL)))
    }
}
