package com.asoc.ping.ui.rooms

/**
 * The room grammar (docs/design/2026-11/04-ROOMS-UX.md §1–§2): Inbox at the origin, four cardinal
 * rooms around it. Pure, so movement, back and RTL mirroring are unit-tested.
 */
enum class Room(val label: String, val glyph: String) {
    INBOX("Inbox", "●"),
    INCIDENTS("Incidents", "▲"),
    PROJECTS("Projects", "◀"),
    REPLIES("Replies", "▶"),
    SETTINGS("Settings", "▼"),
}

enum class Dir { NORTH, SOUTH, WEST, EAST }

object RoomMap {
    val origin = Room.INBOX

    /** Compass order, left to right: west, north, origin, south, east. */
    val compass = listOf(Room.PROJECTS, Room.INCIDENTS, Room.INBOX, Room.SETTINGS, Room.REPLIES)

    fun dirOf(room: Room): Dir? = when (room) {
        Room.INBOX -> null
        Room.INCIDENTS -> Dir.NORTH
        Room.SETTINGS -> Dir.SOUTH
        Room.PROJECTS -> Dir.WEST
        Room.REPLIES -> Dir.EAST
    }

    private fun opposite(d: Dir) = when (d) { Dir.NORTH -> Dir.SOUTH; Dir.SOUTH -> Dir.NORTH; Dir.WEST -> Dir.EAST; Dir.EAST -> Dir.WEST }

    /** Rooms are laid out in screen space; in a right-to-left locale west and east swap. */
    fun physical(dir: Dir, rtl: Boolean): Dir = if (!rtl) dir else when (dir) { Dir.WEST -> Dir.EAST; Dir.EAST -> Dir.WEST; else -> dir }

    /**
     * Moving [dir] from [from]: the origin opens the cardinal room in that direction; a cardinal room
     * returns to the origin only in the opposite direction (there is no room beyond a cardinal one).
     */
    fun move(from: Room, dir: Dir): Room {
        val at = dirOf(from) ?: return when (dir) {
            Dir.NORTH -> Room.INCIDENTS; Dir.SOUTH -> Room.SETTINGS; Dir.WEST -> Room.PROJECTS; Dir.EAST -> Room.REPLIES
        }
        return if (dir == opposite(at)) origin else from
    }

    /** System Back from a cardinal room returns to the origin; at the origin Back leaves the app (null). */
    fun back(from: Room): Room? = if (from == origin) null else origin
}
