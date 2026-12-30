package com.asoc.ping.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which layout a launcher takes for a place, by its own rule: of the entries that fit, the nearest in size. */
class WidgetRoomsTest {
    private val faces = WidgetFaces(XmlWidgetText(), TestClock.clock())
    private val scales = listOf(1f, 1.15f, 1.3f, 1.5f, 1.8f, 2f)

    private fun rooms(kind: WidgetKind, scale: Float, snap: WidgetSnapshot) = WidgetRooms.of(kind, scale) { faces.face(kind, it, snap) }

    private fun List<Room>.at(w: Float, h: Float): Room =
        filter { it.widthDp <= w && it.heightDp <= h }.minByOrNull { (w - it.widthDp) * (w - it.widthDp) + (h - it.heightDp) * (h - it.heightDp) }
            ?: minByOrNull { it.widthDp * it.heightDp }!!

    @Test fun `a wide place never takes a narrow layout, nor a smaller face than it has room for`() {
        for (snap in listOf(richSnapshot(), freshSnapshot(), WidgetSnapshot(firstRun = true))) for (kind in WidgetKind.entries) for (scale in scales) {
            val rooms = rooms(kind, scale, snap)
            assertTrue("$kind x$scale: ${rooms.size} layouts", rooms.size <= 16)
            assertEquals("$kind x$scale", rooms.size, rooms.map { it.widthDp to it.heightDp }.toSet().size)
            for (w in listOf(203f, 276f, 350f)) for (h in 40..420 step 5) {
                val room = rooms.at(w, h.toFloat())
                assertEquals("$kind x$scale ${w}x$h: $room", WidgetRooms.WIDE_DP <= w, room.widthDp >= WidgetRooms.WIDE_DP)
                assertEquals("$kind x$scale ${w}x$h", kind.sizeFor(w, h.toFloat(), scale), room.size)
            }
        }
    }

    @Test fun `two cells wide, words wrap and a number sits above them`() {
        val stat = rooms(WidgetKind.OPEN_INCIDENTS, 1f, freshSnapshot())
        assertEquals(2, stat.at(130f, 102f).label)
        assertEquals(Skeleton.STAT_TALL, stat.at(130f, 220f).skeleton)
        assertEquals(Skeleton.STAT_TALL, rooms(WidgetKind.OPEN_INCIDENTS, 1.5f, richSnapshot()).at(130f, 220f).skeleton)
        val line = rooms(WidgetKind.SYNC_STATUS, 1f, richSnapshot()).at(130f, 220f)
        assertEquals(2, line.lead)
        assertEquals(5, line.text)
    }

    @Test fun `at large text one row says it in few words, on two lines, with the mark under them`() {
        for (kind in WidgetKind.entries) {
            val room = rooms(kind, 1.5f, richSnapshot()).at(130f, 102f)
            assertEquals("$kind", Skeleton.LINE_WRAP, room.skeleton)
            assertTrue("$kind", room.brief)
        }
        assertEquals("6 open incidents", faces.face(WidgetKind.OPEN_INCIDENTS, WidgetSize.TINY, richSnapshot()).brief)
        assertEquals("5 replies need you", faces.face(WidgetKind.REPLIES, WidgetSize.TINY, richSnapshot()).brief)
        assertEquals("✕ 1 failed", faces.face(WidgetKind.SYNC_STATUS, WidgetSize.TINY, richSnapshot()).brief)
        assertEquals("Nothing set up yet", faces.face(WidgetKind.TODAY, WidgetSize.TINY, WidgetSnapshot(firstRun = true)).brief)
    }

    @Test fun `short forms never take anything from the spoken description`() {
        val large = rooms(WidgetKind.OPEN_INCIDENTS, 1.5f, richSnapshot()).at(276f, 338f)
        assertEquals(AsOfWords.SHORT, large.asOf)
        val face = faces.face(WidgetKind.OPEN_INCIDENTS, WidgetSize.MEDIUM, richSnapshot())
        assertEquals("◌ Stale", face.asOfShort)
        assertTrue(face.description.contains("◌ Stale · Tue 09:00"))
        assertEquals("13:50", faces.face(WidgetKind.TODAY, WidgetSize.LARGE, freshSnapshot()).asOfShort)
        assertFalse(rooms(WidgetKind.OPEN_INCIDENTS, 1f, richSnapshot()).at(276f, 338f).asOf == AsOfWords.SHORT)
    }
}
