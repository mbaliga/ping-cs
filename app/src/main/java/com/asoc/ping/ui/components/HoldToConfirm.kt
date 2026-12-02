package com.asoc.ping.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.asystemofcells.hyle.cells.rememberHyleHaptics
import com.asystemofcells.hyle.theme.LocalHyleColors
import kotlinx.coroutines.launch

/** How long Send must be held (04-ROOMS-UX §4: ≥ 600 ms, a growing cell ring). */
const val HOLD_TO_CONFIRM_MS = 600

/**
 * The second step of every outbound send: press and hold until the ring closes. Releasing early
 * cancels; nothing is sent. TalkBack users get the same action as a long-click ("double-tap and
 * hold"), described as [effect] + "; hold to confirm". The caller has already shown the exact text.
 */
@Composable
fun HoldToConfirm(label: String, effect: String, onConfirm: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalHyleColors.current
    val haptics = rememberHyleHaptics()
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (enabled) c.violet else c.inset, shape)
            .semantics {
                role = Role.Button
                contentDescription = "$effect; hold to confirm"
                if (enabled) onLongClick(label = effect) { haptics.confirm(); onConfirm(); true }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown()
                    haptics.tap()
                    val run = scope.launch {
                        progress.snapTo(0f)
                        progress.animateTo(1f, tween(HOLD_TO_CONFIRM_MS, easing = LinearEasing))
                        haptics.confirm()
                        onConfirm()
                    }
                    waitForUpOrCancellation()
                    if (run.isActive) {
                        run.cancel()
                        scope.launch { progress.animateTo(0f, tween(150)) }
                    }
                }
            }
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val ring = if (enabled) c.onViolet else c.textDisabled
            Canvas(Modifier.size(22.dp)) {
                val sw = size.minDimension * 0.14f
                val inset = sw / 2
                drawCircle(ring.copy(alpha = 0.35f), radius = size.minDimension / 2 - inset, style = Stroke(sw))
                drawArc(ring, -90f, 360f * progress.value, useCenter = false, topLeft = Offset(inset, inset), size = Size(size.width - sw, size.height - sw), style = Stroke(sw))
            }
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) c.onViolet else c.textDisabled)
        }
    }
}
