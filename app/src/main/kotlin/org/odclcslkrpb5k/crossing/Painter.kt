package org.odclcslkrpb5k.crossing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.withClip
import kotlin.math.sin
import org.odclcslkrpb5k.crossing.core.Board
import org.odclcslkrpb5k.crossing.core.Ground
import org.odclcslkrpb5k.crossing.core.Land
import org.odclcslkrpb5k.crossing.core.Lane
import org.odclcslkrpb5k.crossing.core.Sprite
import org.odclcslkrpb5k.crossing.core.Sprites
import org.odclcslkrpb5k.crossing.core.World

/**
 * Draws a [World] onto the screen: the crossing's background, its stars, its movers in its land's
 * look, and her character at the frame's shown place (the screen eases her between cells; the world
 * only knows cells); over it, her stars in this land and the land's stepping stones. Pixel art is
 * scaled without smoothing, so it stays crisp. Main thread or the render thread only.
 */
class Painter {
    private val sprites: Map<Sprite, Bitmap> = Sprites.ALL.associateWith(::bitmap)
    private val crisp = Paint().apply { isFilterBitmap = false }
    private val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            setShadowLayer(SHADOW, 0f, 0f, Color.BLACK)
        }
    private val mirror = Matrix()
    private val rect = RectF()
    private val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    private var background: Bitmap? = null

    /** Seconds past the world's last tick, during [draw]: movers are drawn there. */
    private var between = 0.0

    /** The canvas being drawn on, only during [draw]. */
    private var target: Canvas? = null
    private var backgroundOf = 0
    private var cell = 1f
    private var left = 0f
    private var top = 0f

    /** Fits the board into a [width] by [height] screen, centred, in whole square cells. */
    fun layout(width: Int, height: Int) {
        cell = minOf(width / Board.COLS, height / Board.ROWS).coerceAtLeast(1).toFloat()
        left = (width - cell * Board.COLS) / 2
        top = (height - cell * Board.ROWS) / 2
        background = null
        text.textSize = cell * TEXT
    }

    fun draw(canvas: Canvas, world: World, frame: Frame) {
        this.between = frame.between
        target = canvas
        canvas.drawColor(Color.BLACK)
        val bg =
            background?.takeIf { backgroundOf == world.level.number }
                ?: Background.draw(world.level, cell.toInt()).also {
                    background = it
                    backgroundOf = world.level.number
                }
        canvas.drawBitmap(bg, left, top, crisp)
        canvas.withClip(left, top, left + cell * Board.COLS, top + cell * Board.ROWS) {
            playfield(world, frame)
        }
        put(Sprites.STAR, INSET, INSET, STAR_BADGE)
        canvas.drawText(
            "${frame.land.stars}",
            left + cell * (STAR_BADGE + INSET),
            top + cell * TEXT_BASE,
            text,
        )
        stones(canvas, world, frame)
        target = null
    }

    /**
     * The land's stepping stones, top centre: one per crossing, filled for each finished, the one
     * being crossed ringed.
     */
    private fun stones(canvas: Canvas, world: World, frame: Frame) {
        val r = cell * STONE
        val gap = r * STONE_GAP
        val first = left + cell * Board.COLS / 2 - gap * (Land.CROSSINGS - 1) / 2
        val y = top + cell * TEXT_BASE - r
        for (i in 1..Land.CROSSINGS) {
            val x = first + (i - 1) * gap
            shape.style = Paint.Style.FILL
            shape.color = if (i <= frame.land.done) STONE_DONE else STONE_TODO
            canvas.drawCircle(x, y, r, shape)
            shape.style = Paint.Style.STROKE
            shape.strokeWidth = r * if (i == world.level.crossing) STONE_RING_NOW else STONE_RING
            shape.color = if (i == world.level.crossing) Color.WHITE else STONE_EDGE
            canvas.drawCircle(x, y, r, shape)
        }
    }

    /** Stars, movers, and the foal (dizzy stars round her head after a bonk), inside the board. */
    private fun playfield(world: World, frame: Frame) {
        val shownX = frame.shownX
        val shownRow = frame.shownRow
        val bob = sin(world.seconds * BOB_SPEED).toFloat() * cell * BOB
        for ((row, col) in world.level.stars) {
            if (row !in world.taken && row !in world.kept)
                put(Sprites.STAR, col + INSET, row + INSET + bob / cell, 1 - 2 * INSET)
        }
        movers(world)
        // Safe after landing on her feet, she blinks; gliding, she is lifted off the water.
        val blink = world.safe && (world.tick / BLINK_TICKS) % 2 == 0L
        val lift = if (world.gliding) GLIDE_LIFT else 0f
        if (!blink) put(frame.hero, shownX - HALF, shownRow - lift, 1f)
        if (world.dizzy) {
            val spin = world.seconds * SPIN
            for (i in 0 until DIZZY_STARS) {
                val a = spin + i * 2 * Math.PI / DIZZY_STARS
                val x = shownX + (kotlin.math.cos(a) * DIZZY_RADIUS).toFloat() - DIZZY_SIZE / 2
                val y = shownRow - DIZZY_SIZE / 2 + (sin(a) * DIZZY_RADIUS / 2).toFloat()
                put(Sprites.STAR, x, y, DIZZY_SIZE)
            }
        }
        if (frame.celebrate > 0f) burst(shownX, shownRow + HALF, frame.celebrate)
        val freed = frame.land.freed
        if (freed != null && frame.celebrate > 0f) {
            // The creature the land frees, growing in the middle of the board.
            val size = FREED_SIZE * minOf(1f, frame.celebrate * 2)
            val y =
                Board.ROWS / 2f - size / 2 + sin(world.seconds * BOB_SPEED * 2).toFloat() * BOB * 4
            put(freed, Board.COLS / 2f - size / 2, y, size)
        }
    }

    /** At the rainbow: a ring of stars flies out from her and off the edge of the board. */
    private fun burst(x: Float, y: Float, progress: Float) {
        val radius = progress * BURST_RADIUS
        for (i in 0 until BURST_STARS) {
            val a = i * 2 * Math.PI / BURST_STARS + progress
            val sx = x + (kotlin.math.cos(a) * radius).toFloat() - BURST_SIZE / 2
            val sy = y + (sin(a) * radius).toFloat() - BURST_SIZE / 2
            put(Sprites.STAR, sx, sy, BURST_SIZE)
        }
    }

    private fun movers(world: World) {
        val t = world.laneTime + between * world.slowing
        world.level.lanes.forEachIndexed { row, lane ->
            if (lane.starts.isEmpty()) return@forEachIndexed
            val dive = lane.dive
            val flip = lane.speed < 0
            for (x in lane.movers(t)) {
                when {
                    // Turtles, one a cell: sinking before they dive, gone while under.
                    dive != null ->
                        if (!dive.isUnder(t)) {
                            val turtle =
                                if (dive.isSinking(t)) Sprites.TURTLE_SINKING else Sprites.TURTLE
                            tile(turtle, x, row, lane.length, flip)
                        }
                    // Crabs scuttle in a line, one a cell.
                    world.level.land == Land.BEACH && lane.ground == Ground.ROAD ->
                        tile(Sprites.CRAB, x, row, lane.length, flip = false)
                    else -> put(mover(world.level.land, lane), x, row.toFloat(), lane.length, flip)
                }
            }
        }
    }

    /** One picture per cell along a mover [length] cells long. */
    private fun tile(sprite: Sprite, x: Float, row: Int, length: Float, flip: Boolean) {
        var i = 0f
        while (i < length) {
            put(sprite, x + i, row.toFloat(), 1f, flip)
            i += 1f
        }
    }

    /** A whole mover's picture: carts and trucks, sleds and toboggans, logs and ice floes. */
    private fun mover(land: Land, lane: Lane): Sprite {
        val long = lane.length > SHORT_MOVER
        return when (lane.ground) {
            Ground.ROAD ->
                when (land) {
                    Land.SNOW -> if (long) Sprites.TOBOGGAN else Sprites.SLED
                    Land.MEADOW,
                    Land.BEACH -> if (long) Sprites.TRUCK else Sprites.CART
                }
            Ground.STREAM -> if (land == Land.SNOW) Sprites.FLOE else Sprites.LOG
            Ground.GRASS,
            Ground.ICE,
            Ground.GOAL -> Sprites.STAR
        }
    }

    /** Draws [sprite] with its top-left at cell ([x], [y]), [cells] wide, scaled to its aspect. */
    private fun put(sprite: Sprite, x: Float, y: Float, cells: Float, flip: Boolean = false) {
        val canvas = target ?: return
        val bitmap = sprites.getValue(sprite)
        val w = cells * cell
        val h = w * sprite.height / sprite.width
        val px = left + x * cell
        val py = top + y * cell + (cells.coerceAtMost(1f) * cell - h).coerceAtLeast(0f) / 2
        rect.set(px, py, px + w, py + h)
        if (!flip) {
            canvas.drawBitmap(bitmap, null, rect, crisp)
            return
        }
        mirror.setScale(-w / bitmap.width, h / bitmap.height)
        mirror.postTranslate(px + w, py)
        canvas.drawBitmap(bitmap, mirror, crisp)
    }

    private fun bitmap(sprite: Sprite): Bitmap =
        Bitmap.createBitmap(sprite.pixels(), sprite.width, sprite.height, Bitmap.Config.ARGB_8888)

    private companion object {
        const val HALF = 0.5f
        const val INSET = 0.15f
        const val BOB = 0.05f
        const val BOB_SPEED = 3.0
        const val SPIN = 4.0
        const val DIZZY_STARS = 3
        const val DIZZY_RADIUS = 0.45
        const val DIZZY_SIZE = 0.3f
        const val STAR_BADGE = 0.7f
        const val TEXT = 0.6f
        const val TEXT_BASE = 0.75f
        const val SHADOW = 6f
        const val BURST_STARS = 10
        const val BURST_RADIUS = 4f
        const val BURST_SIZE = 0.6f
        const val STONE = 0.22f
        const val STONE_GAP = 3f
        const val STONE_RING = 0.15f
        const val STONE_RING_NOW = 0.35f
        const val STONE_DONE = 0xFFFFD54F.toInt()
        const val STONE_TODO = 0xFF9E9E9E.toInt()
        const val STONE_EDGE = 0xFF5D4037.toInt()
        const val BLINK_TICKS = 6L
        const val GLIDE_LIFT = 0.2f
        const val FREED_SIZE = 3f
        const val SHORT_MOVER = 2.5f
    }
}

/** Where the screen shows things this frame, beyond the world itself. */
class Frame(
    /** Who she is playing as. */
    val hero: Sprite,
    /** Her shown centre, in cells, eased between cells. */
    val shownX: Float,
    val shownRow: Float,
    /** Seconds past the world's last tick: movers are drawn there. */
    val between: Double,
    /** How far through the celebration at the goal, 0 (none) to 1. */
    val celebrate: Float,
    /** What is shown of the land over the board. */
    val land: LandShown,
)

/** The land, over the board: her stars, its stepping stones, the creature it frees. */
class LandShown(
    /** Her stars in this land: those kept from before and those taken on this crossing. */
    val stars: Int,
    /** Crossings of this land she had finished before this one. */
    val done: Int,
    /** The creature this crossing frees, shown in its celebration; null for most crossings. */
    val freed: Sprite?,
)
