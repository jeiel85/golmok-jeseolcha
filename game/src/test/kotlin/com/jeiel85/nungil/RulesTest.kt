package com.jeiel85.nungil

import com.jeiel85.nungil.core.*
import com.jeiel85.nungil.core.Rules.CELL
import com.jeiel85.nungil.core.Rules.TILE
import kotlin.math.hypot
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class RulesTest {
    /** How many streets each of three drivers clears: whoever looks gets further, and nobody passes by chance. */
    @Test fun balance() {
        val got = Bot.entries.associateWith { b ->
            val all = (1..40).map { play(b, it) }.sortedBy { it.streets }; val c = all.size
            println("bal $b streets ${all[c / 4].streets}/${all[c / 2].streets}/${all[c * 3 / 4].streets} seconds ${all.map { it.seconds }.sorted()[c / 2].toInt()} score ${all.map { it.score }.sorted()[c / 2]} coins ${all.map { it.coins }.sorted()[c / 2]} by street " + (0 until all.maxOf { it.parts.size }).joinToString(" ") { d -> val m = all.mapNotNull { it.parts.getOrNull(d) }.sorted(); "${d + 1}:${(m[m.size / 2] * 100).toInt()}" })
            all[c / 2].streets
        }
        assertTrue("$got", got[Bot.MASH]!! == 0 && got[Bot.CASUAL]!! in 2..5 && got[Bot.SKILLED]!! >= 6)
    }
    private fun drive(r: Run, seconds: Float, aim: (Run) -> Float) { repeat((seconds * 60).toInt()) { if (r.phase != Phase.READY && r.phase != Phase.DRIVE) return; r.steer(aim(r)); r.step() } }

    @Test fun `every street is whole and its road hangs together`() {
        for ((n, m) in Streets.all.withIndex()) {
            assertEquals("street $n", Rules.ROWS, m.size); for (l in m) { assertEquals("street $n: $l", Rules.COLS, l.length); assertTrue(l.all { it in "#CSIOHT." }) }
            val road = (0 until 60).filter { Streets.road(m[it / 6][it % 6]) }; val met = hashSetOf(road.first()); val open = ArrayDeque(met); while (open.isNotEmpty()) { val q = open.removeFirst(); for (d in listOf(1, -1, 6, -6)) { val p = q + d; if (p in road && (kotlin.math.abs(d) == 6 || p / 6 == q / 6) && met.add(p)) open += p } }
            assertEquals("street $n is in pieces", road.size, met.size); val s = Street(m, 1f, Random(1)); assertTrue("street $n: no way for the bus", s.way.size >= 10); assertEquals(Rules.TALL - TILE / 2, s.way.first().second, .01f); assertEquals(TILE / 2, s.way.last().second, .01f)
        }
    }
    @Test fun `the blade moves snow and makes none`() {
        val r = Run(1); val s = r.street; val was = s.snow.sum(); drive(r, 1.2f) { 90f }; val now = s.snow.sum(); assertTrue("$was -> $now", now <= was + .01f && now > was * .97f); assertTrue(s.part > .08f)
        val behind = s.at(r.x, r.y - 1.2f); assertTrue("clear behind the truck", s.snow[behind] < Rules.CLEAR); assertTrue("a bank beside it", (0..6).maxOf { k -> s.snow[s.at(r.x + r.blade + .1f + k * CELL, r.y - 1.2f)] } > 1.4f)
    }
    @Test fun `what is clear is counted right all the time`() { val r = Run(4); val d = Driver(Bot.CASUAL, 4); repeat(40) { drive(r, .5f) { d.aim(it) }; val s = r.street; assertEquals(s.road.indices.count { s.road[it] && s.snow[it] < Rules.CLEAR }, s.clear) } }
    @Test fun `houses, trees and the edge hold the truck, and nothing goes wrong whatever is done`() {
        for (seed in 1..25) { val rng = Random(seed); val r = Run(seed, truck = Truck.entries.random(rng)); for (p in Part.entries) repeat(rng.nextInt(p.most + 1)) { r.add(p) }; var a = 90f
            repeat(3) { repeat(1500) { if (r.phase == Phase.READY || r.phase == Phase.DRIVE) { if (rng.nextInt(25) == 0) a = rng.nextFloat() * 360; r.steer(a); r.step(); assertTrue(r.x in 0f..Rules.WIDE && r.y in 0f..Rules.TALL); for (t in r.street.things) if (t.kind == 'H') assertFalse("in a house", kotlin.math.abs(r.x - t.x) < TILE / 2 - .2f && kotlin.math.abs(r.y - t.y) < TILE / 2 - .2f); if (r.events.size > 200) r.events.clear() } }
                assertTrue(r.street.snow.all { it.isFinite() && it >= 0f }); if (r.phase == Phase.LOST) r.revive(); if (r.phase == Phase.CLEARED) r.next() } }
    }
    @Test fun `clearing without a break counts more and more, and fills the turbo`() {
        val r = Run(7); val d = Driver(Bot.SKILLED, 7); var most = 0; var turbo = false; while (r.phase == Phase.READY || r.phase == Phase.DRIVE) { r.steer(d.aim(r)); r.step(); most = maxOf(most, r.times); turbo = turbo || r.events.any { it is Event.Turbo }; r.events.clear() }; assertTrue("$most", most >= 3); assertTrue(turbo)
    }
    @Test fun `the bus goes when enough is clear, and not before`() {
        val r = Run(2); r.steer(90f); r.send(); assertEquals(Phase.DRIVE, r.phase); val d = Driver(Bot.SKILLED, 2); while (r.phase == Phase.DRIVE && !r.enough) { r.steer(d.aim(r)); r.step() }; assertTrue(r.enough); val points = r.score; r.send(); assertEquals(Phase.CLEARED, r.phase); assertTrue("time left is worth something", r.score > points); r.next(); assertEquals(2, r.number); assertEquals(Phase.READY, r.phase)
    }
    @Test fun `when time is over the street is lost, and once more time can be had`() { val r = Run(1); drive(r, 200f) { 0f }; assertTrue(r.lost); r.revive(); assertEquals(Phase.DRIVE, r.phase); assertEquals(15f, r.left, .01f); drive(r, 60f) { 0f }; assertTrue(r.lost); r.revive(); assertTrue("only once", r.lost) }
    @Test fun `a snowman bursts, a car honks and gives way, a coin is found`() {
        val r = Run(1); r.skip(4); val s = r.street; val snowman = Thing('S', r.x, r.y + 2f, .36f, 0); val car = Thing('C', r.x, r.y + 3.4f, .46f, 0); s.things.clear(); s.things += snowman; s.things += car; s.coins.clear(); s.coins += Thing('o', r.x, r.y + 1f, .2f, 0); r.events.clear(); drive(r, 1.6f) { 90f }
        assertTrue(r.events.any { it is Event.Coin }); assertTrue(snowman.gone && r.events.any { it is Event.Smash }); assertTrue(r.events.any { it is Event.Honk }); assertTrue(car.y > r.y + .5f); assertEquals(4, r.found)
    }
    @Test fun `every part does what it says`() {
        fun one(p: Part?, n: Int, bot: Bot = Bot.SKILLED) = (1..14).map { seed -> val r = Run(seed); if (p != null) repeat(n) { r.add(p) }; val d = Driver(bot, seed); while (r.phase == Phase.READY || r.phase == Phase.DRIVE) { r.steer(d.aim(r)); r.step(); r.events.clear(); if (r.time > 16f) break }; r.street.part }.average()
        val plain = one(null, 0); for (p in listOf(Part.BLADE, Part.WHEELS, Part.SALT, Part.TWIN, Part.BALL, Part.FLAME)) { val got = one(p, p.most); println("bal $p $got plain $plain"); assertTrue("$p: $got, without it $plain", got > plain + .01) }
        val e = Run(3); repeat(4) { e.add(Part.ENGINE) }; val f = Run(3); drive(e, 1f) { 90f }; drive(f, 1f) { 90f }; assertTrue("a strong engine gets further through snow", e.y > f.y + .05f)
        val a = Run(3).also { it.add(Part.FLASK) }.also { it.next() }; val b = Run(3).also { it.next() }; assertEquals(4f, a.whole - b.whole, .01f)
    }
    @Test fun `the same seed and the same hand give the same run`() {
        fun one() = play(Bot.CASUAL, 9).let { listOf(it.streets, it.score, it.coins) }
        assertEquals(one(), one())
    }
}
