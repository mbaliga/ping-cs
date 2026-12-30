package com.asoc.ping.widget

/** Which "as of" words a layout has room for. The spoken description always carries the full ones. */
enum class AsOfWords { FULL, SHORT, NONE }

/**
 * One entry of the size map a widget hands the launcher: the face of [size], set in [skeleton] for a
 * place at least [widthDp] x [heightDp]. Line counts are the maxLines of that slot here; null leaves
 * the layout's own.
 */
data class Room(
    val size: WidgetSize,
    val skeleton: Skeleton,
    val widthDp: Float,
    val heightDp: Float,
    val lead: Int? = null,
    val text: Int? = null,
    val label: Int? = null,
    val caption: Int? = null,
    val asOfLines: Int? = null,
    val asOf: AsOfWords = AsOfWords.FULL,
    /** Show the face's few-words form ([WidgetFace.brief]) where it has one. */
    val brief: Boolean = false,
)

/**
 * How the one-line and small faces use the room they get. Two cells are too narrow for one-line slots
 * ("open inciden…"), so there the words wrap, a number sits above its words when the place is tall
 * enough, and a face with a few-words form uses it; at large text the header's "as of" is short, so
 * the widget's name keeps its place. Heights are added up from the lines each layout may use, at
 * [LINE] times their text size (WidgetResourcesTest explains the bound), so nothing is sliced.
 */
object WidgetRooms {
    /** At and above this font scale the words of a narrow layout no longer fit beside a number. */
    const val LARGE_TEXT = 1.16f
    const val WIDE_DP = 180f

    private const val LINE = 1.4f
    private const val SMALL_SP = 12f * LINE
    private const val BODY_SP = 14f * LINE
    private const val VALUE_SP = 24f * LINE

    fun of(kind: WidgetKind, fontScale: Float, face: (WidgetSize) -> WidgetFace): List<Room> {
        val scale = fontScale.coerceIn(1f, WidgetKind.MAX_FONT_SCALE)
        val large = scale >= LARGE_TEXT
        val points = kind.breakpoints(scale).associateBy { it.size }
        fun own(size: WidgetSize): Room {
            val p = points.getValue(size)
            val shortHeader = large && size >= WidgetSize.MEDIUM
            return Room(size, face(size).skeleton, p.widthDp.coerceAtLeast(WIDE_DP), p.heightDp, asOf = if (shortHeader) AsOfWords.SHORT else AsOfWords.FULL)
        }
        val small = own(WidgetSize.SMALL)
        val medium = own(WidgetSize.MEDIUM)
        val full = own(WidgetSize.LARGE)
        val dated = face(WidgetSize.SMALL).asOf != null
        val narrow = if (small.skeleton.value) smallStat(dated, scale, large) else smallLine(dated, scale, large)
        // The launcher takes the nearest size that fits, so a wide place needs an entry of its own at every
        // height a narrow layout has, or a tall one would be given the narrow layout.
        val wide = (listOf(small) + narrow.map { n ->
            if (n.heightDp >= medium.heightDp) medium.copy(heightDp = n.heightDp)
            else small.copy(heightDp = n.heightDp, text = n.text?.coerceAtLeast(small.skeleton.textLines))
        }).filter { it.heightDp < full.heightDp }
        val smalls = narrow + wide + medium + full
        // The one-line face stops where the small one starts, at either width.
        val tiny = tiny(face(WidgetSize.TINY), scale, large)
            .filter { t -> smalls.none { it.widthDp == t.widthDp && it.heightDp <= t.heightDp } }
        return (tiny + smalls).distinctBy { it.widthDp to it.heightDp }
    }

    /** One strip, then the same words on two and three lines with the "as of" mark under them. */
    private fun tiny(face: WidgetFace, scale: Float, large: Boolean): List<Room> = buildList {
        val narrow = WidgetKind.MIN_WIDTH_DP
        val strip = Room(WidgetSize.TINY, Skeleton.LINE_TINY, narrow, WidgetKind.MIN_HEIGHT_DP, brief = true)
        add(strip)
        add(strip.copy(widthDp = WIDE_DP, brief = large || face.asOf != null))
        for (lines in 2..3) {
            val height = 18f + scale * (lines * BODY_SP + if (face.asOf != null) SMALL_SP else 0f)
            val wrapped = Room(WidgetSize.TINY, Skeleton.LINE_WRAP, narrow, height, text = lines, asOfLines = 2, brief = true)
            add(wrapped)
            add(wrapped.copy(widthDp = WIDE_DP, brief = false))
        }
    }

    private fun smallStat(dated: Boolean, scale: Float, large: Boolean): List<Room> {
        fun tall(asOf: AsOfWords): Room {
            val asOfLines = if (!dated) 0 else if (asOf == AsOfWords.FULL) 2 else 1
            val height = 24f + scale * (VALUE_SP + 2 * BODY_SP + (2 + asOfLines) * SMALL_SP)
            return Room(WidgetSize.SMALL, Skeleton.STAT_TALL, WidgetKind.MIN_WIDTH_DP, height, label = 2, caption = 2, asOfLines = 2, asOf = asOf)
        }
        // Beside the number: two lines of words, then its detail, or that the data is stale.
        val beside = Room(
            WidgetSize.SMALL, Skeleton.STAT_SMALL, WidgetKind.MIN_WIDTH_DP, 20f + scale * (2 * BODY_SP + 2 * SMALL_SP),
            label = 2, caption = if (dated) 0 else 2, asOf = AsOfWords.SHORT,
        )
        return (if (large) listOf(tall(AsOfWords.SHORT), tall(AsOfWords.FULL)) else listOf(beside, tall(AsOfWords.FULL))).distinctBy { it.heightDp }
    }

    private fun smallLine(dated: Boolean, scale: Float, large: Boolean): List<Room> {
        fun line(lead: Int, text: Int, asOfLines: Int, asOf: AsOfWords) = Room(
            WidgetSize.SMALL, Skeleton.LINE_SMALL, WidgetKind.MIN_WIDTH_DP,
            24f + scale * (lead * SMALL_SP + text * BODY_SP + (if (dated) asOfLines else 0) * SMALL_SP),
            lead = lead, text = text, asOfLines = asOfLines, asOf = asOf, brief = large,
        )
        return listOf(
            line(if (dated && !large) 1 else 2, 2, 1, AsOfWords.SHORT),
            line(2, 3, 2, AsOfWords.FULL),
            line(2, 5, 2, AsOfWords.FULL),
        )
    }
}
