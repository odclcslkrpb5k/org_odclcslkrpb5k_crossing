package org.odclcslkrpb5k.crossing.core

/** What a character does that the others do not. Small: each plays a little differently. */
enum class Power {
    /** The foal: none; she is the one every crossing is made for. */
    NONE,

    /** The bunny: nimble, so a cart must cover more of her to bump her. */
    NIMBLE,

    /** The kitten: lands on her feet once a crossing; the first bump sends her nowhere. */
    LANDS_ON_FEET,

    /** The owl: glides over the water a moment before she has to land on something. */
    GLIDE,
}

/**
 * A character she can play as: its picture, its own hop sound, its power, and the land whose
 * finishing frees it ([freedBy]; null: free from the start, the foal). One that [comesLater] waits
 * for a land not built yet: shown on the picker, never playable.
 */
class Hero(
    val name: String,
    val sprite: Sprite,
    val hop: Tone,
    val power: Power,
    val freedBy: Land?,
    val comesLater: Boolean = false,
)

/**
 * Every character, in the order they join her: the foal from the start, then one for each land she
 * finishes. A hero's place in [ALL] is its saved number, so only append.
 */
object Heroes {
    val ALL: List<Hero> =
        listOf(
            Hero("foal", Sprites.FOAL, Tones.HOP, Power.NONE, null),
            Hero("bunny", Sprites.BUNNY, Tones.BOING, Power.NIMBLE, Land.MEADOW),
            Hero("kitten", Sprites.KITTEN, Tones.MEW, Power.LANDS_ON_FEET, Land.SNOW),
            Hero("owl", Sprites.OWL, Tones.HOO, Power.GLIDE, Land.BEACH),
            Hero("dragon", Sprites.DRAGON, Tones.RUMBLE, Power.NONE, null, comesLater = true),
            Hero("pegasus", Sprites.PEGASUS, Tones.WHOOSH, Power.NONE, null, comesLater = true),
        )

    /** Whether [hero] plays, with the lands in [finished] behind her. */
    fun unlocked(hero: Int, finished: Set<Land>): Boolean {
        val h = ALL.getOrNull(hero) ?: return false
        return !h.comesLater && (h.freedBy == null || h.freedBy in finished)
    }

    /** The hero to play: the one chosen if she has it, else the foal. */
    fun playable(hero: Int, finished: Set<Land>): Int = if (unlocked(hero, finished)) hero else 0

    /** The hero finishing [land] frees, if any. */
    fun freedBy(land: Land): Int? = ALL.indices.firstOrNull { ALL[it].freedBy == land }
}
