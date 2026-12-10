package org.odclcslkrpb5k.crossing.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.set
import io.kotest.property.checkAll

private val arbFinished = Arb.set(Arb.enum<Land>(), 0..Land.entries.size)

class HeroesTest :
    StringSpec({
        "the foal is free; every land frees one creature; each has its own hop sound" {
            Heroes.ALL.first().freedBy shouldBe null
            Heroes.unlocked(0, emptySet()) shouldBe true
            for (land in Land.entries) {
                Heroes.ALL.count { it.freedBy == land } shouldBe 1
            }
            Heroes.ALL.map { it.hop }.toSet().size shouldBe Heroes.ALL.size
            check(Heroes.ALL.all { it.hop in Tones.ALL }) {
                "a hop sound the speaker does not load"
            }
            check(Heroes.ALL.size <= Progress.MAX_HERO + 1)
            check(Heroes.ALL.all { it.sprite in Sprites.ALL }) { "a hero without a checked sprite" }
        }

        "heroes keep the numbers progress is saved with" {
            Heroes.ALL.map { it.name } shouldBe
                listOf("foal", "bunny", "kitten", "owl", "dragon", "pegasus")
        }

        "a land's creature plays once the land is finished, and stays; later ones never play" {
            checkAll(arbFinished, Arb.enum<Land>()) { finished, more ->
                Heroes.ALL.indices.forEach { h ->
                    val hero = Heroes.ALL[h]
                    Heroes.unlocked(h, finished) shouldBe
                        (!hero.comesLater && (hero.freedBy == null || hero.freedBy in finished))
                    if (Heroes.unlocked(h, finished)) check(Heroes.unlocked(h, finished + more))
                }
            }
        }

        "a locked or unknown choice plays the foal; an unlocked one plays itself" {
            checkAll(arbFinished, Arb.int(-3, Heroes.ALL.size + 3)) { finished, h ->
                val p = Heroes.playable(h, finished)
                if (Heroes.unlocked(h, finished)) p shouldBe h else p shouldBe 0
            }
        }

        "finishing a land names the creature it frees" {
            for (land in Land.entries) {
                Heroes.ALL[checkNotNull(Heroes.freedBy(land))].freedBy shouldBe land
            }
        }
    })
