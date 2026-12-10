package org.odclcslkrpb5k.crossing.core

import kotlin.math.PI
import kotlin.math.sin

/** A game sound, as 16-bit mono samples at [Tones.RATE]. */
class Tone(val name: String, val samples: ShortArray)

/**
 * The game's sounds, made from sine waves when the game starts: no recordings, so they are
 * original, tiny, and the same on every device. Each note fades in and out over a few milliseconds,
 * so none clicks, and stays well below full scale, so none is harsh.
 */
object Tones {
    const val RATE: Int = 22_050

    /** Loudest sample, as a share of full scale. */
    const val PEAK: Double = 0.35

    /** The foal's hop: a clip-clop. */
    val HOP: Tone =
        Tone("hop", notes(listOf(Note(784.0, 0.035), Note(0.0, 0.02), Note(587.0, 0.045))))

    /** The bunny's hop: a springy boing, sliding up. */
    val BOING: Tone = Tone("boing", notes(listOf(Note(300.0, 0.1, to = 900.0))))

    /** The kitten's hop: a little mew, up then down. */
    val MEW: Tone =
        Tone("mew", notes(listOf(Note(800.0, 0.06, to = 1150.0), Note(1150.0, 0.08, to = 750.0))))

    /** The owl's hop: hoo-hoo. */
    val HOO: Tone = Tone("hoo", notes(listOf(Note(392.0, 0.07), Note(0.0, 0.03), Note(330.0, 0.1))))

    /** The dragon's hop: a small rumble, sliding down. */
    val RUMBLE: Tone = Tone("rumble", notes(listOf(Note(220.0, 0.12, to = 150.0))))

    /** The pegasus's hop: a whoosh of wings, sliding up. */
    val WHOOSH: Tone = Tone("whoosh", notes(listOf(Note(500.0, 0.09, to = 1300.0))))

    /** A soft falling wobble: a bump, not a punishment. */
    val BONK: Tone =
        Tone("bonk", notes(listOf(Note(392.0, 0.08), Note(330.0, 0.08), Note(262.0, 0.14))))

    /** The kitten lands on her feet: a bump that sends her nowhere, two bright chimes. */
    val SAVED: Tone =
        Tone("saved", notes(listOf(Note(1175.0, 0.06), Note(0.0, 0.02), Note(1397.0, 0.1))))

    /** The owl spreads her wings over the water: a gentle slide down. */
    val GLIDE: Tone = Tone("glide", notes(listOf(Note(880.0, 0.2, to = 523.0))))

    /** Two bright notes. */
    val STAR: Tone = Tone("star", notes(listOf(Note(1047.0, 0.07), Note(1319.0, 0.12))))

    /** A little rising tune at the rainbow. */
    val GOAL: Tone =
        Tone(
            "goal",
            notes(
                listOf(Note(523.0, 0.12), Note(659.0, 0.12), Note(784.0, 0.12), Note(1047.0, 0.3))
            ),
        )

    /** A land finished: the goal's tune, then higher and longer. */
    val LAND: Tone =
        Tone(
            "land",
            notes(
                listOf(
                    Note(523.0, 0.1),
                    Note(659.0, 0.1),
                    Note(784.0, 0.1),
                    Note(1047.0, 0.15),
                    Note(784.0, 0.1),
                    Note(1047.0, 0.15),
                    Note(1319.0, 0.28),
                )
            ),
        )

    val ALL: List<Tone> =
        listOf(HOP, BOING, MEW, HOO, RUMBLE, WHOOSH, BONK, SAVED, GLIDE, STAR, GOAL, LAND)

    /** The hop sounds: one a character. */
    private val HOPS: Set<Tone> = setOf(HOP, BOING, MEW, HOO, RUMBLE, WHOOSH)

    /**
     * How many of [tone] may sound at once. A sound is never cut short (stopping a wave mid-cycle
     * clicks), so a sound asked for while all its copies are sounding is skipped. A hop has one:
     * quick hops let the last hop's sound finish rather than stutter over it. Every other sound has
     * two, so a second star or bump straight after the first is still heard.
     */
    fun voices(tone: Tone): Int = if (tone in HOPS) 1 else 2

    /** A note of [seconds], sliding from [hertz] to [to] (the same: a steady note; 0: a rest). */
    private class Note(val hertz: Double, val seconds: Double, val to: Double = hertz)

    private fun notes(notes: List<Note>): ShortArray {
        val out = ShortArray(notes.sumOf { (it.seconds * RATE).toInt() })
        var at = 0
        for (note in notes) {
            val n = (note.seconds * RATE).toInt()
            val fade = minOf((FADE_SECONDS * RATE).toInt(), n / 2)
            // The phase is summed sample by sample, so a sliding note stays smooth.
            var phase = 0.0
            for (i in 0 until n) {
                val envelope = minOf(1.0, i.toDouble() / fade, (n - 1 - i).toDouble() / fade)
                val hertz = note.hertz + (note.to - note.hertz) * i / n
                phase += 2 * PI * hertz / RATE
                out[at + i] = (sin(phase) * envelope * PEAK * Short.MAX_VALUE).toInt().toShort()
            }
            at += n
        }
        return out
    }

    private const val FADE_SECONDS = 0.006
}
