package org.odclcslkrpb5k.crossing.core

import kotlin.math.roundToInt

/** A hop the child asks for: a tap is up, a swipe is the other three. */
enum class Move {
    UP,
    DOWN,
    LEFT,
    RIGHT,
}

/** Where the character is: [x] is the centre in cells (col + 0.5 on land; anywhere on a log). */
data class Player(val x: Float, val row: Int) {
    /** The column the character stands in. */
    val col: Int
        get() = (x - HALF).roundToInt().coerceIn(0, Board.COLS - 1)

    companion object {
        const val HALF: Float = 0.5f

        fun at(col: Int, row: Int): Player = Player(col + HALF, row)
    }
}

/**
 * The game, as a value: each [step] is one fixed tick ([DT] seconds), so the same crossing, the
 * same character and the same moves always play out the same way. There is no game over and no
 * timer. A bonk (a cart on the road, or the stream with nothing underfoot) sends the character back
 * to the last safe row it stood on, a little dizzy for [DIZZY_TICKS], and takes nothing away.
 *
 * The movers keep their own clock, [laneTime]: after [HELP_AFTER] bonks on one crossing it runs a
 * little slower, and slower again after twice as many, so a crossing that keeps bumping her eases
 * off without saying so.
 *
 * The character's [power]: the bunny is bumped only where a cart covers her by more than
 * [NIMBLE_INSET] at each end; the kitten's first bump on a crossing leaves her where she is, safe
 * for [SAFE_TICKS]; the owl can be over open water for [GLIDE_TICKS] before she must land.
 */
data class World(
    val level: Level,
    val power: Power = Power.NONE,
    val tick: Long = 0,
    val laneTime: Double = 0.0,
    val player: Player = Player.at(Board.START_COL, Board.START_ROW),
    val checkpoint: Int = Board.START_ROW,
    /** Rows whose star she has taken on this crossing. */
    val taken: Set<Int> = emptySet(),
    /**
     * Rows whose star she kept on an earlier visit: not shown, and not there to take again, so the
     * stars left on a crossing played again are the ones she is missing.
     */
    val kept: Set<Int> = emptySet(),
    val bonks: Int = 0,
    /** Hops taken that moved her (a hop clamped at an edge, or ignored while dizzy, is none). */
    val hops: Int = 0,
    val dizzyUntil: Long = 0,
    /** The kitten's landing on her feet: used this crossing, and safe until this tick. */
    val saves: Int = 0,
    val safeUntil: Long = 0,
    /** The owl over open water since this tick; null when something is underfoot. */
    val glidingSince: Long? = null,
) {
    /** Real seconds since the crossing began: for what bobs and spins, not for the movers. */
    val seconds: Double
        get() = tick * DT

    /** The character reached the goal row; the screen celebrates and moves on. */
    val finished: Boolean
        get() = player.row == 0

    val dizzy: Boolean
        get() = tick < dizzyUntil

    /** Nothing can bump her: the kitten has just landed on her feet. */
    val safe: Boolean
        get() = tick < safeUntil

    val gliding: Boolean
        get() = glidingSince != null

    /** How fast the movers run now: slower after repeated bonks on this crossing. */
    val slowing: Double
        get() =
            when {
                bonks >= 2 * HELP_AFTER -> MORE_HELP
                bonks >= HELP_AFTER -> HELP
                else -> 1.0
            }

    /** One tick: the hop asked for (ignored while dizzy or finished), then the world moves on. */
    fun step(move: Move?): World {
        if (finished) return copy(tick = tick + 1)
        val hopped = if (move != null && !dizzy) hop(move) else this
        return hopped.advance()
    }

    private fun hop(move: Move): World {
        val p = player
        val onLand = level.lanes[p.row].ground != Ground.STREAM
        // On land the character always stands at a cell's centre; on a log it may be anywhere.
        val x = if (onLand) p.col + Player.HALF else p.x
        val moved =
            when (move) {
                Move.UP -> Player(x, p.row - 1)
                Move.DOWN -> Player(x, (p.row + 1).coerceAtMost(Board.START_ROW))
                Move.LEFT -> Player((x - 1).coerceAtLeast(Player.HALF), p.row)
                Move.RIGHT -> Player((x + 1).coerceAtMost(Board.COLS - Player.HALF), p.row)
            }
        // Landing on land snaps to the nearest cell, so a hop off a log lands squarely.
        val ground = level.lanes[moved.row].ground
        var landed = if (ground == Ground.STREAM) moved else Player.at(moved.col, moved.row)
        // A hop sideways onto ice slides one cell further, if there is room, over the cell it
        // first lands on: a star there is taken on the way.
        val over = landed.col
        if (ground == Ground.ICE && (move == Move.LEFT || move == Move.RIGHT)) {
            val slide = if (move == Move.LEFT) -1 else 1
            landed = Player.at((landed.col + slide).coerceIn(0, Board.COLS - 1), landed.row)
        }
        if (landed == player) return this
        return copy(player = landed, hops = hops + 1).arrived(over)
    }

    /**
     * A safe row the character reaches is its new checkpoint, and its star is taken if she lands on
     * it or slides over it on the way (from column [over]).
     */
    private fun arrived(over: Int): World {
        val row = player.row
        val ground = level.lanes[row].ground
        if (ground != Ground.GRASS && ground != Ground.ICE) return this
        val star = level.stars[row]
        val gets =
            star != null && (star == player.col || star == over) && row !in taken && row !in kept
        return copy(checkpoint = row, taken = if (gets) taken + row else taken)
    }

    /** Time moves on: a log carries the character; a cart or the water bonks it. */
    private fun advance(): World {
        val dt = DT * slowing
        val next = copy(tick = tick + 1, laneTime = laneTime + dt)
        val lane = level.lanes[player.row]
        val t = next.laneTime
        return when (lane.ground) {
            Ground.ROAD -> {
                val inset = if (power == Power.NIMBLE) NIMBLE_INSET else 0f
                if (lane.covers(player.x, t, inset)) next.bonk() else next
            }
            Ground.STREAM -> {
                // Carried no further than a hop can go: at the edge she stays on screen until the
                // log slides out from under her. Gliding, she is carried by nothing.
                val under = lane.covers(player.x, t)
                val carried =
                    if (!under) player.x
                    else
                        (player.x + lane.speed * dt.toFloat()).coerceIn(
                            Player.HALF,
                            Board.COLS - Player.HALF,
                        )
                val riding = next.copy(player = player.copy(x = carried))
                when {
                    lane.covers(carried, t) -> riding.copy(glidingSince = null)
                    power == Power.GLIDE -> riding.glide()
                    else -> riding.bonk()
                }
            }
            Ground.GRASS,
            Ground.ICE,
            Ground.GOAL -> next.copy(glidingSince = null)
        }
    }

    /** The owl over open water: aloft for a moment, then she must have landed on something. */
    private fun glide(): World {
        val since = glidingSince ?: tick
        return if (tick - since < GLIDE_TICKS) copy(glidingSince = since) else bonk()
    }

    private fun bonk(): World =
        when {
            safe -> this
            power == Power.LANDS_ON_FEET && saves == 0 ->
                copy(saves = 1, safeUntil = tick + SAFE_TICKS, glidingSince = null)
            else ->
                copy(
                    player = Player.at(Board.START_COL, checkpoint),
                    bonks = bonks + 1,
                    dizzyUntil = tick + DIZZY_TICKS,
                    glidingSince = null,
                )
        }

    companion object {
        /** Ticks per second: the simulation's fixed step, independent of the screen's rate. */
        const val RATE: Int = 60
        const val DT: Double = 1.0 / RATE

        /**
         * After a bonk, hops are ignored this long, so a frantic tap does not bonk again at once.
         */
        const val DIZZY_TICKS: Long = 36

        /**
         * Bonks on one crossing before the movers slow to [HELP], and twice as many to [MORE_HELP].
         */
        const val HELP_AFTER: Int = 3
        const val HELP: Double = 0.85
        const val MORE_HELP: Double = 0.7

        /** How much shorter each cart is, at each end, for the bunny. */
        const val NIMBLE_INSET: Float = 0.25f

        /** How long the kitten is safe after landing on her feet: time to hop out of the way. */
        const val SAFE_TICKS: Long = 90

        /** How long the owl can glide over open water. */
        const val GLIDE_TICKS: Long = 45
    }
}

/** What a tick did that the child should hear: one at most, the most important first. */
enum class Event {
    BONK,
    SAVED,
    GOAL,
    STAR,
    GLIDE,
    HOP,
}

/**
 * The event between [before] and this world, one tick apart on the same crossing, or null. A hop is
 * one the world counted: riding a log moves her without one, and a sideways hop on a log is one. A
 * new crossing is no event (its start is not a hop back down the board).
 */
fun World.eventSince(before: World): Event? =
    when {
        level != before.level -> null
        bonks > before.bonks -> Event.BONK
        saves > before.saves -> Event.SAVED
        finished && !before.finished -> Event.GOAL
        taken.size > before.taken.size -> Event.STAR
        gliding && !before.gliding -> Event.GLIDE
        hops > before.hops -> Event.HOP
        else -> null
    }
