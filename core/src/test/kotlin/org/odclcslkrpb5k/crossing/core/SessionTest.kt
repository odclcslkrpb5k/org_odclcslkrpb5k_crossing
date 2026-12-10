package org.odclcslkrpb5k.crossing.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll

private const val SEED = 2026L

/** A crossing already at its goal. */
private fun atGoal(crossing: Int = 1) =
    World(Level.make(Land.MEADOW, crossing, SEED), player = Player.at(5, 0))

class SessionTest :
    StringSpec({
        "the goal is celebrated for a moment, then handed on once, however the ticks are run" {
            checkAll(Arb.int(1, 9)) { perRun ->
                val session = Session(atGoal())
                val handed = mutableListOf<World>()
                session.onFinished = { handed += it }
                var ran = 0
                while (ran < Session.CELEBRATE_TICKS * 4) {
                    session.run(perRun)
                    ran += perRun
                    if (ran < Session.CELEBRATE_TICKS) handed shouldBe emptyList()
                }
                handed.size shouldBe 1
                handed.single().finished shouldBe true
                session.celebration shouldBe 1f
            }
        }

        "a land's last crossing celebrates longer, for its creature" {
            val session = Session(atGoal(), finale = true)
            var handed = 0
            session.onFinished = { handed++ }
            session.run(Session.CELEBRATE_TICKS.toInt() + 1)
            handed shouldBe 0
            session.run(Session.FINALE_TICKS.toInt())
            handed shouldBe 1
        }

        "a crossing started when one is handed on plays at once; the finished one never returns" {
            checkAll(Arb.int(1, 9)) { perRun ->
                val next = World(Level.make(Land.MEADOW, 2, SEED))
                val session = Session(atGoal())
                var handed = 0
                session.onFinished = {
                    handed++
                    session.start(next)
                }
                repeat(((Session.CELEBRATE_TICKS * 3) / perRun).toInt() + 1) {
                    session.run(perRun)
                    // Once handed on, every later look sees the new crossing, never the old one.
                    if (handed > 0) session.world.level shouldBe next.level
                }
                handed shouldBe 1
                session.world.finished shouldBe false
                session.world.level shouldBe next.level
                session.celebration shouldBe 0f
                check(session.world.tick > 0) { "the new crossing did not run" }
            }
        }

        "the switch to a new crossing makes no sound" {
            val session = Session(atGoal())
            val heard = mutableListOf<Event>()
            session.onFinished = { session.start(World(Level.make(Land.MEADOW, 2, SEED))) }
            session.run(Session.CELEBRATE_TICKS.toInt() * 2) { e, _ -> heard += e }
            heard shouldBe emptyList()
        }

        "hops are taken in order, at most two waiting, and none while celebrating" {
            val level = Level.make(Land.MEADOW, 1, SEED)
            val session = Session(World(level, player = Player.at(5, Board.START_ROW)))
            session.ask(Move.LEFT)
            session.ask(Move.LEFT)
            session.ask(Move.LEFT)
            session.run(3)
            session.world.player shouldBe Player.at(3, Board.START_ROW)
            session.ask(Move.RIGHT)
            session.forget()
            session.run(1)
            session.world.player shouldBe Player.at(3, Board.START_ROW)
            val done = Session(atGoal())
            done.ask(Move.DOWN)
            done.run(1)
            done.world.player shouldBe Player.at(5, 0)
        }
    })
