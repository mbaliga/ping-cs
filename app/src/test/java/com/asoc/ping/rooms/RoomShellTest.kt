package com.asoc.ping.rooms

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.asoc.ping.ui.rooms.Arrow
import com.asoc.ping.ui.rooms.Dir
import com.asoc.ping.ui.rooms.Room
import com.asoc.ping.ui.rooms.RoomShell
import com.asoc.ping.ui.rooms.RoomShortcuts
import com.asoc.ping.ui.rooms.Shortcut
import com.asoc.ping.ui.rooms.rememberRoomState
import com.asoc.ping.ui.theme.CsAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Room shell behaviour: compass parity, Back returns to the origin, restoration, TalkBack actions, keys. */
@RunWith(RobolectricTestRunner::class)
// Native graphics: Hyle's compass cells are slanted shapes, and legacy graphics cannot hit-test a
// non-rectangular clip, so every synthetic tap would miss.
@Config(sdk = [34], application = android.app.Application::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RoomShellTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var zoomedOut = false

    /** Tap the compass cell for [label] (the clickable cell, not the text inside it). */
    private fun tap(label: String) {
        val cell = rule.onAllNodes(hasClickAction() and hasText(label))
        if (cell.fetchSemanticsNodes().isEmpty()) throw AssertionError("no clickable '$label':\n" + rule.onRoot().printToString())
        cell[0].performClick()
    }

    @androidx.compose.runtime.Composable
    private fun shell() {
        CsAppTheme(useDarkTheme = true) {
            val st = rememberRoomState()
            RoomShell(st, onZoomOut = { zoomedOut = true }) { room, _ -> Text("showing ${room.label}") }
        }
    }

    @Test fun `opens on the origin and every compass cell reaches its room`() {
        rule.setContent { shell() }
        rule.onNodeWithText("showing Inbox").assertExists()
        for (r in listOf(Room.PROJECTS, Room.INCIDENTS, Room.SETTINGS, Room.REPLIES, Room.INBOX)) {
            tap(r.label)
            rule.onNodeWithText("showing ${r.label}").assertExists()
        }
    }

    @Test fun `system back from a cardinal room returns to the origin`() {
        rule.setContent { shell() }
        tap("Replies")
        rule.onNodeWithText("showing Replies").assertExists()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("showing Inbox").assertExists()
    }

    @Test fun `the room survives a saved-state restore`() {
        val tester = StateRestorationTester(rule)
        tester.setContent { shell() }
        tap("Settings")
        tester.emulateSavedInstanceStateRestore()
        rule.onNodeWithText("showing Settings").assertExists()
    }

    @Test fun `TalkBack custom actions move between rooms and zoom out from the origin`() {
        rule.setContent { shell() }
        val withActions = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        val actions = rule.onNode(withActions).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(actions.any { it.label == "Overview of the week" })
        rule.runOnUiThread { actions.first { it.label == "Go to Projects" }.action() }
        rule.onNodeWithText("showing Projects").assertExists()
        rule.runOnUiThread { rule.onNode(withActions).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Go to Inbox" }.action() }
        rule.onNodeWithText("showing Inbox").assertExists()
        rule.runOnUiThread { rule.onNode(withActions).fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == "Overview of the week" }.action() }
        assertTrue(zoomedOut)
    }

    @Test fun `keyboard map - navigation only`() {
        fun r(escape: Boolean = false, digit: Int? = null, comma: Boolean = false, n: Boolean = false, arrow: Arrow? = null, ctrl: Boolean = false, alt: Boolean = false) =
            RoomShortcuts.resolve(escape, digit, comma, n, arrow, ctrl, alt)
        assertEquals(Shortcut.Back, r(escape = true))
        assertEquals(Shortcut.Move(Dir.WEST), r(arrow = Arrow.LEFT, alt = true))
        assertEquals(Shortcut.Move(Dir.NORTH), r(arrow = Arrow.UP, alt = true))
        assertNull(r(arrow = Arrow.UP))
        assertEquals(Shortcut.OpenRoom(Room.SETTINGS), r(comma = true, ctrl = true))
        assertEquals(Shortcut.OpenRoom(Room.REPLIES), r(digit = 4, ctrl = true))
        assertEquals(Shortcut.NewSignal, r(n = true, ctrl = true))
        assertNull(r(digit = 9, ctrl = true))
        assertNull(r(n = true)) // a plain N types, it does not navigate
    }
}
