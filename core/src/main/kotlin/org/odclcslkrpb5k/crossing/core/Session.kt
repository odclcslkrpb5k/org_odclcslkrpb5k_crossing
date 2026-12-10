package org.odclcslkrpb5k.crossing.core

/**
 * The crossing being played, as the screen runs it: the one current [world], the hops she has asked
 * for, and what follows the goal. At the goal the screen celebrates for [CELEBRATE_TICKS]
 * ([FINALE_TICKS] when the crossing finishes a land), then [onFinished] hears of the crossing,
 * once. Whatever [onFinished] does is what plays next: a [start] from inside it (the next crossing)
 * replaces the world at once, and the rest of that run's ticks go to the new crossing.
 *
 * The world lives here and nowhere else: a screen that kept its own copy across a run could write
 * the finished crossing back over the next one (it did, and the celebration looped).
 */
class Session(world: World, finale: Boolean = false) {
    var world: World = world
        private set

    /** This crossing finishes a land: a longer celebration at its goal. */
    var finale: Boolean = finale
        private set

    /** The tick the goal was reached, or null before it. */
    private var reachedAt: Long? = null
    private var handed = false
    private val moves = ArrayDeque<Move>()

    /** Hears of a finished crossing, once each, after its celebration. */
    var onFinished: (World) -> Unit = {}

    /**
     * Plays [next] from now; [finale] when it finishes a land. Hops asked for before are dropped.
     */
    fun start(next: World, finale: Boolean = false) {
        world = next
        this.finale = finale
        reachedAt = null
        handed = false
        moves.clear()
    }

    /** A hop she asked for: a queue of [MAX_QUEUED], so mashing does not pile up hops. */
    fun ask(move: Move) {
        if (moves.size < MAX_QUEUED && !world.finished) moves.addLast(move)
    }

    /** Hops asked for and not yet taken are dropped (play paused around them). */
    fun forget() = moves.clear()

    /** How far through the celebration at the goal, 0 (none yet) to 1. */
    val celebration: Float
        get() {
            val at = reachedAt ?: return 0f
            return ((world.tick - at).toFloat() / length()).coerceIn(0f, 1f)
        }

    /** Runs [ticks] ticks; [heard] is told each tick's event, for its sound. */
    fun run(ticks: Int, heard: (Event, World) -> Unit = { _, _ -> }) {
        repeat(ticks) { _ ->
            val before = world
            world = tick(before)
            // A crossing started from onFinished is a new world: no event between the two.
            if (world.level == before.level)
                world.eventSince(before)?.let { event -> heard(event, world) }
        }
    }

    private fun length(): Long = if (finale) FINALE_TICKS else CELEBRATE_TICKS

    private fun tick(w: World): World {
        if (!w.finished) return w.step(moves.removeFirstOrNull())
        val at = reachedAt ?: w.tick.also { reachedAt = it }
        if (w.tick - at < length()) return w.step(null)
        if (handed) return w
        handed = true
        moves.clear()
        onFinished(w)
        // onFinished may have started the next crossing: that is the world now.
        return world
    }

    companion object {
        /** A short beat at the goal before the next crossing: the tune and the stars, then on. */
        const val CELEBRATE_TICKS: Long = World.RATE * 3L / 4
        /** At a land's end: long enough to see the creature it frees. */
        const val FINALE_TICKS: Long = World.RATE * 3L
        const val MAX_QUEUED: Int = 2
    }
}
