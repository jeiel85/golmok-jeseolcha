package com.jeiel85.nungil.core

import kotlin.math.max
import kotlin.math.min

/** How a goal is counted: over all runs, anew in every run, or as the most there was at a time. */
enum class Sort { ALL, RUN, ONCE }

/** Things to try, the easy ones first. Later ones ask for what one would not do by oneself. */
enum class Goal(val sort: Sort, val need: Int, val pay: Int) {
    /** Streets the bus came through. */ STREET_1(Sort.RUN, 1, 30), /** Coins found. */ COIN_15(Sort.ALL, 15, 30), /** Points for snow, so many times over. */ TIMES_3(Sort.ONCE, 3, 30),
    /** Snowmen. */ MAN_5(Sort.ALL, 5, 30), /** Turbos. */ TURBO_4(Sort.ALL, 4, 30), STREET_3(Sort.RUN, 3, 40),
    /** The bus was sent with time left. */ EARLY_5(Sort.ALL, 5, 40), /** Everything on the road, down to the last flake. */ WHOLE_1(Sort.ALL, 1, 50), /** Parked cars pushed. */ HONK_15(Sort.ALL, 15, 40),
    TIMES_5(Sort.ONCE, 5, 50), SCORE_7(Sort.RUN, 7_000, 50), /** Different parts on the truck. */ PARTS_4(Sort.ONCE, 4, 50),
    /** Streets made in a snowstorm, on ice, in the rush hour. */ STORM_2(Sort.ALL, 2, 60), MAN_10(Sort.RUN, 10, 60), STREET_5(Sort.RUN, 5, 60),
    /** Sent with much time left. */ EARLY_12(Sort.ONCE, 12, 60), /** Streets without running into a house or a tree. */ SOFT_2(Sort.ALL, 2, 70), ICE_2(Sort.ALL, 2, 60),
    COIN_60(Sort.RUN, 60, 70), WHOLE_4(Sort.ALL, 4, 80), SCORE_15(Sort.RUN, 15_000, 80), /** One part, as far as it goes. */ LEVEL_3(Sort.ONCE, 3, 80),
    /** Trucks in the garage. */ TRUCKS_3(Sort.ONCE, 3, 90), RUSH_5(Sort.ALL, 5, 90), STREET_8(Sort.RUN, 8, 100), TURBO_12(Sort.RUN, 12, 100),
    WHOLE_3(Sort.RUN, 3, 120), SCORE_30(Sort.RUN, 30_000, 130), STREET_11(Sort.RUN, 11, 150), STREET_14(Sort.RUN, 14, 200)
}

/** Three goals at a time. What is done stays in its place until the next run begins (or `turn`). It is written as one line: `1;done (0 or 1),…;the open ones (-1: none left);how far each is (-1: no more in this run)`. */
class Goals(line: String = "") {
    private val done = IntArray(Goal.entries.size)
    private val open = IntArray(OPEN) { it }
    private val count = IntArray(OPEN)
    /** Done since this was last looked at. */
    val fresh = ArrayDeque<Goal>()

    init {
        val p = line.split(";")
        fun numbers(s: String, n: Int, within: IntRange) = s.split(",").map { it.toIntOrNull() ?: -9 }.takeIf { it.size == n && it.all { v -> v in within } }
        if (p.size == 4 && p[0] == "1") {
            val d = numbers(p[1], done.size, 0..1); val o = numbers(p[2], OPEN, -1 until done.size); val c = numbers(p[3], OPEN, -1..Int.MAX_VALUE)
            // (All or nothing: a line that makes no sense is not half believed.)
            if (d != null && o != null && c != null && o.filter { it >= 0 }.let { it.toSet().size == it.size }) { d.forEachIndexed { i, v -> done[i] = v }; o.forEachIndexed { i, v -> open[i] = v }; 
                // (What is asked for may have been more when this was written: one that is still open is never further than just before its end.)
                c.forEachIndexed { i, v -> count[i] = if (o[i] >= 0 && d[o[i]] == 0) min(v, Goal.entries[o[i]].need - 1) else v }; if (o.any { it < 0 }) turn() }
        }
    }
    val line get() = "1;${done.joinToString(",")};${open.joinToString(",")};${count.joinToString(",")}"
    operator fun get(slot: Int): Goal? = open[slot].takeIf { it >= 0 }?.let { Goal.entries[it] }
    /** How far the one in this place is; -1: no more in this run. */
    fun far(slot: Int) = count[slot]
    fun has(g: Goal) = done[g.ordinal] == 1
    val finished get() = done.sum()
    val all get() = finished == done.size

    private fun set(g: Goal, to: (Int) -> Int) {
        val i = open.indexOf(g.ordinal); if (i < 0 || has(g) || count[i] < 0) return
        count[i] = to(count[i]).coerceAtMost(g.need); if (count[i] >= g.need) { done[g.ordinal] = 1; fresh += g }
    }
    fun add(g: Goal, n: Int = 1) = set(g) { it + n }
    fun top(g: Goal, n: Int) = set(g) { max(it, n) }
    /** It cannot be done in this run any more. */
    fun fail(g: Goal) { val i = open.indexOf(g.ordinal); if (i >= 0 && !has(g)) count[i] = -1 }
    /** A run begins. */
    fun begin() { turn(); for (i in open.indices) if (this[i]?.sort == Sort.RUN) count[i] = 0 }
    /** The next ones take the place of those that are done. Says which places changed. */
    fun turn(): List<Int> = open.indices.filter { i -> open[i] < 0 || done[open[i]] == 1 }.filter { i -> val was = open[i]; open[i] = done.indices.firstOrNull { done[it] == 0 && it !in open } ?: -1; count[i] = 0; open[i] != was }
    /** Lets one be, without its coins. */
    fun skip(slot: Int) { val g = this[slot] ?: return; done[g.ordinal] = 1; turn() }
    fun wipe() { done.fill(0); count.fill(0); for (i in open.indices) open[i] = i; fresh.clear() }
    companion object { const val OPEN = 3 }
}

/** Looks on while a run is driven, and counts what the goals ask for. */
class Watch(private val goals: Goals, private val run: Run) {
    /** Whether something hard was run into on this street (not known of one that was read from its line half done: then it counts as so). */
    private var bumped = run.street.clear > run.street.cells / 20; private var number = run.number
    fun see(e: Event) {
        if (run.number != number) { number = run.number; bumped = false }
        when (e) {
            is Event.Coin -> { goals.add(Goal.COIN_15); goals.top(Goal.COIN_60, run.found) }
            is Event.Smash -> { goals.add(Goal.MAN_5); goals.add(Goal.MAN_10); goals.add(Goal.COIN_15, e.coins); goals.top(Goal.COIN_60, run.found) }
            is Event.Times -> { goals.top(Goal.TIMES_3, e.now); goals.top(Goal.TIMES_5, e.now) }
            is Event.Turbo -> { goals.add(Goal.TURBO_4); goals.add(Goal.TURBO_12) }
            is Event.Honk -> goals.add(Goal.HONK_15)
            is Event.Bump -> bumped = true
            is Event.Through -> {
                for (g in listOf(Goal.STREET_1, Goal.STREET_3, Goal.STREET_5, Goal.STREET_8, Goal.STREET_11, Goal.STREET_14)) goals.top(g, run.number); for (g in listOf(Goal.SCORE_7, Goal.SCORE_15, Goal.SCORE_30)) goals.top(g, run.score / 50 * 50)
                if (e.left >= 3f) goals.add(Goal.EARLY_5); goals.top(Goal.EARLY_12, e.left.toInt()); if (e.whole) for (g in listOf(Goal.WHOLE_1, Goal.WHOLE_4, Goal.WHOLE_3)) goals.add(g); if (!bumped) goals.add(Goal.SOFT_2)
                when (run.sky) { Sky.STORM -> goals.add(Goal.STORM_2); Sky.ICE -> goals.add(Goal.ICE_2); Sky.RUSH -> goals.add(Goal.RUSH_5); else -> Unit }; parts()
            }
            else -> Unit
        }
    }
    /** What is on the truck; also asked when something is chosen. */
    fun parts() { val n = Part.entries.map { run[it] }; goals.top(Goal.PARTS_4, n.count { it > 0 }); goals.top(Goal.LEVEL_3, n.max()) }
}
