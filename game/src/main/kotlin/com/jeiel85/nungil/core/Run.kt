package com.jeiel85.nungil.core

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class Phase { /** Until the first touch: the clock stands. */ READY, DRIVE, /** The bus is through: something is to be chosen. */ CLEARED, LOST }

sealed class Event {
    /** Snow was moved: how much, and how many cells are clear for the first time. */
    class Plowed(val x: Float, val y: Float, val heap: Float, val fresh: Int) : Event()
    class Smash(val x: Float, val y: Float, val coins: Int) : Event()
    class Honk(val thing: Thing) : Event()
    class Bump(val x: Float, val y: Float, val hard: Float) : Event()
    class Coin(val x: Float, val y: Float) : Event()
    class Turbo : Event()
    class Times(val now: Int) : Event()
    class ChainLost : Event()
    class Ball(val ball: Snowball) : Event()
    class Fire : Event()
    /** Snow came down again. */
    class Drift(val x: Float, val y: Float) : Event()
    /** So much of the road is clear that the bus could go. */
    class Enough : Event()
    class Through(val part: Float, val left: Float, val whole: Boolean) : Event()
    class Lost(val part: Float) : Event()
}
class Snowball(var x: Float, var y: Float, var dx: Float, var dy: Float) { var r = .26f; var left = 2.6f; var roll = 0f }

/** One run: streets, one after another, with a truck that grows. Nothing here is drawn or heard: what happens is put into `events`. */
class Run(val seed: Int, private val gear: IntArray = IntArray(Gear.entries.size), val truck: Truck = Truck.PLOW) {
    private var rng = Random(seed)
    private val parts = IntArray(Part.entries.size)
    operator fun get(p: Part) = parts[p.ordinal]
    private fun g(x: Gear) = gear[x.ordinal]
    var number = 0; private set
    lateinit var street: Street; private set
    var phase = Phase.READY; private set
    var x = 0f; private set
    var y = 0f; private set
    /** Which way the truck looks, and which way it is to go (degrees, 0 is right, 90 is up). */
    var heading = 90f; private set
    var aim = 90f; private set
    var speed = 0f; private set
    var heap = 0f; private set
    var left = 0f; private set
    var whole = 0f; private set
    var time = 0f; private set
    private var chain = 0f; private var idle = 0f
    val times get() = min(Rules.MOST, 1 + (chain / Rules.LINK).toInt())
    private var fuel = 0f
    /** How full the turbo is (0 to 1), and how long it still runs. */
    val charge get() = min(1f, fuel / turboNeeds)
    var turbo = 0f; private set
    private var points = 0f
    val score get() = points.toInt()
    var found = 0; private set
    var enough = false; private set
    val balls = ArrayList<Snowball>(); private var ballIn = 0
    /** Seconds until the next fire; while it burns it is below 0. */
    var fire = 6f; private set
    val twins = ArrayList<Pair<Float, Float>>()
    private val trail = ArrayDeque<Triple<Float, Float, Float>>()
    val events = ArrayList<Event>()
    val lost get() = phase == Phase.LOST
    /** While an old line is read, that knew of no sky. */
    private var plain = false
    private var order = ArrayList<Int>(); private var again = false; private var now = 0

    // What the truck can do now.
    val blade get() = Rules.BLADE * (1 + .15f * this[Part.BLADE] + .03f * g(Gear.STEEL)) * if (turbo > 0f) 1.35f else 1f
    val top get() = Rules.SPEED * (1 + .10f * this[Part.WHEELS] + .03f * g(Gear.OIL)) * if (turbo > 0f) 1.45f else 1f
    private val strength get() = 2.0f * (1 + .40f * this[Part.ENGINE] + .10f * g(Gear.PISTON)) * if (turbo > 0f) 3f else 1f
    private val turboNeeds get() = Rules.TURBO * (1 - .15f * this[Part.TURBO])
    val goal get() = Rules.goal(number)
    /** What is special about the street, and about the one that is `at`. Thrown by itself for each, so that it is the same however one gets there; never the same twice in a row. */
    var sky = Sky.CLEAR; private set
    fun sky(at: Int): Sky = thrown(at).takeIf { it == Sky.CLEAR || it != thrown(at - 1) } ?: Sky.CLEAR
    private fun thrown(n: Int) = if (n < Rules.PLAIN) Sky.CLEAR else Random(seed * 53 + n).nextInt(10).let { if (it < 4) Sky.CLEAR else if (it < 6) Sky.STORM else if (it < 7) Sky.ICE else if (it < 9) Sky.RUSH else Sky.PARTY }
    /** The map as this sky makes it: not where the truck begins, and not at the upper end. */
    private fun under(m: List<String>, s: Sky): List<String> { if (s.many == 0) return m; val own = Random(seed * 59 + number); val end = m.last().indexOfLast(Streets::road); val all = m.map { it.toCharArray() }; val free = (1 until Rules.ROWS).flatMap { r -> m[r].indices.map { r to it } }.filter { (r, c) -> m[r][c] == '#' && (r < Rules.ROWS - 1 || c != end) }; free.shuffled(own).take(s.many).forEach { (r, c) -> all[r][c] = s.tile }; return all.map { String(it) } }
    private var drift = 0f

    init { truck.part?.let { parts[it.ordinal] = 1 }; next() }
    /** The next street: easy ones first, then any of them, mirrored now and then. */
    fun next() {
        number++; if (order.isEmpty()) { val n = Streets.all.size; order += if (number == 1) (0 until 3).toList() + (3 until 6).shuffled(rng) + (6 until n).shuffled(rng) else (3 until n).shuffled(rng) }
        // (Each street but the first has dice of its own, so that a run that is gone on with later finds the very same one.)
        now = order.removeAt(0); if (number > 1) rng = Random(seed * 31 + number); val m = Streets.all[now]; if (!plain) sky = sky(number) else sky = Sky.CLEAR; street = Street(under(if (number > 1 && rng.nextBoolean()) m.map { it.reversed() } else m, sky), Rules.depth(number), rng); val (sx, sy) = street.way.last(); x = sx; y = sy; heading = 90f; aim = 90f; speed = 0f; heap = 0f; whole = Rules.time(number, street.tiles) + 4f * this[Part.FLASK] + 1.5f * g(Gear.COCOA) + sky.more; left = whole; drift = 0f
        chain = 0f; idle = 0f; turbo = 0f; enough = false; balls.clear(); fire = 6f; trail.clear(); twins.clear(); street.melt(x, y, .62f, 9f); phase = Phase.READY
    }
    /** The way to go, in degrees. */
    fun steer(to: Float) { aim = to; if (phase == Phase.READY) phase = Phase.DRIVE }
    /** Sends the bus before the time is over. */
    fun send() { if (phase == Phase.DRIVE && enough) through() }
    private fun through() { phase = Phase.CLEARED; val all = street.part > .985f; points += left * 4 * number + if (all) 150f * number else 0f; found += sky.coins; events += Event.Through(street.part, left, all) }

    fun step() {
        if (phase != Phase.DRIVE) return
        val dt = Rules.STEP; time += dt; left -= dt; turbo = max(0f, turbo - dt)
        val under = street.at(x, y); val slip = under >= 0 && street.ice[under] && street.snow[under] < Rules.CLEAR && this[Part.CHAINS] == 0
        var d = (aim - heading) % 360f; if (d > 180) d -= 360; if (d < -180) d += 360; val turn = Rules.TURN * (if (slip) .28f else 1f) * dt; heading += d.coerceIn(-turn, turn)
        val slow = 1 / (1 + (heap / strength).let { it * it * .55f }); val want = top * slow * (if (slip) 1.25f else 1f) * (1 - .25f * min(1f, abs(d) / 120)); speed += (want - speed) * min(1f, dt * if (want < speed) 7f else 4.5f)
        val a = heading * RAD; val dx = cos(a); val dy = sin(a); x += dx * speed * dt; y += dy * speed * dt; hold()
        // The blade, then what is on the truck.
        var fresh = 0; val far = 3.2f * this[Part.BLOWER] + if (turbo > 0f) 3f else 0f; val (h, f) = street.push(x + dx * Rules.REACH, y + dy * Rules.REACH, dx, dy, blade, far); heap += (h - heap) * .25f; fresh += f; fresh += street.melt(x, y, .30f, 9f).second
        if (this[Part.SALT] > 0) fresh += street.melt(x, y, .55f + .22f * this[Part.SALT], .035f + .02f * this[Part.SALT]).second
        if (sky == Sky.STORM) snows(dt); fresh += follow(); fresh += roll(dt); fresh += burn(dt, dx, dy)
        meet(dx, dy); reckon(fresh, dt); if (fresh > 0 || heap > .5f) events += Event.Plowed(x + dx * Rules.REACH, y + dy * Rules.REACH, heap, fresh)
        if (!enough && street.part >= goal) { enough = true; events += Event.Enough() }
        if (street.part > .997f) { through(); return }
        if (left <= 0f) { left = 0f; if (enough || street.part >= goal) through() else { phase = Phase.LOST; events += Event.Lost(street.part) } }
    }
    /** In a storm a drift comes down on the road now and then, away from the truck: it can be cleared, and counts, once more. */
    private fun snows(dt: Float) {
        drift += dt; if (drift < Rules.DRIFT) return; drift = 0f
        repeat(8) { val px = rng.nextFloat() * Rules.WIDE; val py = rng.nextFloat() * Rules.TALL; val q = street.at(px, py); if (q >= 0 && street.road[q] && street.snow[q] < Rules.CLEAR && hypot(px - x, py - y) > 2f) { street.fall(px, py, Rules.DRIFT_WIDE, Rules.DRIFT_HIGH); events += Event.Drift(px, py); return } }
    }
    private fun reckon(fresh: Int, dt: Float) {
        if (fresh > 0) { val t = times; chain += dt; idle = 0f; points += fresh * .1f * times; if (times > t) events += Event.Times(times); fuel += if (turbo > 0f) 0f else fresh.toFloat(); ballIn += fresh } else { idle += dt; if (idle > Rules.CHAIN && chain > 0f) { if (times > 1) events += Event.ChainLost(); chain = 0f } }
        if (fuel >= turboNeeds) { fuel = 0f; turbo = Rules.TURBO_LONG + .9f * this[Part.TURBO]; events += Event.Turbo() }
        val b = this[Part.BALL]; if (b > 0 && ballIn > 620 - 130 * b) { ballIn = 0; val a = heading * RAD; val s = Snowball(x + cos(a) * .9f, y + sin(a) * .9f, cos(a) * 5f, sin(a) * 5f); balls += s; events += Event.Ball(s) }
    }
    /** Houses and trees do not give way, the edge of the street neither. */
    private fun hold() {
        val r = Rules.BODY; var bump = 0f; val x0 = x; val y0 = y; x = x.coerceIn(r, Rules.WIDE - r); y = y.coerceIn(r, Rules.TALL - r)
        for (t in street.things) { if (t.kind == 'H') { val h = Rules.TILE / 2 - .10f; val px = x.coerceIn(t.x - h, t.x + h); val py = y.coerceIn(t.y - h, t.y + h); val dx = x - px; val dy = y - py; val d = hypot(dx, dy); if (d < r) { if (d > .001f) { x = px + dx / d * r; y = py + dy / d * r } else { x += r; } ; bump = max(bump, r - d) } }
            else if (t.kind == 'T') { val dx = x - t.x; val dy = y - t.y; val d = hypot(dx, dy); if (d < r + t.r && d > .001f) { x = t.x + dx / d * (r + t.r); y = t.y + dy / d * (r + t.r); bump = max(bump, r + t.r - d) } } }
        val lost = hypot(x - x0, y - y0); if (lost > .001f) { val hard = lost / max(.001f, speed * Rules.STEP); if (hard > .55f && speed > 1.6f) events += Event.Bump(x, y, speed / Rules.SPEED); speed *= 1 - .5f * min(1f, hard) * .35f }
    }
    private fun meet(dx: Float, dy: Float) {
        val bx = x + dx * .45f; val by = y + dy * .45f
        for (t in street.things) { if (t.gone) continue; t.hit = max(0f, t.hit - Rules.STEP)
            if (t.kind == 'S' && (hypot(bx - t.x, by - t.y) < t.r + .42f || balls.any { hypot(it.x - t.x, it.y - t.y) < t.r + it.r })) { t.gone = true; val n = 3 + 3 * this[Part.HUNTER]; found += n; left = min(whole + 20f, left + 1f + 1.5f * this[Part.HUNTER]); points += 15f * times; events += Event.Smash(t.x, t.y, n) }
            if (t.kind == 'C') { val px = t.x - bx; val py = t.y - by; val d = hypot(px, py); val need = t.r + .40f; if (d < need && d > .001f) { val k = need - d; t.x = (t.x + px / d * k).coerceIn(.4f, Rules.WIDE - .4f); t.y = (t.y + py / d * k).coerceIn(.4f, Rules.TALL - .4f); t.turn += (px * dy - py * dx) * 40f * k; keep(t); street.melt(t.x, t.y, .40f, 9f); if (this[Part.CHAINS] == 0) speed *= .965f; if (t.hit <= 0f) events += Event.Honk(t); t.hit = 1.2f } } }
        for (c in street.coins) if (!c.gone && hypot(x - c.x, y - c.y) < .62f) { c.gone = true; found++; events += Event.Coin(c.x, c.y) }
    }
    /** A car that is pushed stays out of houses and trees. */
    private fun keep(c: Thing) { for (t in street.things) if (t.kind == 'H') { val h = Rules.TILE / 2 - .1f; val px = c.x.coerceIn(t.x - h, t.x + h); val py = c.y.coerceIn(t.y - h, t.y + h); val d = hypot(c.x - px, c.y - py); if (d < c.r && d > .001f) { c.x = px + (c.x - px) / d * c.r; c.y = py + (c.y - py) / d * c.r } } else if (t.kind == 'T') { val d = hypot(c.x - t.x, c.y - t.y); if (d < c.r + t.r && d > .001f) { c.x = t.x + (c.x - t.x) / d * (c.r + t.r); c.y = t.y + (c.y - t.y) / d * (c.r + t.r) } } }
    private fun follow(): Int {
        val n = this[Part.TWIN]; if (n == 0) return 0; trail.addFirst(Triple(x, y, heading)); while (trail.size > 40) trail.removeLast(); twins.clear(); var fresh = 0
        for (k in 0 until n) { val t = trail.getOrNull(12 + 10 * k) ?: trail.last(); val a = t.third * RAD; val s = if (k == 0) 1 else -1; val tx = t.first - sin(a) * s * (blade + .12f); val ty = t.second + cos(a) * s * (blade + .12f); twins += tx to ty; val (_, f) = street.push(tx + cos(a) * .2f, ty + sin(a) * .2f, cos(a), sin(a), .28f, 1f); fresh += f }
        return fresh
    }
    private fun roll(dt: Float): Int {
        var fresh = 0; val i = balls.iterator()
        while (i.hasNext()) { val b = i.next(); b.left -= dt; b.roll += dt; val nx = b.x + b.dx * dt; val ny = b.y + b.dy * dt
            fun wall(px: Float, py: Float) = street.at(px, py).let { it < 0 || street.solid[it] }
            if (wall(nx + b.r * kotlin.math.sign(b.dx), b.y)) b.dx = -b.dx else b.x = nx; if (wall(b.x, ny + b.r * kotlin.math.sign(b.dy))) b.dy = -b.dy else b.y = ny
            val (took, f) = street.melt(b.x, b.y, b.r + .08f, 9f); fresh += f; b.r = min(.85f, b.r + took * .0011f); if (b.left <= 0f) i.remove() }
        return fresh
    }
    private fun burn(dt: Float, dx: Float, dy: Float): Int {
        val n = this[Part.FLAME]; if (n == 0) return 0; fire -= dt; if (fire <= -.8f) fire = 8f - 1.5f * n; if (fire > 0f) return 0; if (fire > -dt * 1.01f) events += Event.Fire()
        var fresh = 0; for (k in 1..5) fresh += street.melt(x + dx * (.6f + k * .5f), y + dy * (.6f + k * .5f), .22f + k * .10f, .22f).second; return fresh
    }

    /** The run as it stands, as one line: what is left of it when the system closes the game. All of the snow is in it; what only lasts a moment (snowballs, fire, the small trucks' way) is not. */
    val line: String get() = (listOf(2, seed, truck.ordinal, number, phase.ordinal, now) + listOf(x, y, heading, aim, heap, left, whole, time, chain, fuel, turbo, points) + listOf(found, if (enough) 1 else 0, ballIn, if (again) 1 else 0, parts.joinToString(","), gear.joinToString(","), order.joinToString(","),
        street.things.joinToString("/") { "${it.x},${it.y},${it.turn},${if (it.gone) 1 else 0}" }, street.coins.joinToString("") { if (it.gone) "1" else "0" }, street.words, sky.ordinal)).joinToString(";")

    // ---- Between two streets
    fun offers(): List<Part> = Part.entries.filter { this[it] < it.most }.shuffled(rng).take(Rules.OFFERS)
    fun add(p: Part): Boolean { if (this[p] >= p.most) return false; parts[p.ordinal]++; return true }
    /** After a loss: so many seconds more on the same street. */
    fun revive(seconds: Float = 15f) { if (phase != Phase.LOST || again) return; again = true; left = seconds; phase = Phase.DRIVE }
    /** Straight to a certain street (for tests and pictures). */
    fun skip(to: Int) { while (number < to) { next() }; events.clear() }
    companion object {
        private const val RAD = 0.017453292f
        /** The run that wrote this line; null where the line makes no sense. A street that was being cleared waits for the first touch again. */
        fun read(line: String): Run? {
            // (Up to 0.3.6 there was no sky: such a line begins with 1 and lacks the last part.)
            val p = line.split(";"); if (!(p.size == 28 && p[0] == "1") && !(p.size == 29 && p[0] == "2")) return null
            fun numbers(l: List<String>): List<Int>? { return l.map { it.toIntOrNull()?.takeIf { v -> v >= 0 } ?: return null } }
            fun decimals(l: List<String>): List<Float>? { return l.map { it.toFloatOrNull()?.takeIf { v -> v.isFinite() } ?: return null } }
            fun list(s: String) = numbers(if (s.isEmpty()) emptyList() else s.split(","))
            val n = numbers(p.subList(1, 6)) ?: return null; val f = decimals(p.subList(6, 18)) ?: return null; val m = numbers(p.subList(18, 22)) ?: return null; val truck = Truck.entries.getOrNull(n[1]) ?: return null; val phase = Phase.entries.getOrNull(n[3]) ?: return null
            val had = list(p[22]) ?: return null; val gear = list(p[23]) ?: return null; val order = list(p[24]) ?: return null; if (had.size != Part.entries.size || Part.entries.any { had[it.ordinal] > it.most } || gear.size != Gear.entries.size || Gear.entries.any { gear[it.ordinal] > it.most }) return null
            if (n[2] !in 1..9999 || n[4] !in Streets.all.indices || order.any { it !in Streets.all.indices } || m[1] > 1 || m[3] > 1 || f[0] !in 0f..Rules.WIDE || f[1] !in 0f..Rules.TALL || f[5] < 0f || f[6] <= 0f || f.subList(4, 12).any { it < 0f } || (phase == Phase.READY || phase == Phase.DRIVE) && f[5] <= 0f) return null
            val r = Run(n[0], gear.toIntArray(), truck); if (n[2] > 1) { r.order.clear(); r.order += n[4]; r.number = n[2] - 1; r.plain = p[0] == "1"; r.next(); r.plain = false } else if (r.now != n[4]) return null
            if (p[0] == "2" && p[28] != "${r.sky.ordinal}") return null
            r.order.clear(); r.order += order; had.forEachIndexed { i, v -> r.parts[i] = v }
            val things = p[25].split("/"); if (things.size != r.street.things.size || p[26].length != r.street.coins.size) return null
            for ((i, t) in things.withIndex()) { val v = decimals(t.split(",")) ?: return null; if (v.size != 4) return null; r.street.things[i].let { it.x = v[0]; it.y = v[1]; it.turn = v[2]; it.gone = v[3] > .5f } }; for ((i, c) in p[26].withIndex()) r.street.coins[i].gone = c == '1'
            if (!r.street.read(p[27])) return null
            r.x = f[0]; r.y = f[1]; r.heading = f[2]; r.aim = f[3]; r.heap = f[4]; r.left = f[5]; r.whole = f[6]; r.time = f[7]; r.chain = f[8]; r.fuel = f[9]; r.turbo = f[10]; r.points = f[11]; r.found = m[0]; r.enough = m[1] == 1; r.ballIn = m[2]; r.again = m[3] == 1
            r.phase = if (phase == Phase.DRIVE) Phase.READY else phase; r.events.clear(); return r
        }
    }
}
