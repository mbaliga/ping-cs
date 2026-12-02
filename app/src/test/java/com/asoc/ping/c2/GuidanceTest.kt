package com.asoc.ping.c2

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import com.asoc.ping.ui.components.InfoText
import com.asoc.ping.ui.guidance.Guidance
import com.asoc.ping.ui.guidance.LocalGuidance
import com.asoc.ping.ui.theme.CsAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GuidanceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val copy = "Nothing is sent until you hold Send."

    private fun show(g: Guidance) = rule.setContent { CsAppTheme(true) { CompositionLocalProvider(LocalGuidance provides g) { InfoText(copy) } } }

    @Test fun `guide and work show explanations inline`() {
        show(Guidance.WORK)
        rule.onNodeWithText(copy).assertExists()
    }

    @Test fun `expert keeps them behind an info chip that opens on tap`() {
        show(Guidance.EXPERT)
        rule.onNodeWithText(copy).assertDoesNotExist()
        rule.onNodeWithContentDescription("Show explanation").performSemanticsAction(SemanticsActions.OnClick)
        rule.onNodeWithText(copy).assertExists()
    }

    @Test fun `an unknown stored value falls back to work`() {
        assertEquals(Guidance.WORK, Guidance.parse("nonsense"))
        assertEquals(Guidance.EXPERT, Guidance.parse("EXPERT"))
        assertEquals(Guidance.WORK, Guidance.parse(null))
    }
}
