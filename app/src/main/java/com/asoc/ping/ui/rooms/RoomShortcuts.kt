package com.asoc.ping.ui.rooms

/** What a hardware-keyboard shortcut asks for. Navigation only: no shortcut reaches confirm, send or accept. */
sealed interface Shortcut {
    data object Back : Shortcut
    data class OpenRoom(val room: Room) : Shortcut
    data class Move(val dir: Dir) : Shortcut
    data object NewSignal : Shortcut
}

enum class Arrow { UP, DOWN, LEFT, RIGHT }

/**
 * Esc = back; Alt+arrows = move between rooms; Ctrl+1…4 = Inbox, Projects, Incidents, Replies;
 * Ctrl+, = Settings; Ctrl+N = add a signal by hand. Pure so the map is unit-tested.
 */
object RoomShortcuts {
    fun resolve(escape: Boolean, digit: Int?, comma: Boolean, n: Boolean, arrow: Arrow?, ctrl: Boolean, alt: Boolean): Shortcut? = when {
        escape && !ctrl && !alt -> Shortcut.Back
        alt && !ctrl && arrow != null -> Shortcut.Move(
            when (arrow) { Arrow.UP -> Dir.NORTH; Arrow.DOWN -> Dir.SOUTH; Arrow.LEFT -> Dir.WEST; Arrow.RIGHT -> Dir.EAST },
        )
        ctrl && comma -> Shortcut.OpenRoom(Room.SETTINGS)
        ctrl && n -> Shortcut.NewSignal
        ctrl && digit != null -> when (digit) {
            1 -> Shortcut.OpenRoom(Room.INBOX); 2 -> Shortcut.OpenRoom(Room.PROJECTS)
            3 -> Shortcut.OpenRoom(Room.INCIDENTS); 4 -> Shortcut.OpenRoom(Room.REPLIES); else -> null
        }
        else -> null
    }
}
