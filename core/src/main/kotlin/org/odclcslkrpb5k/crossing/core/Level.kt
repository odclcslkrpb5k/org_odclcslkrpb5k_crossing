package org.odclcslkrpb5k.crossing.core

import kotlin.math.floor
import kotlin.random.Random

/** The playfield: the tablet's landscape screen in square cells, row 0 at the top. */
object Board {
    const val COLS: Int = 16
    const val ROWS: Int = 10

    /** The row the character starts each crossing on, at the bottom. */
    const val START_ROW: Int = ROWS - 1

    /** The column the character starts on, and comes back to after a bonk. */
    const val START_COL: Int = COLS / 2
}

/**
 * The places she crosses, in the order they open on the map. Each is [CROSSINGS] crossings, each a
 * little harder than the last, and brings one thing of its own: Snowy Hills has ice, the Beach has
 * turtles that dive. A land's place is its saved number, so only append.
 */
enum class Land {
    MEADOW,
    SNOW,
    BEACH;

    companion object {
        /** Crossings in a land: its stepping stones on the map. */
        const val CROSSINGS: Int = 5
    }
}

/**
 * What a row is made of. Grass, ice and the goal are safe; a road has carts; a stream has logs. Ice
 * is slippery: a hop sideways onto it slides one cell further. Saved nowhere, but appended to.
 */
enum class Ground {
    GRASS,
    ROAD,
    STREAM,
    GOAL,
    ICE;

    /** Somewhere she can stand without anything to ride: a checkpoint, and where stars wait. */
    val safe: Boolean
        get() = this == GRASS || this == ICE || this == GOAL
}

/**
 * Turtles that dive together: in each [period] seconds they are under the water for the last
 * [under] seconds, starting [phase] seconds into the cycle. For [WARN] seconds before they go under
 * they are sinking, which the screen shows, so a careful child can see it coming.
 */
data class Dive(val period: Float, val under: Float, val phase: Float) {
    init {
        require(period > under + WARN && under > 0f) { "dive" }
    }

    private fun at(seconds: Double): Double {
        val t = seconds + phase
        return t - period * floor(t / period)
    }

    /** Whether the turtles are under at [seconds]: nothing to stand on. */
    fun isUnder(seconds: Double): Boolean = at(seconds) >= period - under

    /** Whether they are about to go under at [seconds]. */
    fun isSinking(seconds: Double): Boolean =
        at(seconds).let {
            it >= period - under - WARN && it < period - under
        }

    companion object {
        const val WARN: Float = 0.8f
    }
}

/**
 * One row. Its movers (carts on a road, logs on a stream) are each [length] cells long and move
 * [speed] cells a second (negative: leftwards), wrapping around a loop of [loop] cells that is
 * longer than the board, so each one leaves the screen on one side before it comes back on the
 * other. A safe row has none. Where a mover is depends only on the lane's time, never on what
 * happened before: the same time always gives the same picture. A stream's movers may [dive].
 */
data class Lane(
    val ground: Ground,
    val speed: Float = 0f,
    val length: Float = 0f,
    val starts: List<Float> = emptyList(),
    val loop: Float = Board.COLS.toFloat(),
    val dive: Dive? = null,
) {
    init {
        require(loop >= Board.COLS) { "loop" }
        require(starts.isEmpty() || length > 0f) { "length" }
        require(ground == Ground.ROAD || ground == Ground.STREAM || starts.isEmpty()) { "movers" }
        require(dive == null || ground == Ground.STREAM) { "only turtles dive" }
    }

    /** Each mover's left edge at [seconds], in [-length, loop - length). */
    fun movers(seconds: Double): List<Float> = starts.map { start ->
        val moved = start + speed * seconds
        (moved - loop * floor((moved + length) / loop)).toFloat()
    }

    /**
     * Whether a mover covers the point [x] (in cells, a cell's centre is at col + 0.5), counting
     * each mover [inset] cells shorter at both ends; diving turtles cover nothing.
     */
    fun covers(x: Float, seconds: Double, inset: Float = 0f): Boolean =
        dive?.isUnder(seconds) != true &&
            movers(seconds).any { left -> x >= left + inset && x < left + length - inset }
}

/**
 * One crossing: its land, its place in the land (1 to [Land.CROSSINGS]), its rows top to bottom,
 * and where its stars wait (row to column). Made from those and a seed only, so a crossing can be
 * played again exactly, and a test can play every one.
 */
data class Level(
    val land: Land,
    val crossing: Int,
    /** How fast its movers run, before each lane's own variation: it rises as crossings go on. */
    val pace: Float,
    val lanes: List<Lane>,
    val stars: Map<Int, Int>,
) {
    init {
        require(crossing in 1..Land.CROSSINGS) { "crossing" }
        require(lanes.size == Board.ROWS) { "rows" }
        require(lanes.first().ground == Ground.GOAL) { "goal" }
        require(lanes[Board.START_ROW].ground == Ground.GRASS) { "start" }
        require(
            stars.all { (row, col) ->
                row != Board.START_ROW &&
                    lanes[row].ground.let { it == Ground.GRASS || it == Ground.ICE } &&
                    col in 0 until Board.COLS
            }
        ) {
            "stars"
        }
    }

    /** One number for the crossing across every land, from 1: the order they are played in. */
    val number: Int
        get() = land.ordinal * Land.CROSSINGS + crossing

    /** The rows with stars, top to bottom: a star's index here is its bit in the saved progress. */
    val starRows: List<Int>
        get() = stars.keys.sorted()

    companion object {
        /** Hazard rows (roads and streams) in each crossing of a land, out of the eight between. */
        private val HAZARDS = listOf(4, 5, 5, 6, 6)

        /** Rows between the goal and the start. */
        private const val MIDDLE = Board.ROWS - 2

        /**
         * Crossing [crossing] of [land]. Each crossing is harder than the one before, and each land
         * starts harder than the last: faster movers, more hazard rows in longer runs, more carts
         * (and trucks), shorter logs. Neighbouring lanes run opposite ways. Carts leave gaps of at
         * least [MIN_ROAD_GAP] cells; logs are never shorter than [MIN_LOG]. Between runs of
         * hazards there is always somewhere safe to stand.
         */
        fun make(land: Land, crossing: Int, seed: Long): Level {
            require(crossing in 1..Land.CROSSINGS) { "crossing" }
            val step = crossing - 1
            val random = Random(seed * LEVEL_MIX + land.ordinal * LAND_MIX + crossing)
            val pace = 1f + step * PACE_STEP + land.ordinal * LAND_PACE
            val rows = layout(land, step, random)
            val lanes = rows.mapIndexed { row, ground ->
                val direction = if (row % 2 == 0) 1f else -1f
                val turtles =
                    land == Land.BEACH &&
                        step >= 1 &&
                        ground == Ground.STREAM &&
                        rows[row - 1] != Ground.STREAM
                when (ground) {
                    Ground.ROAD -> road(random, pace * direction, step)
                    Ground.STREAM ->
                        if (turtles) turtles(random, pace * direction, step)
                        else logs(random, pace * direction, step, land)
                    Ground.GRASS,
                    Ground.ICE,
                    Ground.GOAL -> Lane(ground)
                }
            }
            val stars =
                rows.indices
                    .filter {
                        it != Board.START_ROW &&
                            (rows[it] == Ground.GRASS || rows[it] == Ground.ICE)
                    }
                    .associateWith { random.nextInt(Board.COLS) }
            return Level(land, crossing, pace, lanes, stars)
        }

        /**
         * The rows: the goal, runs of hazards with a safe row after each, the start. The safe rows
         * between runs are grass, or ice in the snow (all of them after its first crossing).
         */
        private fun layout(land: Land, step: Int, random: Random): List<Ground> {
            val hazards = HAZARDS[step]
            val longest = if (step >= LONG_RUNS_FROM) LONGEST_RUN else 2
            val runs = MIDDLE - hazards + 1
            val sizes = IntArray(runs)
            var left = hazards
            while (left > 0) {
                val i = random.nextInt(runs)
                if (sizes[i] < longest) {
                    sizes[i]++
                    left--
                }
            }
            // Runs alternate between roads and streams, so a crossing has both when it can.
            var water = random.nextBoolean()
            val rows = mutableListOf(Ground.GOAL)
            sizes.forEachIndexed { i, size ->
                repeat(size) { rows += if (water) Ground.STREAM else Ground.ROAD }
                if (size > 0) water = !water
                if (i < runs - 1) {
                    val icy = land == Land.SNOW && (step >= 1 || i == 0)
                    rows += if (icy) Ground.ICE else Ground.GRASS
                }
            }
            rows += Ground.GRASS
            return rows
        }

        private fun road(random: Random, pace: Float, step: Int): Lane {
            val trucks = step >= TRUCKS_FROM && random.nextBoolean()
            val count = if (step >= MORE_CARTS_FROM) CARTS + 1 else CARTS
            return movers(Ground.ROAD, random, pace, if (trucks) TRUCK else CART, count)
        }

        private fun logs(random: Random, pace: Float, step: Int, land: Land): Lane {
            val short = step >= SHORT_LOGS_FROM || (land == Land.SNOW && step >= 2)
            return movers(Ground.STREAM, random, pace, if (short) MIN_LOG else LOG, LOGS)
        }

        /** Turtles in fours, three cells long, diving together more often as crossings go on. */
        private fun turtles(random: Random, pace: Float, step: Int): Lane {
            val lane = movers(Ground.STREAM, random, pace, MIN_LOG, LOGS)
            val period = DIVE_PERIOD - step * DIVE_STEP
            return lane.copy(dive = Dive(period, DIVE_UNDER, random.nextFloat() * period))
        }

        /** Evenly spaced movers, each nudged a little, all at one speed in the lane. */
        private fun movers(
            ground: Ground,
            random: Random,
            pace: Float,
            length: Float,
            count: Int,
        ): Lane {
            val speed = pace * (MIN_SPEED + random.nextFloat() * (MAX_SPEED - MIN_SPEED))
            val spacing = LOOP / count
            val offset = random.nextFloat() * spacing
            // Each mover sits in its own slot of the loop, nudged by at most half the slack, so
            // neighbours are always at least spacing - length - slack / 2 apart.
            val slack = (spacing - length - MIN_ROAD_GAP).coerceAtLeast(0f)
            val starts = List(count) { i -> offset + i * spacing + random.nextFloat() * slack / 2 }
            return Lane(ground, speed, length, starts, LOOP)
        }

        private const val LEVEL_MIX = 1_000_003L
        private const val LAND_MIX = 1_009
        private const val PACE_STEP = 0.1f
        private const val LAND_PACE = 0.2f
        private const val MIN_SPEED = 0.8f
        private const val MAX_SPEED = 1.5f
        private const val LOOP = 24f
        private const val CART = 2f
        private const val TRUCK = 3f
        private const val CARTS = 3
        private const val LOG = 4f
        private const val LOGS = 4
        private const val LONGEST_RUN = 3
        private const val LONG_RUNS_FROM = 3
        private const val MORE_CARTS_FROM = 2
        private const val TRUCKS_FROM = 3
        private const val SHORT_LOGS_FROM = 3
        private const val DIVE_PERIOD = 6f
        private const val DIVE_STEP = 0.4f
        private const val DIVE_UNDER = 1.2f

        /** The narrowest gap between carts, in cells: room to hop into, with time to spare. */
        const val MIN_ROAD_GAP: Float = 3f

        /** The shortest log, in cells: a hop lands on it without fine timing. */
        const val MIN_LOG: Float = 3f
    }
}
