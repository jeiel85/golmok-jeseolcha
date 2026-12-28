package com.jeiel85.nungil

import com.jeiel85.nungil.core.*
import org.junit.Assert.*
import org.junit.Test

class SaveTest {
    @Test fun `what is written is read again`() {
        val s = Save(); s.earn(500); assertTrue(s.buy(Gear.OIL)); assertTrue(s.buy(Truck.TILLER)); assertFalse("the first run is no record", s.note(900, 3)); assertTrue(s.note(1200, 2)); assertFalse(s.note(1000, 5))
        val r = Save(s.line); assertEquals(s.line, r.line); assertEquals(1200, r.best); assertEquals(5, r.street); assertEquals(3, r.runs); assertEquals(1, r[Gear.OIL]); assertEquals(Truck.TILLER, r.truck); assertEquals(500 - 50 - 120, r.coins); assertTrue(r.use(Truck.PLOW)); assertFalse(r.use(Truck.FIRE)); assertEquals(Truck.PLOW, r.truck)
    }
    @Test fun `a line that makes no sense is not believed`() {
        val good = Save().also { it.earn(9); it.note(30, 1) }.line; assertEquals(9, Save(good).coins)
        for (bad in listOf("", "x", "1;2;3", good.replaceFirst("2;", "3;"), good.dropLast(1) + "4", good.dropLast(1) + "9", good + ";1", good.replaceFirst("0,0", "99,0"), good.replace(";9;", ";-9;"))) { val s = Save(bad); assertEquals(bad, 0, s.coins); assertEquals(bad, 0, s.best); assertTrue(s.has(Truck.PLOW)); assertEquals(Truck.PLOW, s.truck) }
    }
    @Test fun `nothing is bought without coins or beyond its limit`() { val s = Save(); assertFalse(s.buy(Gear.STEEL)); assertFalse(s.buy(Truck.DOZER)); s.earn(9_999_999); for (g in Gear.entries) { repeat(g.most) { assertTrue(s.buy(g)) }; val left = s.coins; assertFalse(s.buy(g)); assertEquals(left, s.coins) } }
    @Test fun `what is bought helps from the start`() {
        val g = IntArray(Gear.entries.size) { 2 }; val r = Run(3, g); val p = Run(3); assertTrue(r.blade > p.blade && r.top > p.top && r.whole > p.whole); assertTrue(Rules.coins(20, 4, 2) > Rules.coins(20, 4, 0)); for (t in Truck.entries) if (t.part != null) assertEquals(1, Run(1, truck = t)[t.part!!])
    }
    @Test fun `wiping leaves the beginning`() { val s = Save(); s.earn(9999); s.buy(Gear.OIL); s.buy(Truck.FIRE); s.note(700, 3); s.wipe(); assertEquals(Save().line, s.line) }
    @Test fun `no ad before the second run is over nor soon after another`() { val b = Breaks(); assertFalse(b.due(1000)); b.finished(); assertFalse(b.due(1000)); b.finished(); assertTrue(b.due(1000)); b.shown(1000); assertFalse(b.due(1179)); assertTrue(b.due(1180)) }

    @Test fun `a run goes on just as it stood`() {
        var through = 0; var lost = 0
        for (seed in 1..6) {
            val r = Run(seed, IntArray(Gear.entries.size) { minOf(seed % 3, Gear.entries[it].most) }, Truck.entries[seed % Truck.entries.size]); val driver = Driver(if (seed % 3 == 0) Bot.MASH else Bot.SKILLED, seed); var n = 0
            fun same(): Run {
                val q = Run.read(r.line)!!; assertEquals(if (r.phase == Phase.DRIVE) Phase.READY else r.phase, q.phase); assertEquals(r.number, q.number); assertEquals(r.street.map, q.street.map); assertEquals("as much is clear", r.street.clear, q.street.clear); assertEquals(r.street.part, q.street.part, 0f); assertEquals(r.score, q.score); assertEquals(r.left, q.left, 0f); assertEquals(r.times, q.times); assertEquals(r.charge, q.charge, 0f)
                for ((i, h) in r.street.snow.withIndex()) assertEquals("the snow lies as it lay", h, q.street.snow[i], if (h < 4f) .0040f else .0313f); assertArrayEquals(r.street.seen, q.street.seen); assertArrayEquals(r.street.ice, q.street.ice); for (p in Part.entries) assertEquals(r[p], q[p]); for ((a, b) in r.street.things.zip(q.street.things)) { assertEquals(a.look, b.look); assertEquals(a.x, b.x, 0f); assertEquals(a.gone, b.gone) }
                // Written down again it says the same (but for the moment it waits now).
                assertEquals(r.line.split(";").filterIndexed { i, _ -> i != 4 }, q.line.split(";").filterIndexed { i, _ -> i != 4 }); assertEquals("the same street comes next", Run.read(r.line)!!.also { it.next() }.street.map, q.also { it.next() }.street.map); return Run.read(r.line)!!
            }
            while (!r.lost && r.number < 5) {
                if (n++ % 90 == 0) same()
                when (r.phase) { Phase.READY, Phase.DRIVE -> { r.steer(driver.aim(r)); r.step(); if (r.enough) r.send() }; Phase.CLEARED -> { through++; same(); r.offers().firstOrNull()?.let(r::add); same(); r.next() }; Phase.LOST -> Unit }
                r.events.clear()
            }
            if (r.lost) { lost++; val q = same(); q.revive(); assertEquals(Phase.DRIVE, q.phase); assertEquals(15f, q.left, 0f); val again = Run.read(q.line)!!; while (again.phase == Phase.READY || again.phase == Phase.DRIVE) { again.steer(90f); again.step() }; if (again.lost) { again.revive(); assertTrue("only once", again.lost) } }
        }
        assertTrue("through $through", through > 2); assertTrue("lost $lost", lost > 0)
    }
    @Test fun `a line of a run that makes no sense is not believed`() {
        val good = Run(7).also { it.steer(90f); repeat(90) { _ -> it.step() } }.line; assertNotNull(Run.read(good)); val p = good.split(";")
        fun with(i: Int, v: String) = p.toMutableList().also { it[i] = v }.joinToString(";")
        for (bad in listOf("", "x", "$good;1", with(0, "2"), with(2, "99"), with(3, "0"), with(4, "9"), with(5, "999"), with(5, "5"), with(6, "-1"), with(6, "NaN"), with(7, "99"), with(11, "0"), with(12, "0"), with(17, "-3"), with(19, "2"), with(22, "0,0"), with(22, p[22].replaceFirst("0", "99")), with(23, p[23] + ",0"), with(24, "999"), with(25, ""), with(26, "1"), with(27, p[27].drop(2)), with(27, "??" + p[27].drop(2)))) assertNull(bad.take(200), Run.read(bad))
    }
}
