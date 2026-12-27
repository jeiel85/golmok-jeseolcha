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
}
