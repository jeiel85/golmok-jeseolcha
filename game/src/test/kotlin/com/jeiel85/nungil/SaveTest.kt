package com.jeiel85.nungil

import com.jeiel85.nungil.core.*
import com.jeiel85.nungil.view.Words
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
        for (bad in listOf("", "x", "$good;1", with(0, "3"), with(0, "1"), with(28, "9"), with(28, ""), p.dropLast(1).joinToString(";"), with(2, "99"), with(3, "0"), with(4, "9"), with(5, "999"), with(5, "5"), with(6, "-1"), with(6, "NaN"), with(7, "99"), with(11, "0"), with(12, "0"), with(17, "-3"), with(19, "2"), with(22, "0,0"), with(22, p[22].replaceFirst("0", "99")), with(23, p[23] + ",0"), with(24, "999"), with(25, ""), with(26, "1"), with(27, p[27].drop(2)), with(27, "??" + p[27].drop(2)))) assertNull(bad.take(200), Run.read(bad))
    }

    @Test fun `goals are counted, paid once, and make room for the next`() {
        val g = Goals(); val all = Goal.entries; assertEquals(all.take(Goals.OPEN), (0 until Goals.OPEN).map { g[it] })
        fun open(s: Sort): Int { while (true) { val i = (0 until Goals.OPEN).firstOrNull { g[it]?.sort == s && g[it]!!.need > 2 }; if (i != null) return i; g.skip((0 until Goals.OPEN).first { g[it] != null }) } }
        val i = open(Sort.ALL); val a = g[i]!!; g.add(a, a.need - 1); assertEquals(a.need - 1, g.far(i)); assertTrue("skipping pays nothing", g.fresh.isEmpty()); g.add(a); assertEquals(listOf(a), g.fresh.toList()); g.add(a, 50); assertEquals("only once", 1, g.fresh.size); assertEquals("stays until the run is over", a, g[i])
        val closed = all.last(); g.top(closed, closed.need); assertFalse("one that is not open does not count", g.has(closed)); g.begin(); assertNotEquals(a, g[i]); assertEquals(0, g.far(i)); assertTrue(g.turn().isEmpty())
        val j = open(Sort.RUN); val b = g[j]!!; g.top(b, 2); g.top(b, 1); assertEquals(2, g.far(j)); g.begin(); assertEquals("anew in every run", 0, g.far(j)); g.fail(b); g.top(b, b.need); assertFalse("given away in this run", g.has(b)); assertEquals(-1, Goals(g.line).far(j)); g.begin(); g.top(b, b.need); assertTrue(g.has(b))
        val k = open(Sort.ONCE); val c = g[k]!!; g.top(c, c.need - 1); g.begin(); assertEquals("the most at a time stays", c.need - 1, g.far(k))
    }
    @Test fun `goals are kept, and a line of them that makes no sense is not believed`() {
        val g = Goals(); val a = g[0]!!; val b = g[1]!!; g.top(a, a.need - 1); g.top(b, b.need); val again = Goals(g.line); assertEquals(g.line, again.line); assertTrue(again.has(b)); assertEquals(a.need - 1, again.far(0)); assertEquals(1, again.finished)
        val none = Goals().line; val p = g.line.split(";"); for (bad in listOf("", "x", "2;" + p.drop(1).joinToString(";"), g.line + ";1", "1;1,1;${p[2]};${p[3]}", "1;${p[1]};0,0,1;${p[3]}", "1;${p[1]};0,1,99;${p[3]}", "1;${p[1]};${p[2]};0,-2,0", "1;${p[1]};${p[2]};0,0")) assertEquals("read: $bad", none, Goals(bad).line)
        val more = Goals("1;${p[1]};${p[2]};999999,${p[3].split(",").drop(1).joinToString(",")}"); assertEquals("asked for less than it was", a.need - 1, more.far(0)); assertFalse(more.has(a))
        while (!g.all) g.skip((0 until Goals.OPEN).first { g[it] != null }); val end = Goals(g.line); assertTrue(end.all); assertNull(end[0]); assertEquals(Goal.entries.size, end.finished); end.begin(); assertNull(end[0]); g.wipe(); assertEquals(none, g.line)
        assertEquals("each has words of its own", Goal.entries.size, Goal.entries.map(Words::goal).toSet().size)
    }

    @Test fun `the first goals come at once, the last ones only to who has learned to play`() {
        val new = (1..3).toList().parallelStream().map { w -> ArrayList<Int>().also { career(Bot.CASUAL, w, 4) { _, g, _ -> it += g.finished } } }.toList(); assertTrue("something in the first run: $new", new.all { it[0] >= 1 }); assertTrue("$new", new.sumOf { it.last() } >= 12); assertTrue("not all at once $new", new.all { it.last() < Goal.entries.size / 2 })
    }

    @Test fun `every sky leaves a street that can be driven, and the same one is found again`() {
        val met = HashSet<Sky>()
        for (seed in 1..60) { val r = Run(seed); var was = Sky.CLEAR; while (r.number < 9) { r.next(); assertEquals(r.sky, r.sky(r.number)); if (r.number < Rules.PLAIN) assertEquals(Sky.CLEAR, r.sky); assertTrue("not twice in a row", r.sky == Sky.CLEAR || r.sky != was); was = r.sky; met += r.sky; assertTrue(r.street.way.size >= Rules.ROWS); val (x, y) = r.street.way.last(); assertEquals('#', r.street.map.last()[(x / Rules.TILE).toInt()]); assertTrue(r.street.things.none { it.kind == 'C' && kotlin.math.hypot(it.x - x, it.y - y) < 1f }) } }
        assertEquals(Sky.entries.toSet(), met)
        val storm = (1..500).first { Run(it).sky(Rules.PLAIN) == Sky.STORM }; val r = Run(storm); r.skip(Rules.PLAIN); val q = Run.read(r.line)!!; assertEquals(r.street.map, q.street.map); assertEquals(Sky.STORM, q.sky); assertEquals(r.line, q.line)
        // A line from before there was a sky is still read, and its street has none.
        val old = r.line.split(";").dropLast(1).toMutableList().also { it[0] = "1" }.joinToString(";"); val o = Run.read(old); assertTrue(o == null || o.sky == Sky.CLEAR); val calm = Run((1..500).first { Run(it).sky(Rules.PLAIN) == Sky.CLEAR }).also { it.skip(Rules.PLAIN) }; val same = Run.read(calm.line.split(";").dropLast(1).toMutableList().also { it[0] = "1" }.joinToString(";")); assertNotNull("an old line goes on", same); assertEquals(calm.line, same!!.line); assertNull(Run.read(r.line.dropLast(1) + "0"))
    }
    @Test fun `in a storm snow comes back, and counts once more`() {
        val seed = (1..500).first { Run(it).sky(Rules.PLAIN) == Sky.STORM }; val r = Run(seed); r.skip(Rules.PLAIN); for (q in r.street.snow.indices) r.street.set(q, 0f); val all = r.street.clear; assertEquals(r.street.cells, all)
        r.street.fall(r.x, r.y, Rules.DRIFT_WIDE, Rules.DRIFT_HIGH); assertTrue("something lies there", all - r.street.clear in 20..200); assertTrue("and is new", r.street.melt(r.x, r.y, 1f, 9f).second in 20..200); assertEquals(all, r.street.clear); assertEquals("only once", 0, r.street.melt(r.x, r.y, 1f, 9f).second)
    }
}
