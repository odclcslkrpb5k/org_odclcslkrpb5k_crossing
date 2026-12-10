package org.odclcslkrpb5k.crossing

import android.content.Context
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.abs
import kotlin.math.hypot
import org.odclcslkrpb5k.crossing.adapters.Speaker
import org.odclcslkrpb5k.crossing.core.Event
import org.odclcslkrpb5k.crossing.core.Ground
import org.odclcslkrpb5k.crossing.core.Hero
import org.odclcslkrpb5k.crossing.core.Heroes
import org.odclcslkrpb5k.crossing.core.Move
import org.odclcslkrpb5k.crossing.core.Sprite
import org.odclcslkrpb5k.crossing.core.Tones
import org.odclcslkrpb5k.crossing.core.World
import org.odclcslkrpb5k.crossing.core.eventSince

/**
 * The playfield. Each display frame (Choreographer) runs as many fixed world ticks as the time
 * since the last frame holds, then draws once, so the game runs at the same speed at 60 or 90 Hz. A
 * tap hops forward; a swipe hops that way. A finished crossing is celebrated for a moment (longer,
 * with the freed creature, when it finishes a land), then [onFinished] hears of it, once, and the
 * screen waits for what comes next: another crossing ([start]) or the map.
 */
class GameView(context: Context) :
    SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {
    private val painter = Painter()
    private val speaker = Speaker()
    private val moves = ArrayDeque<Move>()
    private val slop = context.resources.displayMetrics.density * SLOP_DP
    private var surface = false
    private var running = false
    private var lastNanos = 0L
    private var owed = 0L
    private var downX = 0f
    private var downY = 0f
    private var shownX = 0f
    private var shownRow = 0f
    private var bonksShown = 0
    private var celebrated = 0L
    private var multi = false
    private var levelShown = 0

    /** The finished crossing has been handed on; nothing more happens until [start]. */
    private var handed = false

    private var current: World? = null

    /** The world being played, as of the last frame. */
    val world: World?
        get() = current

    /** Starts playing [world], with her character shown where it stands. */
    fun start(world: World) {
        current = world
        celebrated = 0L
        handed = false
        moves.clear()
        snap(world)
    }

    /** A crossing was finished and celebrated: the world as it ended. */
    var onFinished: (World) -> Unit = {}

    /** Who she plays as: drawn as her, and heard when she hops. */
    var hero: Hero = Heroes.ALL.first()

    /** Her stars in this land from before this crossing, and its crossings already finished. */
    var banked: Int = 0
    var done: Int = 0

    /** The creature this crossing frees, celebrated at its end; null for most crossings. */
    var freed: Sprite? = null

    init {
        holder.addCallback(this)
    }

    fun resume() {
        running = true
        lastNanos = 0L
        if (surface) schedule()
    }

    /** Asks for the next frame, once: resume and a new surface both ask, and must not double. */
    private fun schedule() {
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun pause() {
        running = false
        // Taps made while paused (around a picker, say) must not hop her once play resumes.
        moves.clear()
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surface = true
        if (running) schedule()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        painter.layout(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surface = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        val w = current
        if (!running || !surface || w == null) return
        val elapsed = if (lastNanos == 0L) 0L else frameTimeNanos - lastNanos
        lastNanos = frameTimeNanos
        // A long stall (the app was in the background) is not played back as a burst of ticks.
        owed = (owed + elapsed).coerceAtMost(MAX_OWED_NANOS)
        var next: World = w
        while (owed >= TICK_NANOS) {
            owed -= TICK_NANOS
            val before = next
            next = tick(next)
            sound(before, next)
        }
        current = next
        ease(next, elapsed)
        val canvas = holder.lockHardwareCanvas()
        if (canvas != null) {
            val length = if (freed != null) FINALE_TICKS else CELEBRATE_TICKS
            val celebrate =
                if (celebrated == 0L) 0f
                else ((next.tick - celebrated).toFloat() / length).coerceAtMost(1f)
            val frame =
                Frame(
                    hero.sprite,
                    shownX,
                    shownRow,
                    between(),
                    celebrate,
                    LandShown(banked + next.taken.size, done, freed),
                )
            painter.draw(canvas, next, frame)
            holder.unlockCanvasAndPost(canvas)
        }
        schedule()
    }

    /** How far, in seconds, the screen is past the last tick: movers are drawn there, smoothly. */
    private fun between(): Double = owed / NANOS_PER_SECOND

    /** One sound for what a tick did (core [eventSince]). */
    private fun sound(before: World, after: World) {
        val tone =
            when (after.eventSince(before)) {
                Event.BONK -> Tones.BONK
                Event.SAVED -> Tones.SAVED
                Event.GOAL -> if (freed != null) Tones.LAND else Tones.GOAL
                Event.STAR -> Tones.STAR
                Event.GLIDE -> Tones.GLIDE
                Event.HOP -> hero.hop
                null -> null
            }
        tone?.let(speaker::play)
    }

    /** The view is gone for good: its sounds are let go. */
    fun release() = speaker.release()

    private fun tick(w: World): World {
        if (!w.finished) return w.step(moves.removeFirstOrNull())
        if (celebrated == 0L) celebrated = w.tick
        val length = if (freed != null) FINALE_TICKS else CELEBRATE_TICKS
        if (w.tick - celebrated < length) return w.step(null)
        if (!handed) {
            handed = true
            moves.clear()
            onFinished(w)
        }
        return w
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                multi = false
            }
            // A second finger makes the touch no hop at all: a palm or a pinch is not a swipe.
            MotionEvent.ACTION_POINTER_DOWN -> multi = true
            MotionEvent.ACTION_UP ->
                if (!multi) {
                    performClick()
                    val dx = event.x - downX
                    val dy = event.y - downY
                    val move =
                        when {
                            hypot(dx, dy) < slop -> Move.UP
                            abs(dx) > abs(dy) -> if (dx > 0) Move.RIGHT else Move.LEFT
                            else -> if (dy > 0) Move.DOWN else Move.UP
                        }
                    // A queue of two: a quick double tap hops twice; mashing does not pile up hops.
                    if (moves.size < MAX_QUEUED) moves.addLast(move)
                }
            else -> Unit
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()

    /**
     * The foal eases towards her cell on land, rides a log exactly, and jumps back after a bonk.
     */
    private fun ease(w: World, elapsedNanos: Long) {
        if (w.bonks != bonksShown || w.tick == 0L || w.level.number != levelShown) {
            snap(w)
            return
        }
        val k = (elapsedNanos / NANOS_PER_SECOND * EASE).toFloat().coerceIn(0f, 1f)
        val lane = w.level.lanes[w.player.row]
        // Riding (not gliding over open water), she moves exactly with what carries her.
        val riding = lane.ground == Ground.STREAM && !w.gliding
        shownRow += (w.player.row - shownRow) * k
        shownX =
            if (riding && abs(shownRow - w.player.row) < HALF) {
                w.player.x + lane.speed * (between() * w.slowing).toFloat()
            } else {
                shownX + (w.player.x - shownX) * k
            }
    }

    private fun snap(w: World) {
        levelShown = w.level.number
        shownX = w.player.x
        shownRow = w.player.row.toFloat()
        bonksShown = w.bonks
    }

    companion object {
        /** Every crossing is made from this seed, so a crossing is always the same crossing. */
        const val SEED: Long = 2026L
        private const val NANOS_PER_SECOND = 1e9
        private const val TICK_NANOS = (NANOS_PER_SECOND / World.RATE).toLong()
        private const val MAX_OWED_NANOS = TICK_NANOS * 6
        private const val CELEBRATE_TICKS = World.RATE * 2L
        private const val FINALE_TICKS = World.RATE * 4L
        private const val SLOP_DP = 24f
        private const val MAX_QUEUED = 2
        private const val EASE = 18.0
        private const val HALF = 0.5f
    }
}
