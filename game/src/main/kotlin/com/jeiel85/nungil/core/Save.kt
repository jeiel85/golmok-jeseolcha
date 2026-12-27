package com.jeiel85.nungil.core

/** What is bought with coins, for every run to come. */
enum class Gear(val most: Int, private val price: Int, private val dearer: Int) {
    /** A wider blade. */ STEEL(5, 40, 40), /** Heaps matter less. */ PISTON(5, 40, 40), /** Faster. */ OIL(5, 50, 50), /** More time. */ COCOA(5, 60, 60), /** More coins. */ TILL(5, 60, 60);
    fun cost(level: Int) = price + dearer * level
}
/** What one can drive. Each but the first begins every run with a part of its own. */
enum class Truck(val price: Int, val part: Part?) { PLOW(0, null), TILLER(120, Part.ENGINE), DOZER(240, Part.BLADE), BAKERY(360, Part.FLASK), FIRE(480, Part.WHEELS), REINDEER(700, Part.TURBO) }

/** What is kept between runs. It is written as one line: `2;best score;furthest street;runs;coins;gear,...;trucks owned (0 or 1),...;the truck in use`. */
class Save(line: String = "") {
    var best = 0; private set
    var street = 0; private set
    var runs = 0; private set
    var coins = 0; private set
    val gear = IntArray(Gear.entries.size)
    private val own = IntArray(Truck.entries.size).also { it[0] = 1 }
    var truck = Truck.PLOW; private set

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, most: (Int) -> Int) = s.split(",").map { it.toIntOrNull() ?: -1 }.takeIf { it.size == n && it.withIndex().all { (i, v) -> v in 0..most(i) } }
        if (p.size == 8 && p[0] == "2") {
            val w = p.subList(1, 5).map { it.toIntOrNull() ?: -1 }; val g = numbers(p[5], gear.size) { Gear.entries[it].most }; val o = numbers(p[6], own.size) { 1 }; val t = p[7].toIntOrNull()?.let(Truck.entries::getOrNull)
            // (All or nothing: a line that makes no sense is not half believed.)
            if (w.all { it >= 0 } && g != null && o != null && t != null && (o[t.ordinal] == 1 || t == Truck.PLOW)) { best = w[0]; street = w[1]; runs = w[2]; coins = w[3]; g.forEachIndexed { i, v -> gear[i] = v }; o.forEachIndexed { i, v -> if (v == 1) own[i] = 1 }; truck = t }
        }
    }
    operator fun get(g: Gear) = gear[g.ordinal]
    fun has(t: Truck) = own[t.ordinal] == 1
    val line get() = "2;$best;$street;$runs;$coins;${gear.joinToString(",")};${own.joinToString(",")};${truck.ordinal}"
    fun buy(g: Gear): Boolean { val l = this[g]; if (l >= g.most || coins < g.cost(l)) return false; coins -= g.cost(l); gear[g.ordinal]++; return true }
    fun buy(t: Truck): Boolean { if (has(t) || coins < t.price) return false; coins -= t.price; own[t.ordinal] = 1; truck = t; return true }
    fun use(t: Truck): Boolean { if (!has(t)) return false; truck = t; return true }
    fun earn(n: Int) { coins = (coins + n).coerceAtMost(9_999_999) }
    /** A run is over. Says whether it brought more points than any before. */
    fun note(points: Int, streets: Int): Boolean { val more = runs > 0 && points > best; runs++; best = maxOf(best, points); street = maxOf(street, streets); return more }
    fun wipe() { best = 0; street = 0; runs = 0; coins = 0; gear.fill(0); own.fill(0); own[0] = 1; truck = Truck.PLOW }
}
