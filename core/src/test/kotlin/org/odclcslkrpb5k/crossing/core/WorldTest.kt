package org.odclcslkrpb5k.crossing.core

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.double
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.orNull
import io.kotest.property.checkAll

private val arbLevel =
    Arb.bind(Arb.enum<Land>(), Arb.int(1, Land.CROSSINGS), Arb.long()) { land, crossing, seed ->
        Level.make(land, crossing, seed)
    }
private val arbMoves = Arb.list(Arb.enum<Move>().orNull(0.7), 0..2_000)

private fun play(world: World, moves: List<Move?>): List<World> =
    moves.runningFold(world) { w, m -> w.step(m) }

/**
 * A careful player with a child's limits: on any row it hops up only when playing the rest of the
 * way to the next safe row, at a steady pace no faster than a hop every [MIN_PACE_TICKS], can be
 * seen in a copy of the future to keep a body [MARGIN] cells either side of her centre clear of
 * carts and wholly on a log. The world is a value, so the copy is exact; the margin stands in for a
 * child's imprecision, so a crossing that needs split-second timing fails. Returns the world when
 * finished, or null if the crossing was not made within [limit] ticks.
 */
private fun crossCarefully(start: World, limit: Long): World? {
    var w = start
    while (w.tick - start.tick < limit) {
        if (w.finished) return w
        // Plans are looked for every few ticks, as a child would wait and look, not every tick.
        val plan =
            if (w.tick % LOOK_EVERY == 0L) {
                (MIN_PACE_TICKS..MAX_PACE_TICKS).firstNotNullOfOrNull { pace -> safeRun(w, pace) }
            } else {
                null
            }
        w = plan ?: w.step(null)
    }
    return null
}

/** Hops up every [pace] ticks until on a safe row; the world there, or null if it bonked. */
private fun safeRun(from: World, pace: Int): World? {
    var w = from.step(Move.UP)
    var tick = 1
    while (w.bonks == from.bonks && w.comfortable() && !w.onSafeRow()) {
        w = w.step(if (tick % pace == 0) Move.UP else null)
        tick += 1
    }
    return w.takeIf { it.bonks == from.bonks && it.comfortable() }
}

/** Her whole body, not just its centre, is clear of carts on a road and on a log in a stream. */
private fun World.comfortable(): Boolean {
    val lane = level.lanes[player.row]
    val t = laneTime
    val body = listOf(player.x - MARGIN, player.x, player.x + MARGIN)
    return when (lane.ground) {
        Ground.ROAD -> body.none { lane.covers(it, t) }
        Ground.STREAM -> body.all { lane.covers(it, t) }
        Ground.GRASS,
        Ground.ICE,
        Ground.GOAL -> true
    }
}

private fun World.onSafeRow(): Boolean = level.lanes[player.row].ground.safe

private const val SEED = 2026L
private const val MIN_PACE_TICKS = 12
private const val MAX_PACE_TICKS = 40
private const val MARGIN = 0.35f
private const val LOOK_EVERY = 6L
private const val FIVE_MINUTES = 5L * 60 * World.RATE

/** A crossing of [land] whose rows include [ground], from the game's own seed. */
private fun withRow(land: Land, ground: Ground): Pair<Level, Int> =
    (1..Land.CROSSINGS)
        .map { Level.make(land, it, SEED) }
        .firstNotNullOf { level ->
            level.lanes.indexOfFirst { it.ground == ground }.takeIf { it >= 0 }?.let { level to it }
        }

class WorldTest :
    StringSpec({
        "every crossing the game ships can be made without a single bonk by a careful player" {
            for (land in Land.entries) for (crossing in 1..Land.CROSSINGS) {
                val crossed = crossCarefully(World(Level.make(land, crossing, SEED)), FIVE_MINUTES)
                checkNotNull(crossed) { "$land $crossing was not crossed" }
                crossed.bonks shouldBe 0
            }
        }

        "every crossing from any seed can be made without a single bonk by a careful player" {
            checkAll(40, arbLevel) { level ->
                val crossed = crossCarefully(World(level), FIVE_MINUTES)
                checkNotNull(crossed) { "${level.land} ${level.crossing} was not crossed" }
                crossed.bonks shouldBe 0
            }
        }

        "crossings get harder through a land and from land to land" {
            checkAll(Arb.long()) { seed ->
                // Each land's crossings speed up, and each land starts faster than the last.
                for (land in Land.entries) {
                    (1..Land.CROSSINGS)
                        .map { Level.make(land, it, seed).pace }
                        .zipWithNext()
                        .forEach { (a, b) ->
                            check(b > a) { "pace in $land" }
                        }
                }
                Land.entries
                    .map { Level.make(it, 1, seed).pace }
                    .zipWithNext()
                    .forEach { (a, b) ->
                        check(b > a) { "pace from land to land" }
                    }
                for (land in Land.entries) {
                    val hazards =
                        (1..Land.CROSSINGS).map { c ->
                            Level.make(land, c, seed).lanes.count { !it.ground.safe }
                        }
                    hazards.zipWithNext().forEach { (a, b) -> check(b >= a) { "hazards $hazards" } }
                    check(hazards.last() > hazards.first()) { "hazards $hazards" }
                }
            }
        }

        "there is always somewhere safe within three rows, and the stars wait there" {
            checkAll(arbLevel) { level ->
                var run = 0
                for (lane in level.lanes) {
                    run = if (lane.ground.safe) 0 else run + 1
                    check(run <= 3) { "a run of $run hazards" }
                }
                level.stars.size shouldBe level.starRows.size
                check(level.stars.size <= LandProgress.STARS_PER_CROSSING)
            }
        }

        "the same crossing and the same moves always play out the same way" {
            checkAll(50, arbLevel, Arb.enum<Power>(), arbMoves) { level, power, moves ->
                play(World(level, power), moves) shouldBe play(World(level, power), moves)
            }
        }

        "the character never leaves the board, whatever is tapped" {
            checkAll(50, arbLevel, Arb.enum<Power>(), arbMoves) { level, power, moves ->
                for (w in play(World(level, power), moves)) {
                    check(w.player.x in 0f..Board.COLS.toFloat()) { "x ${w.player.x}" }
                    check(w.player.row in 0..Board.START_ROW) { "row ${w.player.row}" }
                }
            }
        }

        "a bonk takes nothing: stars stay, and the character is back on a safe row it stood on" {
            checkAll(50, arbLevel, Arb.enum<Power>(), arbMoves) { level, power, moves ->
                play(World(level, power), moves).zipWithNext().forEach { (before, after) ->
                    check(after.taken.containsAll(before.taken))
                    if (after.bonks > before.bonks) {
                        after.taken shouldBe before.taken
                        after.player.row shouldBe before.checkpoint
                        after.level.lanes[after.player.row].ground.safe shouldBe true
                        after.dizzy shouldBe true
                    }
                }
            }
        }

        "a slide on ice takes the star it slides over, as well as one it lands on" {
            // An ice row whose star has room on both sides to slide past it.
            val (level, row) =
                (1..Land.CROSSINGS)
                    .map { Level.make(Land.SNOW, it, SEED) }
                    .flatMap { l -> l.stars.keys.map { l to it } }
                    .first { (l, r) ->
                        l.lanes[r].ground == Ground.ICE &&
                            l.stars.getValue(r) in 1 until Board.COLS - 1
                    }
            val star = level.stars.getValue(row)
            for ((from, move) in listOf(star - 1 to Move.RIGHT, star + 1 to Move.LEFT)) {
                val start = World(level, player = Player.at(from, row))
                val slid = start.step(move)
                // Landed on the star's cell, then slid one past it.
                slid.player.col shouldBe if (move == Move.RIGHT) star + 1 else star - 1
                slid.taken shouldBe setOf(row)
                slid.eventSince(start) shouldBe Event.STAR
            }
        }

        "a star kept on an earlier visit is not there to take, and makes no sound" {
            // Meadow has no ice: a hop sideways onto the star's cell lands on it.
            val level = Level.make(Land.MEADOW, 1, SEED)
            val (row, col) = level.stars.entries.first().toPair()
            val (from, move) =
                if (col < Board.COLS - 1) col + 1 to Move.LEFT else col - 1 to Move.RIGHT
            val fresh = World(level, player = Player.at(from, row))
            val onIt = fresh.step(move)
            onIt.player shouldBe Player.at(col, row)
            onIt.taken shouldBe setOf(row)
            onIt.eventSince(fresh) shouldBe Event.STAR
            val kept = fresh.copy(kept = setOf(row))
            val again = kept.step(move)
            again.player shouldBe Player.at(col, row)
            again.taken shouldBe emptySet()
            again.eventSince(kept) shouldBe Event.HOP
        }

        "each star is counted once, and only on its own cell" {
            checkAll(50, arbLevel, arbMoves) { level, moves ->
                val worlds = play(World(level), moves)
                check(worlds.last().taken.all { it in level.stars }) {
                    "a star on a row without one"
                }
                worlds.zipWithNext().forEach { (before, after) ->
                    if (after.taken.size > before.taken.size) {
                        // On the star's cell, or (on ice) one cell past it, having slid over it.
                        val star = level.stars.getValue(after.player.row)
                        check(
                            after.player.col == star ||
                                (level.lanes[after.player.row].ground == Ground.ICE &&
                                    kotlin.math.abs(after.player.col - star) == 1)
                        ) {
                            "a star taken away from its cell"
                        }
                    }
                }
            }
        }

        "while dizzy, hops are ignored" {
            checkAll(50, arbLevel, Arb.enum<Move>()) { level, m ->
                val dizzy = World(level, dizzyUntil = 10)
                dizzy.step(m).player shouldBe dizzy.player
            }
        }

        "carts on a road always leave a gap to stand in" {
            checkAll(arbLevel, Arb.double(0.0, 600.0, includeNaNs = false)) { level, t ->
                for (lane in level.lanes.filter { it.ground == Ground.ROAD }) {
                    val lefts = lane.movers(t).sorted()
                    val gaps =
                        lefts.zipWithNext { a, b -> b - a - lane.length } +
                            (lefts.first() + lane.loop - lefts.last() - lane.length)
                    check(gaps.all { it >= Level.MIN_ROAD_GAP - 1e-3f }) { "gaps $gaps" }
                }
            }
        }

        "logs are long enough to land on without fine timing" {
            checkAll(arbLevel) { level ->
                for (lane in level.lanes.filter { it.ground == Ground.STREAM }) {
                    check(lane.length >= Level.MIN_LOG) { "a log of ${lane.length} cells" }
                    check(lane.starts.isNotEmpty()) { "a stream with no logs" }
                }
            }
        }

        "movers come round again after one loop" {
            checkAll(arbLevel, Arb.double(0.0, 600.0, includeNaNs = false)) { level, t ->
                for (lane in level.lanes.filter { it.starts.isNotEmpty() }) {
                    val period = lane.loop / kotlin.math.abs(lane.speed).toDouble()
                    lane.movers(t).zip(lane.movers(t + period)).forEach { (a, b) ->
                        check(
                            kotlin.math.abs(a - b) < 1e-2f ||
                                kotlin.math.abs(kotlin.math.abs(a - b) - lane.loop) < 1e-2f
                        )
                    }
                    lane.movers(t).forEach {
                        check(it >= -lane.length && it < lane.loop - lane.length + 1e-3f)
                    }
                }
            }
        }

        "the snow has ice; a hop sideways onto it slides one cell further" {
            val (level, row) = withRow(Land.SNOW, Ground.ICE)
            val w = World(level, player = Player.at(5, row))
            w.step(Move.LEFT).player shouldBe Player.at(3, row)
            w.step(Move.RIGHT).player shouldBe Player.at(7, row)
            // At the edge there is nowhere further to slide.
            World(level, player = Player.at(1, row)).step(Move.LEFT).player shouldBe
                Player.at(0, row)
            Land.entries
                .filter { it != Land.SNOW }
                .forEach { land ->
                    for (c in 1..Land.CROSSINGS) {
                        check(Level.make(land, c, SEED).lanes.none { it.ground == Ground.ICE })
                    }
                }
        }

        "beach turtles dive: nothing to stand on while under, and they sink first" {
            val turtles =
                (2..Land.CROSSINGS)
                    .map { Level.make(Land.BEACH, it, SEED) }
                    .mapNotNull { level ->
                        level.lanes.firstOrNull { it.dive != null }
                    }
            check(turtles.size == Land.CROSSINGS - 1) {
                "a beach crossing after the first with no turtles"
            }
            checkAll(Arb.double(0.0, 600.0, includeNaNs = false)) { t ->
                for (lane in turtles) {
                    val dive = checkNotNull(lane.dive)
                    if (dive.isUnder(t)) lane.movers(t).forEach { check(!lane.covers(it + 1f, t)) }
                    // Each dive is warned of: just before going under, they are sinking.
                    if (dive.isUnder(t) && !dive.isUnder(t - 0.05)) check(dive.isSinking(t - 0.05))
                }
            }
            for (c in 1..Land.CROSSINGS) {
                check(Level.make(Land.MEADOW, c, SEED).lanes.none { it.dive != null })
            }
        }

        "the kitten lands on her feet once a crossing; the second bump sends her back" {
            val (level, row) = withRow(Land.MEADOW, Ground.ROAD)
            var w = World(level, Power.LANDS_ON_FEET, player = Player.at(5, row))
            while (w.saves == 0 && w.tick < FIVE_MINUTES) w = w.step(null)
            w.bonks shouldBe 0
            w.player.row shouldBe row
            w.safe shouldBe true
            w.eventSince(w.copy(saves = 0)) shouldBe Event.SAVED
            while (w.bonks == 0 && w.tick < FIVE_MINUTES) {
                w = w.step(null)
                if (w.safe) w.bonks shouldBe 0
            }
            w.bonks shouldBe 1
        }

        "the owl glides over open water a moment, then must land on something" {
            val (level, row) = withRow(Land.MEADOW, Ground.STREAM)
            val lane = level.lanes[row]
            // A moment when her cell is open water, and stays so for longer than a glide.
            val start =
                (0 until 10 * World.RATE).first { i ->
                    (0..World.GLIDE_TICKS.toInt() + 2).none {
                        lane.covers(5.5f, (i + it) * World.DT)
                    }
                }
            val owl =
                World(
                    level,
                    Power.GLIDE,
                    tick = start.toLong(),
                    laneTime = start * World.DT,
                    player = Player.at(5, row),
                )
            var w = owl
            repeat(World.GLIDE_TICKS.toInt() - 1) { w = w.step(null) }
            w.bonks shouldBe 0
            w.gliding shouldBe true
            repeat(2) { w = w.step(null) }
            w.bonks shouldBe 1
            val foal = owl.copy(power = Power.NONE).step(null)
            foal.bonks shouldBe 1
        }

        "the bunny is bumped only where a cart covers more than her edge" {
            val (level, row) = withRow(Land.MEADOW, Ground.ROAD)
            val lane = level.lanes[row]
            val left = lane.movers(0.0).first()
            // Her centre just inside the cart's front end.
            val x = left + World.NIMBLE_INSET / 2
            check(lane.covers(x, 0.0) && !lane.covers(x, 0.0, World.NIMBLE_INSET))
        }

        "after repeated bumps on one crossing, the movers slow down" {
            val level = Level.make(Land.MEADOW, 1, SEED)
            // Slower, and slower again: not just whatever the constants happen to say.
            check(World.HELP < 1.0 && World.MORE_HELP < World.HELP) { "the helper does not slow" }
            World(level).slowing shouldBe 1.0
            World(level, bonks = World.HELP_AFTER).slowing shouldBe World.HELP
            World(level, bonks = 2 * World.HELP_AFTER).slowing shouldBe World.MORE_HELP
            val slowed = World(level, bonks = World.HELP_AFTER, player = Player.at(5, 0)).step(null)
            check(slowed.laneTime == 0.0) // finished: nothing moves
            val w = World(level, bonks = World.HELP_AFTER).step(null)
            w.laneTime shouldBe World.DT * World.HELP
        }

        "each tick makes at most one sound, and the right one" {
            checkAll(50, arbLevel, Arb.enum<Power>(), arbMoves) { level, power, moves ->
                play(World(level, power), moves).zipWithNext().forEach { (before, after) ->
                    val e = after.eventSince(before)
                    when {
                        after.bonks > before.bonks -> e shouldBe Event.BONK
                        after.saves > before.saves -> e shouldBe Event.SAVED
                        after.finished && !before.finished -> e shouldBe Event.GOAL
                        after.taken.size > before.taken.size -> e shouldBe Event.STAR
                        after.gliding && !before.gliding -> e shouldBe Event.GLIDE
                        after.hops > before.hops -> e shouldBe Event.HOP
                        else -> e shouldBe null
                    }
                }
            }
        }

        "riding a log makes no sound; a hop on land or along a log does" {
            val (level, row) = withRow(Land.MEADOW, Ground.STREAM)
            val grass = Board.START_ROW
            val onGrass = World(level, player = Player.at(5, grass))
            onGrass.step(Move.LEFT).eventSince(onGrass) shouldBe Event.HOP
            val riding = World(level, player = Player(5.2f, row))
            // Carried from one column into the next, as a log does: no hop.
            val carried = riding.copy(player = Player(6.3f, row), tick = riding.tick + 1)
            check(carried.player.col != riding.player.col)
            carried.eventSince(riding) shouldBe null
            val goal = World(level, player = Player.at(5, 1)).copy(player = Player.at(5, 0))
            goal.eventSince(World(level, player = Player.at(5, 1))) shouldBe Event.GOAL
        }

        "a new crossing begins without a sound, and a clamped hop makes none" {
            val done = World(Level.make(Land.MEADOW, 1, SEED), player = Player.at(3, 0))
            World(Level.make(Land.MEADOW, 2, SEED)).eventSince(done) shouldBe null
            val corner =
                World(Level.make(Land.MEADOW, 1, SEED), player = Player.at(0, Board.START_ROW))
            corner.step(Move.LEFT).eventSince(corner) shouldBe null
            corner.step(Move.DOWN).eventSince(corner) shouldBe null
        }

        "a finished crossing waits" {
            val done = World(Level.make(Land.MEADOW, 1, 7), player = Player.at(3, 0))
            done.finished shouldBe true
            done.step(Move.DOWN).player shouldBe done.player
        }

        "a crossing that is not a playfield is refused" {
            shouldThrow<IllegalArgumentException> { Level.make(Land.MEADOW, 0, 1) }
            shouldThrow<IllegalArgumentException> { Level.make(Land.MEADOW, Land.CROSSINGS + 1, 1) }
            shouldThrow<IllegalArgumentException> {
                Level(Land.MEADOW, 1, 1f, List(Board.ROWS) { Lane(Ground.GRASS) }, emptyMap())
            }
            shouldThrow<IllegalArgumentException> {
                Lane(Ground.GRASS, starts = listOf(1f), length = 1f)
            }
            shouldThrow<IllegalArgumentException> {
                Lane(Ground.ROAD, 1f, 2f, listOf(1f), dive = Dive(5f, 1f, 0f))
            }
        }
    })
