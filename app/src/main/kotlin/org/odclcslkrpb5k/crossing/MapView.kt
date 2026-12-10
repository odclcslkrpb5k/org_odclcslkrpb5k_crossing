package org.odclcslkrpb5k.crossing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.withClip
import kotlin.math.hypot
import kotlin.math.sin
import org.odclcslkrpb5k.crossing.core.Hero
import org.odclcslkrpb5k.crossing.core.Heroes
import org.odclcslkrpb5k.crossing.core.Land
import org.odclcslkrpb5k.crossing.core.Progress
import org.odclcslkrpb5k.crossing.core.Sprite
import org.odclcslkrpb5k.crossing.core.Sprites

/**
 * The map: a winding path through the lands, each an island showing what is crossed there. Under
 * each, its stepping stones (gold for each crossing finished) and, under them, her stars there out
 * of all there are, ringed gold once she has them all; beside, the creature it frees (a dark shape
 * until then). A land not yet open is grey, with a lock. A cloud with a question mark waits at the
 * end of the path for lands to come. Her character stands on the land she played last. A tap on an
 * open land plays it ([onPlay]). No words: numbers and pictures only.
 */
class MapView(context: Context) : View(context) {
    private val bitmaps = mutableMapOf<Pair<Sprite, Boolean>, Bitmap>()
    private val crisp = Paint().apply { isFilterBitmap = false }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
        }
    private val text =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
    private val rect = RectF()
    private val path = Path()
    private val circle = Path()

    /** What the map shows; set before it is first drawn. */
    var progress: Progress = Progress()
        set(value) {
            field = value
            invalidate()
        }

    /** Who she plays as, standing on the land she played last. */
    var hero: Hero = Heroes.ALL.first()
        set(value) {
            field = value
            invalidate()
        }

    /** Every star there is in each land, worked out once from the game's crossings. */
    var starsThereAre: Map<Land, Int> = emptyMap()
        set(value) {
            field = value
            invalidate()
        }

    var onPlay: (Land) -> Unit = {}

    private var downX = 0f
    private var downY = 0f

    /** Where land [i] (or the cloud, one past the last) sits: its centre, in pixels. */
    private fun spot(i: Int): Pair<Float, Float> =
        (width * (FIRST_X + i * STEP_X)) to (height * if (i % 2 == 0) LOW_Y else HIGH_Y)

    private val radius: Float
        get() = height * RADIUS

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BACKGROUND)
        trail(canvas)
        Land.entries.forEach { land -> island(canvas, land) }
        cloud(canvas)
        val (x, y) = spot(progress.last.ordinal)
        val bob = sin(SystemClock.uptimeMillis() / BOB_MS) * radius * BOB
        val size = radius * HERO_SIZE
        put(
            canvas,
            bitmap(hero.sprite),
            x - size / 2,
            y - radius - size * HERO_RISE + bob.toFloat(),
            size,
        )
        // The hero bobs: the map keeps drawing while it is shown.
        postInvalidateOnAnimation()
    }

    /** A dashed path from island to island, on to the cloud. */
    private fun trail(canvas: Canvas) {
        path.reset()
        for (i in 0..Land.entries.size) {
            val (x, y) = spot(i)
            if (i == 0) path.moveTo(x, y)
            else {
                val (px, py) = spot(i - 1)
                path.cubicTo((px + x) / 2, py, (px + x) / 2, y, x, y)
            }
        }
        line.color = TRAIL
        line.strokeWidth = radius * TRAIL_WIDTH
        line.pathEffect = DashPathEffect(floatArrayOf(radius * DASH, radius * DASH), 0f)
        canvas.drawPath(path, line)
        line.pathEffect = null
    }

    private fun island(canvas: Canvas, land: Land) {
        val (x, y) = spot(land.ordinal)
        val r = radius
        val open = progress.isOpen(land)
        val colors = Palette.of(land)
        val all = starsThereAre[land]
        if (open && all != null && progress.starsIn(land) >= all) {
            fill.color = GOLD
            canvas.drawCircle(x, y, r * ALL_STARS_RING, fill)
        }
        circle.reset()
        circle.addCircle(x, y, r, Path.Direction.CW)
        canvas.withClip(circle) {
            // A little scene: the land's ground over its water, a mover on each.
            fill.color = colors.ground
            drawRect(x - r, y - r, x + r, y + r, fill)
            fill.color = colors.road
            drawRect(x - r, y - r * ROAD_TOP, x + r, y + r * ROAD_BOTTOM, fill)
            fill.color = colors.water
            drawRect(x - r, y + r * WATER_TOP, x + r, y + r, fill)
            val (rider, swimmer) = scene(land)
            put(this, bitmap(rider), x - r * RIDER_X, y - r * ROAD_TOP, r * RIDER_SIZE)
            put(
                this,
                bitmap(swimmer),
                x - r * SWIMMER_X,
                y + r * WATER_TOP + r * SWIMMER_DROP,
                r * SWIMMER_SIZE,
            )
            if (!open) drawColor(LOCKED)
        }
        line.color = if (open) colors.speck else LOCK
        line.strokeWidth = r * EDGE
        canvas.drawCircle(x, y, r, line)
        if (!open) lock(canvas, x, y, r)
        stones(canvas, land, x, y + r * STONES_BELOW)
        if (open) starCount(canvas, land, x, y)
        Heroes.freedBy(land)?.let { h ->
            val freed = land in progress.finished
            val size = r * CREATURE_SIZE
            put(
                canvas,
                bitmap(Heroes.ALL[h].sprite, dark = !freed),
                x + r * CREATURE_X,
                y + r * CREATURE_Y,
                size,
            )
        }
    }

    /** Her stars in [land] out of all there are, with a star, above its island at ([x], [y]). */
    private fun starCount(canvas: Canvas, land: Land, x: Float, y: Float) {
        val r = radius
        val all = starsThereAre[land]
        text.textSize = r * TEXT_SIZE
        val label = "${progress.starsIn(land)}/${all ?: "?"}"
        canvas.drawText(label, x + r * STAR_SIZE / 2, y + r * STARS_BELOW, text)
        val left = x - text.measureText(label) / 2 - r * STAR_SIZE * STAR_LEFT
        put(
            canvas,
            bitmap(Sprites.STAR),
            left,
            y + r * (STARS_BELOW - STAR_SIZE * STAR_UP),
            r * STAR_SIZE,
        )
    }

    /** What moves in [land]: on its road, and on its water. */
    private fun scene(land: Land): Pair<Sprite, Sprite> =
        when (land) {
            Land.MEADOW -> Sprites.CART to Sprites.LOG
            Land.SNOW -> Sprites.SLED to Sprites.FLOE
            Land.BEACH -> Sprites.CRAB to Sprites.TURTLE
        }

    /** A padlock: a grey body and shackle. */
    private fun lock(canvas: Canvas, x: Float, y: Float, r: Float) {
        line.color = LOCK
        line.strokeWidth = r * LOCK_SHACKLE
        rect.set(
            x - r * LOCK_W / SHACKLE_NARROW,
            y - r * LOCK_H,
            x + r * LOCK_W / SHACKLE_NARROW,
            y,
        )
        canvas.drawArc(rect, HALF_TURN, HALF_TURN, false, line)
        fill.color = LOCK
        rect.set(x - r * LOCK_W / 2, y - r * LOCK_H / 2, x + r * LOCK_W / 2, y + r * LOCK_H / 2)
        canvas.drawRoundRect(rect, r * LOCK_CORNER, r * LOCK_CORNER, fill)
    }

    private fun stones(canvas: Canvas, land: Land, cx: Float, y: Float) {
        val r = radius * STONE
        val gap = r * STONE_GAP
        val done = progress.of(land).done
        for (i in 0 until Land.CROSSINGS) {
            val x = cx - gap * (Land.CROSSINGS - 1) / 2 + i * gap
            fill.color = if (i < done) GOLD else STONE_TODO
            canvas.drawCircle(x, y, r, fill)
            line.color = STONE_EDGE
            line.strokeWidth = r * STONE_RING
            canvas.drawCircle(x, y, r, line)
        }
    }

    /** More lands to come: a cloud with a question mark at the end of the path. */
    private fun cloud(canvas: Canvas) {
        val (x, y) = spot(Land.entries.size)
        val r = radius
        fill.color = Color.WHITE
        for ((dx, dy, s) in CLOUD) canvas.drawCircle(x + dx * r, y + dy * r, s * r, fill)
        text.textSize = r * QUESTION
        canvas.drawText("?", x, y + r * QUESTION * BASELINE, text)
    }

    /** [sprite]'s picture, or with [dark] a shadow of it; made once. */
    private fun bitmap(sprite: Sprite, dark: Boolean = false): Bitmap =
        bitmaps.getOrPut(sprite to dark) {
            val pixels = sprite.pixels()
            if (dark) for (i in pixels.indices) if (pixels[i] != 0) pixels[i] = SHADOW
            Bitmap.createBitmap(pixels, sprite.width, sprite.height, Bitmap.Config.ARGB_8888)
        }

    /** Draws [picture] [size] pixels wide, keeping its shape, with its top-left at ([x], [y]). */
    private fun put(canvas: Canvas, picture: Bitmap, x: Float, y: Float, size: Float) {
        rect.set(x, y, x + size, y + size * picture.height / picture.width)
        canvas.drawBitmap(picture, null, rect, crisp)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                val land =
                    Land.entries.firstOrNull { l ->
                        val (x, y) = spot(l.ordinal)
                        hypot(event.x - x, event.y - y) < radius * TOUCH &&
                            hypot(downX - x, downY - y) < radius * TOUCH
                    }
                if (land != null && progress.isOpen(land)) onPlay(land)
            }
            else -> Unit
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    private companion object {
        const val FIRST_X = 0.14f
        const val STEP_X = 0.24f
        const val LOW_Y = 0.6f
        const val HIGH_Y = 0.36f
        const val RADIUS = 0.13f
        const val TOUCH = 1.3f
        const val BOB_MS = 300.0
        const val BOB = 0.06
        const val HERO_SIZE = 0.8f
        const val HERO_RISE = 0.75f
        const val TRAIL_WIDTH = 0.08f
        const val DASH = 0.18f
        const val ALL_STARS_RING = 1.14f
        const val ROAD_TOP = 0.3f
        const val ROAD_BOTTOM = 0.1f
        const val WATER_TOP = 0.3f
        const val RIDER_X = 0.55f
        const val RIDER_SIZE = 0.9f
        const val SWIMMER_X = 0.75f
        const val SWIMMER_DROP = 0.15f
        const val SWIMMER_SIZE = 1.3f
        const val EDGE = 0.07f
        const val STONES_BELOW = 1.3f
        const val STARS_BELOW = 1.78f
        const val TEXT_SIZE = 0.32f
        const val STAR_SIZE = 0.32f
        const val CREATURE_SIZE = 0.55f
        const val CREATURE_X = 0.75f
        const val CREATURE_Y = 0.35f
        const val STONE = 0.1f
        const val STONE_GAP = 2.8f
        const val STONE_RING = 0.25f
        const val LOCK_W = 0.5f
        const val LOCK_H = 0.45f
        const val LOCK_SHACKLE = 0.09f
        const val LOCK_CORNER = 0.08f
        const val QUESTION = 0.9f
        const val BASELINE = 0.33f
        const val STAR_LEFT = 0.7f
        const val STAR_UP = 0.8f
        const val SHACKLE_NARROW = 3f
        const val HALF_TURN = 180f
        const val BACKGROUND = 0xFFE8F5E9.toInt()
        const val TRAIL = 0xFFBCAAA4.toInt()
        const val GOLD = 0xFFFFD54F.toInt()
        const val STONE_TODO = 0xFFE0E0E0.toInt()
        const val STONE_EDGE = 0xFF8D6E63.toInt()
        const val LOCKED = 0xAA9E9E9E.toInt()
        const val LOCK = 0xFF616161.toInt()
        const val SHADOW = 0xFF616161.toInt()
        const val TEXT = 0xFF4E342E.toInt()

        /** The cloud's puffs: centre offsets and sizes, in island radii. */
        val CLOUD =
            listOf(
                Triple(-0.45f, 0.1f, 0.5f),
                Triple(0.45f, 0.1f, 0.5f),
                Triple(0f, -0.15f, 0.62f),
                Triple(0f, 0.25f, 0.5f),
            )
    }
}
