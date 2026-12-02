package com.asoc.ping.ui.rooms

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.asystemofcells.hyle.cells.HyleTabBar
import com.asystemofcells.hyle.cells.HyleTabSpec
import kotlin.math.abs
import kotlin.math.hypot

/** Which room is showing. Survives rotation and process death. */
@Stable
class RoomState(initial: Room = RoomMap.origin) {
    var room by mutableStateOf(initial)

    fun go(dir: Dir, rtl: Boolean) { room = RoomMap.move(room, RoomMap.physical(dir, rtl)) }
    fun open(r: Room) { room = r }

    companion object {
        val Saver = Saver<RoomState, String>(save = { it.room.name }, restore = { RoomState(Room.valueOf(it)) })
    }
}

@Composable
fun rememberRoomState(): RoomState = rememberSaveable(saver = RoomState.Saver) { RoomState() }

/**
 * The room shell (04-ROOMS-UX §1). Every gesture has a non-gesture twin:
 *  - compass at the bottom (tap), header drag (swipe), Alt+arrows (keyboard), TalkBack custom actions;
 *  - Back from a cardinal room returns to the origin;
 *  - a two-finger pinch together on the origin, or the header's Overview action, zooms out to Pulse.
 * Room moves start on the header and compass rather than anywhere on screen: lists scroll vertically,
 * rows have their own swipes, and the screen edges belong to system Back.
 */
@Composable
fun RoomShell(
    state: RoomState,
    onZoomOut: () -> Unit,
    content: @Composable (room: Room, headerDrag: Modifier) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val holder = rememberSaveableStateHolder()
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    BackHandler(enabled = state.room != RoomMap.origin) { RoomMap.back(state.room)?.let(state::open) }

    // Swipe the content the way you would drag a map: dragging right reveals the room to the west.
    val headerDrag = Modifier.pointerInput(rtl) {
        var total = Offset.Zero
        detectDragGestures(
            onDragStart = { total = Offset.Zero },
            onDragEnd = {
                if (maxOf(abs(total.x), abs(total.y)) >= threshold) {
                    val dir = if (abs(total.x) >= abs(total.y)) { if (total.x > 0) Dir.WEST else Dir.EAST } else { if (total.y > 0) Dir.NORTH else Dir.SOUTH }
                    state.go(dir, rtl)
                }
            },
        ) { change, amount -> change.consume(); total += amount }
    }
    val pinchOut = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var start = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.filter { it.pressed }
                if (down.isEmpty()) break
                if (down.size >= 2) {
                    val d = hypot(down[0].position.x - down[1].position.x, down[0].position.y - down[1].position.y)
                    if (start == 0f) start = d
                    else if (d < start * 0.7f) { onZoomOut(); break }
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().semantics {
            customActions = Room.entries.filter { it != state.room }.map { r -> CustomAccessibilityAction("Go to ${r.label}") { state.open(r); true } } +
                if (state.room == RoomMap.origin) listOf(CustomAccessibilityAction("Overview of the week") { onZoomOut(); true }) else emptyList()
        },
    ) {
        Box(Modifier.weight(1f).fillMaxWidth().then(if (state.room == RoomMap.origin) pinchOut else Modifier)) {
            AnimatedContent(
                targetState = state.room,
                transitionSpec = {
                    val d = RoomMap.dirOf(targetState) ?: RoomMap.dirOf(initialState)?.let { RoomMapOpposite(it) }
                    val enter = when (d) {
                        Dir.WEST -> slideInHorizontally(tween(220)) { -it / 6 }
                        Dir.EAST -> slideInHorizontally(tween(220)) { it / 6 }
                        Dir.NORTH -> slideInVertically(tween(220)) { -it / 6 }
                        Dir.SOUTH -> slideInVertically(tween(220)) { it / 6 }
                        null -> slideInHorizontally(tween(0)) { 0 }
                    }
                    (enter + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
                },
                label = "room",
            ) { room ->
                holder.SaveableStateProvider(room.name) { content(room, headerDrag) }
            }
        }
        Compass(state.room, onSelect = state::open)
    }
}

private fun RoomMapOpposite(d: Dir) = when (d) { Dir.NORTH -> Dir.SOUTH; Dir.SOUTH -> Dir.NORTH; Dir.WEST -> Dir.EAST; Dir.EAST -> Dir.WEST }

/** The compass: Hyle's tab bar, one cell per room in spatial order, glyph + word in every cell. */
@Composable
fun Compass(current: Room, onSelect: (Room) -> Unit) {
    val rooms = RoomMap.compass
    HyleTabBar(
        tabs = rooms.map { r -> HyleTabSpec(r.label) { tint -> drawRoomGlyph(r, tint) } },
        selected = rooms.indexOf(current),
        onSelect = { onSelect(rooms[it]) },
        position = "BOTTOM",
    )
}

private fun DrawScope.drawRoomGlyph(r: Room, tint: androidx.compose.ui.graphics.Color) {
    val w = size.width; val h = size.height; val sw = w * 0.1f
    fun line(x0: Float, y0: Float, x1: Float, y1: Float) = drawLine(tint, Offset(x0 * w, y0 * h), Offset(x1 * w, y1 * h), strokeWidth = sw)
    when (r) {
        Room.INBOX -> { drawCircle(tint, radius = w * 0.22f); drawCircle(tint, radius = w * 0.4f, style = Stroke(sw)) }
        Room.INCIDENTS -> { line(0.5f, 0.15f, 0.2f, 0.6f); line(0.5f, 0.15f, 0.8f, 0.6f); line(0.5f, 0.15f, 0.5f, 0.88f) }
        Room.SETTINGS -> { line(0.5f, 0.85f, 0.2f, 0.4f); line(0.5f, 0.85f, 0.8f, 0.4f); line(0.5f, 0.85f, 0.5f, 0.12f) }
        Room.PROJECTS -> { line(0.15f, 0.5f, 0.6f, 0.2f); line(0.15f, 0.5f, 0.6f, 0.8f); line(0.15f, 0.5f, 0.88f, 0.5f) }
        Room.REPLIES -> { line(0.85f, 0.5f, 0.4f, 0.2f); line(0.85f, 0.5f, 0.4f, 0.8f); line(0.85f, 0.5f, 0.12f, 0.5f) }
    }
}
