package com.jeiel85.nungil.core

import com.jeiel85.nungil.core.Rules.CELL
import com.jeiel85.nungil.core.Rules.COLS
import com.jeiel85.nungil.core.Rules.GH
import com.jeiel85.nungil.core.Rules.GW
import com.jeiel85.nungil.core.Rules.PER
import com.jeiel85.nungil.core.Rules.ROWS
import com.jeiel85.nungil.core.Rules.TILE
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Something that stands on the street: a house, a tree, a car, a snowman. x and y are its middle, y upwards. */
class Thing(val kind: Char, var x: Float, var y: Float, val r: Float, val look: Int) { var gone = false; var turn = 0f; var hit = 0f }

/** One street: what is where, and how high the snow lies on each small cell. */
class Street(val map: List<String>, depth: Float, rng: Random) {
    val snow = FloatArray(GW * GH)
    val road = BooleanArray(GW * GH); val solid = BooleanArray(GW * GH); val water = BooleanArray(GW * GH); val ice = BooleanArray(GW * GH)
    /** Whether a cell has ever been clear: it counts once. */
    val seen = BooleanArray(GW * GH)
    val things = ArrayList<Thing>(); val coins = ArrayList<Thing>()
    val tiles = map.sumOf { it.count(Streets::road) }
    val cells: Int
    /** How many cells of the road are clear now. */
    var clear = 0; private set
    val part get() = clear.toFloat() / cells

    init {
        for (r in 0 until ROWS) for (c in 0 until COLS) { val k = map[r][c]; val x = (c + .5f) * TILE; val y = (ROWS - r - .5f) * TILE
            when (k) { 'H' -> things += Thing(k, x, y, TILE * .44f, rng.nextInt(6)); 'T' -> things += Thing(k, x, y, .34f, rng.nextInt(3)); 'C' -> things += Thing(k, x + (rng.nextFloat() - .5f) * .5f, y + (rng.nextFloat() - .5f) * .4f, .46f, rng.nextInt(3)).also { it.turn = rng.nextInt(4) * 90f + rng.nextInt(-14, 15) }; 'S' -> things += Thing(k, x, y, .36f, rng.nextInt(2)) }
            for (j in 0 until PER) for (i in 0 until PER) { val q = ((ROWS - 1 - r) * PER + j) * GW + c * PER + i; road[q] = Streets.road(k); water[q] = k == 'O'; ice[q] = k == 'I'
                solid[q] = k == 'H' && i in 1 until PER - 1 && j in 1 until PER - 1 || k == 'T' && hypot(i - PER / 2f + .5f, j - PER / 2f + .5f) < 2.6f } }
        // Snow lies in soft waves; not in water nor under houses.
        val wave = FloatArray(12 * 20) { rng.nextFloat() }
        for (y in 0 until GH) for (x in 0 until GW) { val q = y * GW + x; if (solid[q] || water[q]) continue; val u = x / 8f; val v = y / 8f; val i = u.toInt(); val j = v.toInt(); val f = (u - i).let { it * it * (3 - 2 * it) }; val g = (v - j).let { it * it * (3 - 2 * it) }
            fun w(a: Int, b: Int) = wave[(b % 20) * 12 + a % 12]
            snow[q] = depth * (.72f + .5f * ((w(i, j) * (1 - f) + w(i + 1, j) * f) * (1 - g) + (w(i, j + 1) * (1 - f) + w(i + 1, j + 1) * f) * g)) + rng.nextFloat() * .06f }
        cells = road.count { it }
        val free = (0 until GW * GH).filter { road[it] && it % GW % PER in 3..10 && it / GW % PER in 3..10 }; repeat(Rules.COINS) { val q = free.random(rng); coins += Thing('o', (q % GW + .5f) * CELL, (q / GW + .5f) * CELL, .2f, 0) }
    }
    fun at(x: Float, y: Float): Int { val i = (x / CELL).toInt(); val j = (y / CELL).toInt(); return if (x < 0 || y < 0 || i >= GW || j >= GH) -1 else j * GW + i }
    /** Puts another height on a cell, and keeps count of what is clear. Gives back 1 if the cell is clear for the first time. */
    fun set(q: Int, h: Float): Int {
        val was = snow[q] < Rules.CLEAR; snow[q] = h; if (!road[q]) return 0; val now = h < Rules.CLEAR
        if (now && !was) clear++ else if (!now && was) clear--
        if (now && !seen[q]) { seen[q] = true; return 1 }; return 0
    }
    /** Takes snow away around a place (fire, salt, a ball): all of it (`by` large) or a little. Gives back what it was and how many cells became clear for the first time. */
    fun melt(x: Float, y: Float, r: Float, by: Float): Pair<Float, Int> {
        var took = 0f; var fresh = 0; val i0 = max(0, ((x - r) / CELL).toInt()); val i1 = min(GW - 1, ((x + r) / CELL).toInt()); val j0 = max(0, ((y - r) / CELL).toInt()); val j1 = min(GH - 1, ((y + r) / CELL).toInt())
        for (j in j0..j1) for (i in i0..i1) { val q = j * GW + i; if (snow[q] <= 0f) continue; if (hypot((i + .5f) * CELL - x, (j + .5f) * CELL - y) > r) continue; val h = max(0f, snow[q] - by); took += snow[q] - h; fresh += set(q, h) }
        return took to fresh
    }
    /** Snow comes down on the road around a place, less towards the edge. Where it lies thick enough it can be cleared, and counts, once more. */
    fun fall(x: Float, y: Float, r: Float, by: Float) {
        for (j in max(0, ((y - r) / CELL).toInt())..min(GH - 1, ((y + r) / CELL).toInt())) for (i in max(0, ((x - r) / CELL).toInt())..min(GW - 1, ((x + r) / CELL).toInt())) { val q = j * GW + i; val d = hypot((i + .5f) * CELL - x, (j + .5f) * CELL - y); if (!road[q] || solid[q] || d > r) continue; set(q, snow[q] + by * (1 - .5f * (d / r) * (d / r))); if (snow[q] >= Rules.CLEAR) seen[q] = false }
    }
    /**
     * A blade at (x, y), `half` to each side, moving along (dx, dy): what lies under it goes to the front and to the sides, `far` cells further out than it has to.
     * Snow that comes onto water or over the edge is gone. Gives back how high the heap in front is, and how many cells became clear for the first time.
     */
    fun push(x: Float, y: Float, dx: Float, dy: Float, half: Float, far: Float): Pair<Float, Int> {
        var heap = 0f; var fresh = 0; val nx = -dy; val ny = dx; val n = (half * 2 / CELL * 1.6f).toInt()
        // From the middle outwards on both sides, so that what is thrown aside is not thrown twice.
        for (back in 3 downTo -1) for (k in 0..n) { val s = if (k % 2 == 0) k / 2 else -(k + 1) / 2; val o = s * 2f / n * half; val bx = x + nx * o - dx * back * CELL * .7f; val by = y + ny * o - dy * back * CELL * .7f; val q = at(bx, by); if (q < 0 || snow[q] <= .02f) continue
            val h = snow[q]; fresh += set(q, 0f); val out = o / half
            // A part goes on ahead, the more the nearer the middle; the rest leaves at the ends.
            val ahead = h * (1 - .62f * kotlin.math.abs(out)); lay(q, bx + dx * CELL * (2.2f + back), by + dy * CELL * (2.2f + back), ahead * .5f); lay(q, bx + dx * CELL * (3.4f + back) + nx * CELL * 1.4f * kotlin.math.sign(out), by + dy * CELL * (3.4f + back) + ny * CELL * 1.4f * kotlin.math.sign(out), ahead * .5f)
            val side = if (out == 0f) 1f else kotlin.math.sign(out); val away = half - kotlin.math.abs(o) + CELL * (1.8f + far + (q * 31 % 5) * (.5f + far * .25f)); lay(q, bx + nx * side * away + dx * CELL, by + ny * side * away + dy * CELL, h - ahead)
        }
        for (k in 0 until 9) { val o = (k / 8f * 2 - 1) * half; for (f in 1..4) { val q = at(x + nx * o + dx * CELL * f * 1.1f, y + ny * o + dy * CELL * f * 1.1f); if (q >= 0) heap += snow[q] } }
        slump(x + dx * .3f, y + dy * .3f, half + .7f); return heap / 36 to fresh
    }
    /** Lets snow down on a place; where it cannot lie it is laid beside, or is gone. (Snow from a yard stays there: a wide blade is not to spoil the road.) */
    private fun lay(from: Int, x: Float, y: Float, h: Float) { val q = at(x, y); if (q < 0 || water[q]) return; if (road[q] && !road[from]) { set(from, snow[from] + h); return }; if (solid[q]) { for (d in NEAR) { val p = q + d; if (p in snow.indices && !solid[p]) { set(p, snow[p] + h); return } }; return }; set(q, snow[q] + h) }
    /** Heaps that are too steep run apart. */
    private fun slump(x: Float, y: Float, r: Float) {
        val i0 = max(1, ((x - r) / CELL).toInt()); val i1 = min(GW - 2, ((x + r) / CELL).toInt()); val j0 = max(1, ((y - r) / CELL).toInt()); val j1 = min(GH - 2, ((y + r) / CELL).toInt())
        for (j in j0..j1) for (i in i0..i1) { val q = j * GW + i; val h = snow[q]; if (h < STEEP) continue; for (d in SIDES) { val p = q + d; if (solid[p]) continue; val more = snow[q] - snow[p] - STEEP; if (more > 0f) { val m = more * .22f; set(q, snow[q] - m); if (!water[p]) set(p, snow[p] + m) } } }
    }
    fun copy(): FloatArray = snow.copyOf()
    /** How the snow lies now, and which cells have been clear before: two signs for each cell. (Finely up to a height of 4, where it matters whether a cell is clear; heaps in the yards, which grow much higher, only roughly.) */
    val words: String get() { val s = StringBuilder(snow.size * 2); for (q in snow.indices) { val h = snow[q]; val v = (if (h < Rules.CLEAR) floor(h * 256) else if (h < 4f) ceil(h * 256) else 1024 + ceil((h - 4f) * 32)).toInt().coerceIn(0, 2047) + if (seen[q]) 2048 else 0; s.append(SIGNS[v shr 6]).append(SIGNS[v and 63]) }; return s.toString() }
    /** Lets the snow lie as it was written down. False where that makes no sense. */
    fun read(words: String): Boolean {
        if (words.length != snow.size * 2 || words.any { it !in SIGNS }) return false
        for (q in snow.indices) { val v = SIGNS.indexOf(words[q * 2]) * 64 + SIGNS.indexOf(words[q * 2 + 1]); snow[q] = (v and 2047).let { if (it <= 1024) it / 256f else 4f + (it - 1024) / 32f }; seen[q] = v >= 2048 }; clear = snow.indices.count { road[it] && snow[it] < Rules.CLEAR }; return true
    }
    /** The way of the bus: from the first road at the top to the last at the bottom, tile by tile. */
    val way: List<Pair<Float, Float>> by lazy {
        val from = map[0].indexOfFirst(Streets::road); val to = map[ROWS - 1].indexOfLast(Streets::road); val came = HashMap<Int, Int>(); val open = ArrayDeque(listOf(from)); came[from] = -1; val end = (ROWS - 1) * COLS + to
        while (open.isNotEmpty()) { val q = open.removeFirst(); if (q == end) break; for ((dc, dr) in listOf(0 to 1, 1 to 0, -1 to 0, 0 to -1)) { val c = q % COLS + dc; val r = q / COLS + dr; if (c !in 0 until COLS || r !in 0 until ROWS || !Streets.road(map[r][c])) continue; val p = r * COLS + c; if (p !in came) { came[p] = q; open += p } } }
        generateSequence(end) { came[it]?.takeIf { p -> p >= 0 } }.toList().reversed().map { (it % COLS + .5f) * TILE to (ROWS - it / COLS - .5f) * TILE }
    }
    companion object { private const val SIGNS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz-_"; private const val STEEP = .85f; private val SIDES = intArrayOf(1, -1, GW, -GW); private val NEAR = intArrayOf(1, -1, GW, -GW, 2, -2, 2 * GW, -2 * GW) }
}
