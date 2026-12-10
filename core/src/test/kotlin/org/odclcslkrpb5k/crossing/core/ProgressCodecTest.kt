package org.odclcslkrpb5k.crossing.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.set
import io.kotest.property.checkAll

private val arbLand =
    Arb.bind(Arb.int(0, Land.CROSSINGS), Arb.int(0, (1 shl LandProgress.STAR_BITS) - 1)) { d, s ->
        LandProgress(d, s)
    }

private val arbProgress =
    Arb.bind(
        Arb.list(arbLand, Land.entries.size..Land.entries.size),
        Arb.int(0, Progress.MAX_HERO),
        Arb.enum<Land>(),
    ) { lands, h, last ->
        Progress(lands, h, last)
    }

class ProgressCodecTest :
    StringSpec({
        "progress decodes to the progress that was encoded" {
            checkAll(arbProgress) { p ->
                ProgressCodec.decode(ProgressCodec.encode(p)) shouldBe Outcome.Ok(p)
            }
        }

        "any bytes decode to progress or an error, never an exception" {
            checkAll(Arb.byteArray(Arb.int(0, 30), Arb.byte())) { bytes ->
                val result = ProgressCodec.decode(bytes)
                // Version 3 bytes that decode are exactly what encoding writes back.
                if (result is Outcome.Ok && bytes[4].toInt() == ProgressCodec.VERSION)
                    ProgressCodec.encode(result.value).toList() shouldBe bytes.toList()
            }
        }

        "a cut-short or lengthened file is refused" {
            checkAll(arbProgress, Arb.int(0, 12)) { p, keep ->
                val bytes = ProgressCodec.encode(p)
                ProgressCodec.decode(bytes.copyOf(keep)) shouldBe
                    Outcome.Err(ProgressError.WRONG_SIZE)
                ProgressCodec.decode(bytes + 0) shouldBe Outcome.Err(ProgressError.WRONG_SIZE)
            }
        }

        "a version 1 or 2 file, from before there were lands, opens as a fresh start" {
            val v1 = byteArrayOf(0x43, 0x52, 0x53, 0x53, 1, 0, 3, 0, 5, 0, 0, 0)
            ProgressCodec.decode(v1) shouldBe Outcome.Ok(Progress())
            val v2 = byteArrayOf(0x43, 0x52, 0x53, 0x53, 2, 0, 3, 0, 5, 0, 0, 0, 2)
            ProgressCodec.decode(v2) shouldBe Outcome.Ok(Progress())
            ProgressCodec.decode(v1 + 2) shouldBe Outcome.Err(ProgressError.WRONG_SIZE)
        }

        "a file from a game with fewer lands opens with the rest not begun" {
            val one = byteArrayOf(0x43, 0x52, 0x53, 0x53, 3, 0, 1, 5, 7, 0, 0, 0, 1, 0)
            val p = ProgressCodec.decode(one).shouldBeInstanceOf<Outcome.Ok<Progress>>().value
            p.of(Land.MEADOW) shouldBe LandProgress(5, 7)
            p.of(Land.SNOW) shouldBe LandProgress()
            p.hero shouldBe 1
        }

        "another file, another version, too many lands or values out of range are refused" {
            val bytes = ProgressCodec.encode(Progress())
            ProgressCodec.decode(bytes.copyOf().also { it[0] = 0 }) shouldBe
                Outcome.Err(ProgressError.NOT_PROGRESS)
            ProgressCodec.decode(bytes.copyOf().also { it[4] = 4 }) shouldBe
                Outcome.Err(ProgressError.UNKNOWN_VERSION)
            // A crossing count past the land's end.
            ProgressCodec.decode(bytes.copyOf().also { it[7] = 6 }) shouldBe
                Outcome.Err(ProgressError.OUT_OF_RANGE)
            // Star bits past the last crossing's.
            ProgressCodec.decode(bytes.copyOf().also { it[11] = 1 }) shouldBe
                Outcome.Err(ProgressError.OUT_OF_RANGE)
            // A last land the game does not have.
            ProgressCodec.decode(bytes.copyOf().also { it[it.size - 1] = 9 }) shouldBe
                Outcome.Err(ProgressError.OUT_OF_RANGE)
            val more = Land.entries.size + 1
            val tooMany =
                byteArrayOf(0x43, 0x52, 0x53, 0x53, 3, 0, more.toByte()) + ByteArray(more * 5 + 2)
            ProgressCodec.decode(tooMany) shouldBe Outcome.Err(ProgressError.OUT_OF_RANGE)
            ProgressCodec.decode(byteArrayOf(1, 2)).shouldBeInstanceOf<Outcome.Err<ProgressError>>()
        }

        "lands open in order, each once the one before is finished" {
            checkAll(arbProgress) { p ->
                p.isOpen(Land.MEADOW) shouldBe true
                Land.entries.zipWithNext().forEach { (a, b) ->
                    p.isOpen(b) shouldBe p.of(a).finished
                }
            }
        }

        "a crossing done is never undone, its stars are kept, and a finished land plays again from 1" {
            checkAll(arbProgress, Arb.enum<Land>(), Arb.int(1, Land.CROSSINGS), Arb.long()) {
                p,
                land,
                crossing,
                seed ->
                val level = Level.make(land, crossing, seed)
                val taken = level.starRows.toSet()
                val after = p.crossed(level, taken)
                after.of(land).done shouldBe maxOf(p.of(land).done, crossing)
                check(after.starsIn(land) >= p.starsIn(land))
                after.crossed(level, taken) shouldBe after
                after.last shouldBe land
                Land.entries.filter { it != land }.forEach { after.of(it) shouldBe p.of(it) }
                after.nextCrossing(land) shouldBe
                    if (after.of(land).finished) 1 else after.of(land).done + 1
            }
        }

        "taking every star in every crossing of a land takes all there are" {
            checkAll(Arb.enum<Land>(), Arb.long()) { land, seed ->
                var p = Progress()
                for (c in 1..Land.CROSSINGS) {
                    val level = Level.make(land, c, seed)
                    p = p.crossed(level, level.starRows.toSet())
                }
                p.starsIn(land) shouldBe Progress.starsThereAre(land, seed)
                p.of(land).finished shouldBe true
                p.finished shouldBe setOf(land)
            }
        }

        "stars shown while crossing count each star once, as the land will keep them" {
            checkAll(arbProgress, Arb.enum<Land>(), Arb.int(1, Land.CROSSINGS), Arb.long()) {
                p,
                land,
                crossing,
                seed ->
                val level = Level.make(land, crossing, seed)
                val all = level.starRows.toSet()
                p.starsWith(level, emptySet()) shouldBe p.starsIn(land)
                p.starsWith(level, all) shouldBe p.crossed(level, all).starsIn(land)
                // Played again with every star already kept: taking them again adds nothing.
                val kept = p.crossed(level, all)
                kept.starsWith(level, all) shouldBe kept.starsIn(land)
            }
        }

        "the stars kept on a crossing are exactly the ones taken there, and no others" {
            checkAll(Arb.enum<Land>(), Arb.int(1, Land.CROSSINGS), Arb.set(Arb.int(0, 9), 0..6)) {
                land,
                c,
                rows ->
                val level = Level.make(land, c, 2026L)
                val p = Progress().crossed(level, rows)
                p.keptRows(level) shouldBe rows.filter { it in level.stars }.toSet()
                // Another crossing of the land keeps none of them.
                val other = Level.make(land, if (c == 1) 2 else 1, 2026L)
                p.keptRows(other) shouldBe emptySet()
            }
        }

        "stars taken on rows without one count for nothing" {
            checkAll(Arb.enum<Land>(), Arb.int(1, Land.CROSSINGS), Arb.set(Arb.int(0, 9), 0..6)) {
                land,
                c,
                rows ->
                val level = Level.make(land, c, 2026L)
                Progress().crossed(level, rows).starsIn(land) shouldBe
                    rows.count { it in level.stars }
            }
        }
    })
