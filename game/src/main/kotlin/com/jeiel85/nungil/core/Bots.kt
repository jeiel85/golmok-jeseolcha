package com.jeiel85.nungil.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Drives by itself, to see how hard the streets are and whether skill matters. */
enum class Bot(val every: Float, val ways: Int) { /** Turns any way now and then. */ MASH(.7f, 0), /** Goes where much snow lies, looks up now and then. */ CASUAL(.42f, 8), /** Looks all around all the time. */ SKILLED(.12f, 24) }

/** Where a bot wants to go now (degrees). */
class Driver(private val bot: Bot, seed: Int) {
    private val rng = Random(seed); private var wait = 0f; private var to = 90f
    fun aim(r: Run): Float {
        wait -= Rules.STEP; if (wait > 0f) return to; wait = bot.every * (.7f + rng.nextFloat() * .6f)
        if (bot == Bot.MASH) { to = rng.nextInt(8) * 45f; return to }
        var top = 0f; var best = Float.NaN
        for (k in 0 until bot.ways) { val a = k * 360f / bot.ways; val w = worth(r, a) * if (bot == Bot.CASUAL) .6f + rng.nextFloat() * .8f else 1f; if (w > top) { top = w; best = a } }
        // (Held by something: another way, whichever.)
        if (r.speed < 1.2f && r.time > 1f && r.heap < 1f) { to = rng.nextFloat() * 360; wait = .3f; return to }
        to = if (top > 7f) best else away(r) ?: to; if (bot == Bot.CASUAL) to += rng.nextInt(-14, 15); return to
    }
    /** How much a straight line this way would clear before something is in the way. */
    private fun worth(r: Run, deg: Float): Float {
        val s = r.street; val a = Math.toRadians(deg.toDouble()); val dx = cos(a).toFloat(); val dy = sin(a).toFloat(); var d = (deg - r.heading) % 360f; if (d > 180) d -= 360; if (d < -180) d += 360; var sum = 0f; var f = .5f
        while (f < 4f) { val m = s.at(r.x + dx * f, r.y + dy * f); if (m < 0 || intArrayOf(-1, 0, 1).any { e -> s.at(r.x + dx * f - dy * e * .34f, r.y + dy * f + dx * e * .34f).let { it >= 0 && s.solid[it] } }) break; for (o in -3..3) { val q = s.at(r.x + dx * f - dy * o / 3f * min(.8f, r.blade), r.y + dy * f + dx * o / 3f * min(.8f, r.blade)); if (q >= 0 && s.road[q] && s.snow[q] >= Rules.CLEAR) sum += 1.4f - f * .25f }; f += .2f }
        return sum * (1 - abs(d) / 180 * .45f)
    }
    /** The way to the nearest place that is not clear, around the houses. */
    private fun away(r: Run): Float? {
        val s = r.street; val k = 4; val w = Rules.GW / k; val h = Rules.GH / k; val from = (r.y / Rules.CELL / k).toInt().coerceIn(0, h - 1) * w + (r.x / Rules.CELL / k).toInt().coerceIn(0, w - 1); val came = IntArray(w * h) { -2 }; came[from] = -1; val open = ArrayDeque(listOf(from))
        fun cell(p: Int) = (p / w * k + k / 2) * Rules.GW + p % w * k + k / 2
        while (open.isNotEmpty()) { val p = open.removeFirst(); val q = cell(p)
            if (p != from && s.road[q] && s.snow[q] >= Rules.CLEAR) { var a = p; while (came[a] != from && came[a] >= 0) { val b = came[a]; if (came[b] == from || came[b] < 0) break; a = b }; var c = p; val path = ArrayList<Int>(); while (c >= 0 && c != from) { path += c; c = came[c] }; val g = path[max(0, path.size - 4)]; return Math.toDegrees(kotlin.math.atan2((g / w * k + k / 2) * Rules.CELL - r.y.toDouble(), (g % w * k + k / 2) * Rules.CELL - r.x.toDouble())).toFloat() }
            for (d in intArrayOf(1, -1, w, -w)) { val n = p + d; if (n !in came.indices || abs(n % w - p % w) > 1 || came[n] != -2) continue; val c = cell(n); if (s.solid[c]) continue; came[n] = p; open += n } }
        return null
    }
}
class Played(val streets: Int, val score: Int, val seconds: Float, val parts: List<Float>, val coins: Int)
fun play(bot: Bot, seed: Int, most: Int = 15, see: (Run, Event) -> Unit = { _, _ -> }): Played {
    val r = Run(seed); val d = Driver(bot, seed); val rng = Random(seed + 1); val parts = ArrayList<Float>(); val best = listOf(Part.BLADE, Part.WHEELS, Part.ENGINE, Part.TWIN, Part.BALL)
    while (!r.lost && r.number <= most) { when (r.phase) { Phase.READY, Phase.DRIVE -> { r.steer(d.aim(r)); r.step(); if (r.enough && bot != Bot.SKILLED && r.street.part > r.goal + .05f) r.send() }; Phase.CLEARED -> { parts += r.street.part; val o = r.offers(); r.add(if (bot == Bot.SKILLED) o.minBy { best.indexOf(it).let { i -> if (i < 0) 9 else i } } else o.random(rng)); r.next() }; Phase.LOST -> Unit }; r.events.forEach { see(r, it) }; r.events.clear() }
    if (r.lost) parts += r.street.part; return Played(r.number - 1, r.score, r.time, parts, r.found)
}

/** One who plays run after run and tries for the goals. `then` is told after each: the run, the goals and the minutes gone by. */
fun career(bot: Bot, seed: Int, runs: Int, then: (Int, Goals, Double) -> Unit) { val goals = Goals(); val save = Save(); var t = 0.0; repeat(runs) { t += one(bot, seed * 1009 + it, goals, save) / 60; goals.fresh.clear(); then(it, goals, t) } }
/** How many are done after each run, the minutes, and for how many runs each goal stood open. */
fun pace(runs: Int, who: Int = 5, bots: List<Pair<Bot, Int>> = listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4)) {
    for ((bot, many) in bots) {
        val done = Array(many) { IntArray(who) }; val min = DoubleArray(many); val open = IntArray(Goal.entries.size)
        (0 until who).toList().parallelStream().forEach { w -> val seen = IntArray(Goal.entries.size); career(bot, w + 1, many) { n, g, t -> done[n][w] = g.finished; synchronized(min) { min[n] += t / who }; for (i in 0 until Goals.OPEN) g[i]?.let { seen[it.ordinal]++ } }; synchronized(open) { seen.forEachIndexed { i, v -> open[i] += v } } }
        println("$bot, goals done after a run: " + done.indices.filter { it < 5 || it % 5 == 4 }.joinToString("  ") { "${it + 1}: ${done[it].sorted()[who / 2]} (%.0f min)".format(min[it]) }); println("   runs each stood open: " + Goal.entries.joinToString(" ") { "$it %.1f".format(open[it.ordinal].toFloat() / who) })
    }
}
/** One run of a bot that also tries for the goals; about how many seconds a person takes for it. */
private fun one(bot: Bot, seed: Int, goals: Goals, save: Save): Double { goals.begin(); goals.top(Goal.TRUCKS_3, 1 + save.runs / 6); var watch: Watch? = null; val p = play(bot, seed, 16) { r, e -> (watch ?: Watch(goals, r).also { watch = it }).see(e) }; save.note(p.score, p.streets); return p.seconds + p.streets * 6.0 + 8 }

/** ./gradlew :game:balance -Pruns=20 */
fun main(args: Array<String>) {
    val runs = args.firstOrNull()?.toInt() ?: 20
    for (b in Bot.entries) { val p = (1..12).toList().parallelStream().map { play(b, it) }.toList(); println("$b: streets %.1f, score %d".format(p.map { it.streets }.average(), p.map { it.score }.average().toInt())) }
    pace(runs, 3, listOf(Bot.MASH to runs, Bot.CASUAL to runs, Bot.SKILLED to runs / 4))
}
