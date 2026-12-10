package org.odclcslkrpb5k.crossing.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * One land's progress: how many of its crossings she has finished ([done], they are played in
 * order) and which stars she has ever taken there, a bit each: crossing k's star j (j counting its
 * star rows top to bottom, [Level.starRows]) is bit (k - 1) * [STARS_PER_CROSSING] + j.
 */
data class LandProgress(val done: Int = 0, val stars: Int = 0) {
    init {
        require(done in 0..Land.CROSSINGS) { "done" }
        require(stars in 0 until (1 shl STAR_BITS)) { "stars" }
    }

    val finished: Boolean
        get() = done == Land.CROSSINGS

    companion object {
        /** The most stars a crossing has: one per safe row between runs of hazards. */
        const val STARS_PER_CROSSING: Int = 4
        const val STAR_BITS: Int = STARS_PER_CROSSING * Land.CROSSINGS
    }
}

/**
 * How far she has got: each land's progress (in [Land] order), the character she chose (its place
 * in [Heroes.ALL]; whether she has it is the game's to check), and the land she played last.
 */
data class Progress(
    val lands: List<LandProgress> = Land.entries.map { LandProgress() },
    val hero: Int = 0,
    val last: Land = Land.MEADOW,
) {
    init {
        require(lands.size == Land.entries.size) { "lands" }
        require(hero in 0..MAX_HERO) { "hero" }
    }

    fun of(land: Land): LandProgress = lands[land.ordinal]

    /** The lands she has finished: each frees its creature. */
    val finished: Set<Land>
        get() = Land.entries.filter { of(it).finished }.toSet()

    /**
     * Whether [land] is open on the map: the first always, then each once the one before is done.
     */
    fun isOpen(land: Land): Boolean =
        land.ordinal == 0 || of(Land.entries[land.ordinal - 1]).finished

    /** The crossing to play next in [land]: the first not yet done, or from the start again. */
    fun nextCrossing(land: Land): Int = of(land).let { if (it.finished) 1 else it.done + 1 }

    /** Stars she has ever taken in [land]. */
    fun starsIn(land: Land): Int = Integer.bitCount(of(land).stars)

    /** The rows of [level] whose stars she has kept: they are not there to take again. */
    fun keptRows(level: Level): Set<Int> {
        val bits = of(level.land).stars
        val first = (level.crossing - 1) * LandProgress.STARS_PER_CROSSING
        return level.starRows.filterIndexed { j, _ -> bits and (1 shl (first + j)) != 0 }.toSet()
    }

    /**
     * Her stars in [level]'s land counting those taken on it so far ([taken], rows): what the land
     * will have once it is finished. A star she took on an earlier visit counts once, not again.
     */
    fun starsWith(level: Level, taken: Set<Int>): Int = crossed(level, taken).starsIn(level.land)

    /**
     * Progress after finishing [level], having taken the stars in [taken] (rows) on the way: the
     * crossing counts as done (never undoing a later one), and its stars are kept for good.
     */
    fun crossed(level: Level, taken: Set<Int>): Progress {
        val now = of(level.land)
        val rows = level.starRows
        var bits = now.stars
        for (row in taken) {
            val j = rows.indexOf(row)
            if (j >= 0)
                bits = bits or (1 shl ((level.crossing - 1) * LandProgress.STARS_PER_CROSSING + j))
        }
        val land = LandProgress(maxOf(now.done, level.crossing), bits)
        return copy(
            lands = lands.toMutableList().also { it[level.land.ordinal] = land },
            last = level.land,
        )
    }

    companion object {
        const val MAX_HERO: Int = 255

        /** Every star there is in [land], with crossings made from [seed]. */
        fun starsThereAre(land: Land, seed: Long): Int =
            (1..Land.CROSSINGS).sumOf { Level.make(land, it, seed).stars.size }
    }
}

/** Why saved progress could not be read. */
enum class ProgressError {
    WRONG_SIZE,
    NOT_PROGRESS,
    UNKNOWN_VERSION,
    OUT_OF_RANGE,
}

/**
 * The saved form of [Progress], little-endian:
 *
 *     magic "CRSS" | version u16 | land count u8 | per land: done u8, stars i32 | hero u8 | last u8
 *
 * Versions 1 and 2 (a level number and a star total, before there were lands) read as a fresh
 * start: those levels are not this game's crossings, and she had not played them. A file with fewer
 * lands than the game (an older version's) reads with the rest not begun. A file of the wrong size,
 * another magic or version, or values out of range, is an error value, never an exception (BD-1):
 * the game then starts from the beginning rather than crash.
 */
object ProgressCodec {
    const val VERSION: Int = 3
    private const val MAGIC = 0x53535243 // "CRSS" read little-endian
    private const val HEADER = 4 + 2
    private const val V1_SIZE = HEADER + 2 + 4
    private const val V2_SIZE = V1_SIZE + 1
    private const val LAND_BYTES = 1 + 4
    private const val U16 = 0xFFFF
    private const val U8 = 0xFF

    private fun size(lands: Int) = HEADER + 1 + lands * LAND_BYTES + 1 + 1

    fun encode(p: Progress): ByteArray {
        val b = ByteBuffer.allocate(size(p.lands.size)).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(MAGIC).putShort(VERSION.toShort()).put(p.lands.size.toByte())
        for (land in p.lands) b.put(land.done.toByte()).putInt(land.stars)
        return b.put(p.hero.toByte()).put(p.last.ordinal.toByte()).array()
    }

    fun decode(bytes: ByteArray): Outcome<Progress, ProgressError> {
        if (bytes.size < HEADER + 1) return Outcome.Err(ProgressError.WRONG_SIZE)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (b.int != MAGIC) return Outcome.Err(ProgressError.NOT_PROGRESS)
        val expected =
            when (b.short.toInt() and U16) {
                1 -> V1_SIZE
                2 -> V2_SIZE
                VERSION -> size(b.get().toInt() and U8)
                else -> return Outcome.Err(ProgressError.UNKNOWN_VERSION)
            }
        if (bytes.size != expected) return Outcome.Err(ProgressError.WRONG_SIZE)
        if (expected == V1_SIZE || expected == V2_SIZE) return Outcome.Ok(Progress())
        val count = bytes[HEADER].toInt() and U8
        if (count > Land.entries.size) return Outcome.Err(ProgressError.OUT_OF_RANGE)
        val lands = List(count) { (b.get().toInt() and U8) to b.int }
        val hero = b.get().toInt() and U8
        val last = Land.entries.getOrNull(b.get().toInt() and U8)
        val valid =
            last != null &&
                lands.all { (done, stars) ->
                    done in 0..Land.CROSSINGS && stars in 0 until (1 shl LandProgress.STAR_BITS)
                }
        if (!valid) return Outcome.Err(ProgressError.OUT_OF_RANGE)
        val all =
            lands.map { (done, stars) -> LandProgress(done, stars) } +
                List(Land.entries.size - count) { LandProgress() }
        return Outcome.Ok(Progress(all, hero, last))
    }
}
