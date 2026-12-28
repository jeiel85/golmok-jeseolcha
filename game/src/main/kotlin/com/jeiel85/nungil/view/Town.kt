package com.jeiel85.nungil.view

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Disposable
import com.jeiel85.nungil.core.Event
import com.jeiel85.nungil.core.Part
import com.jeiel85.nungil.core.Phase
import com.jeiel85.nungil.core.Rules
import com.jeiel85.nungil.core.Run
import com.jeiel85.nungil.core.Sky
import com.jeiel85.nungil.core.Thing
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The street as it is seen, heard and felt: the snow, the truck, what stands about, the clock, and the bus that comes through at the end. */
class Town(private val kit: Kit, private val ui: Ui, private val feel: Feel, val run: Run) : Disposable {
    private val bits = Bits(kit); private val dice = Random(6)
    private val shader = ShaderProgram(Gdx.files.internal("shader/snow.vert"), Gdx.files.internal("shader/snow.frag")).also { check(it.isCompiled) { it.log } }
    private val cells = Pixmap(Rules.GW, Rules.GH, Pixmap.Format.RGBA8888); private val field = Texture(cells).also { it.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear) }
    /** How high the snow was in each place when it was last written into the picture: only what has changed since is written again. */
    private val sent = ByteArray(Rules.GW * Rules.GH); private var stale = true
    var time = 0f; private set
    private var over = 0f; private var shake = 0f; private var stop = 0f; private var heat = 0f; private var intro = 0f
    // Where the street is on the screen, and how large a unit of it is.
    private var ox = 0f; private var oy = 0f; private var k = 1f
    private fun sx(x: Float) = ox + x * k
    private fun sy(y: Float) = oy + y * k
    /** The thumb: where it began, and where it is. The way from one to the other is where the truck goes. */
    private var ax = 0f; private var ay = 0f; private var held = false; private var tx = 0f; private var ty = 0f
    private var shownPart = 0f; private var shownScore = 0f; private var timesPop = 0f; private var clockPop = 0f; private var sign = ""; private var signFor = 0f; private var signColor = Ink.RED
    private val tracks = ArrayList<FloatArray>(); private var lastX = 0f; private var lastY = 0f
    /** How far the bus is on its way (in units), and how long all of it has been over. */
    private var bus = -1f; var done = 0f; private set
    var taught = true
    private val coins = ArrayList<FloatArray>()

    init { meet() }
    /** A new street. */
    fun meet() { bus = -1f; done = 0f; tracks.clear(); intro = 0f; heat = 0f; shownPart = 0f; lastX = run.x; lastY = run.y; held = false; signFor = 0f; coins.clear(); fill() }
    fun again() { done = 0f }
    private fun fill() { val s = run.street; for (y in 0 until Rules.GH) for (x in 0 until Rules.GW) { val q = y * Rules.GW + x; val b = q * 4; val p = cells.pixels; sent[q] = high(s.snow[q]); p.put(b, sent[q]); p.put(b + 1, if (s.road[q]) -1 else 0); p.put(b + 2, if (s.ice[q]) -1 else 0); p.put(b + 3, if (s.water[q]) -1 else 0) }; stale = true }
    private fun high(h: Float) = (min(1f, h / 3.2f) * 255).toInt().toByte()

    // ---- The thumb
    fun point(x: Float, y: Float) { ax = x; ay = y; tx = x; ty = y; held = true }
    fun drag(x: Float, y: Float) {
        if (!held) return; tx = x; ty = y; val dx = x - ax; val dy = y - ay; val d = hypot(dx, dy); if (d > .28f) run.steer(MathUtils.atan2(dy, dx) * MathUtils.radiansToDegrees)
        // (Where it began follows, so that a small move back is enough to turn.)
        if (d > 1.1f) { ax = x - dx / d * 1.1f; ay = y - dy / d * 1.1f }
    }
    fun forget() { held = false }

    fun step(dt: Float) {
        lay(); time += dt; intro = min(1f, intro + dt * 1.8f); if (stop > 0f) { stop -= dt; return }
        bits.step(dt); shake = max(0f, shake - dt * (1f + shake * 3f)); signFor = max(0f, signFor - dt); timesPop = max(0f, timesPop - dt * 3.5f); clockPop = max(0f, clockPop - dt * 3f); heat += ((if (run.turbo > 0f) 1f else 0f) - heat) * min(1f, dt * 6f)
        val second = run.left.toInt(); over += dt; var n = 0; while (over >= Rules.STEP && n < 5) { over -= Rules.STEP; n++; run.step(); for (e in run.events) show(e); run.events.clear() }; if (n == 5) over = 0f
        if (run.phase == Phase.DRIVE && run.left < 6f && run.left.toInt() < second) { clockPop = 1f; feel.sound("tick", .8f, 1.3f - run.left * .05f) }
        shownPart += (run.street.part - shownPart) * min(1f, dt * 10f); shownScore += (run.score - shownScore) * min(1f, dt * 8f)
        val going = run.phase == Phase.DRIVE; val fast = run.speed / Rules.SPEED; feel.hum("engine", if (going || run.phase == Phase.READY) .16f + .10f * fast else 0f, .75f + .35f * fast + .3f * heat); feel.hum("scrape", if (going) min(.5f, fast * (.10f + .16f * run.heap)) else 0f, .85f + .25f * fast)
        if (hypot(run.x - lastX, run.y - lastY) > .16f) { tracks += floatArrayOf(run.x, run.y, MathUtils.atan2(run.y - lastY, run.x - lastX) * MathUtils.radiansToDegrees, time); lastX = run.x; lastY = run.y; if (tracks.size > 260) tracks.removeAt(0) }
        coins.removeAll { c -> c[4] += dt * 1.7f; c[4] >= 1f }
        if (run.phase == Phase.CLEARED) { if (bus < 0f) bus = 0f else bus += dt * (3f + min(6f, bus * .9f)); if (bus > long + 4f) done += dt } else if (run.phase == Phase.LOST) done += dt
    }
    private val long get() = run.street.way.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }.sum()
    private fun say(t: String, color: Color, long: Float = 1.2f) { sign = t; signFor = long; signColor = color }

    /** Whoever else wants to know what happens (the goals). */
    var seen: (Event) -> Unit = {}
    private fun show(e: Event) {
        seen(e)
        when (e) {
            is Event.Drift -> { bits.dust(sx(e.x), sy(e.y), 6, 1.6f, Ink.PAPER, 1.6f); feel.sound("smash", .18f, 1.5f) }
            is Event.Plowed -> { val a = run.heading; val dx = MathUtils.cosDeg(a); val dy = MathUtils.sinDeg(a); val v = run.speed * k; val n = (e.heap * 1.3f + heat * 2f + dice.nextFloat()).toInt().coerceAtMost(4)
                repeat(n) { val s = if (dice.nextBoolean()) 1 else -1; val o = (.45f + dice.nextFloat() * .55f) * run.blade * s; bits.snow(sx(e.x - dy * o), sy(e.y + dx * o), dx * v * .75f - dy * s * v * (.35f + heat * .5f), dy * v * .75f + dx * s * v * (.35f + heat * .5f), .9f, (.13f + .05f * min(2f, e.heap)) * k) } }
            is Event.Smash -> { val x = sx(e.x); val y = sy(e.y); bits.splinters(x, y, 26, 8f, Ink.PAPER, 1.8f); bits.dust(x, y, 8, 3f, Ink.PAPER, 2f); stop = .05f; shake = max(shake, .5f); feel.sound("smash"); feel.knock(60, 1f); bits.word("쾅!", x, y + .9f, 1f, Ink.RED, .8f); repeat(e.coins) { fly(e.x, e.y, it * .06f) } }
            is Event.Honk -> { feel.sound("honk", .8f, .9f + dice.nextFloat() * .3f); feel.knock(40, .7f); shake = max(shake, .22f); bits.word("빵!", sx(e.thing.x), sy(e.thing.y) + .8f, .7f, Ink.GOLD, .7f) }
            is Event.Bump -> { feel.sound("bump", min(1f, .4f + e.hard * .5f)); feel.knock(35, .8f); shake = max(shake, .28f * e.hard) }
            is Event.Coin -> { feel.sound("coin"); feel.knock(12, .4f); fly(e.x, e.y, 0f) }
            is Event.Turbo -> { feel.sound("turbo"); feel.knock(120, 1f); shake = max(shake, .5f); say("부릉! 터보", Ink.RED, 1f) }
            is Event.Times -> { timesPop = 1f; feel.sound("times", .8f, .84f + .12f * e.now); feel.knock(18, .5f) }
            is Event.ChainLost -> Unit
            is Event.Ball -> { feel.sound("ball"); feel.knock(25, .5f) }
            is Event.Fire -> { feel.sound("fire"); feel.knock(50, .5f) }
            is Event.Enough -> { feel.sound("enough"); feel.knock(60, .7f); say("버스가 나갈 수 있어요", Ink.GREEN, 1.6f) }
            is Event.Through -> { feel.sound("bus"); feel.knock(90, .8f); say(if (e.whole) "한 톨도 안 남았어요!" else "버스 나갑니다!", if (e.whole) Ink.GOLD else Ink.RED, 2.2f); bits.strips(ui.w / 2, sy(Rules.TALL * .45f), if (e.whole) 70 else 40, 4.4f, 14f) }
            is Event.Lost -> { feel.sound("lost"); feel.knock(150, .8f) }
        }
    }
    private fun fly(x: Float, y: Float, late: Float) { coins += floatArrayOf(sx(x), sy(y), dice.nextFloat() * 2 - 1, 0f, -late) }

    private fun lay() { val head = 3.15f; val foot = 2.45f; k = min(ui.w / Rules.WIDE, (ui.high - ui.low - head - foot) / Rules.TALL); ox = (ui.w - Rules.WIDE * k) / 2; oy = ui.low + foot + (ui.high - ui.low - head - foot - Rules.TALL * k) / 2 }

    // ---- What is seen
    fun draw() {
        lay(); val j = shake * shake * .45f; ox += sin(time * 71f) * j; oy += sin(time * 93f) * j
        ground(); marks(); hidden(); things(); flames(); bits.draw(); if (run.sky == Sky.STORM) storm(); head(); foot(); for (c in coins) if (c[4] > 0f) { val t = c[4] * c[4]; val x = MathUtils.lerp(c[0], ui.w - 1.2f, t) + c[2] * sin(t * MathUtils.PI) * 1.4f; val y = MathUtils.lerp(c[1], ui.high - 2.3f, t); kit.draw(kit.picture("coin"), x, y, .6f, .6f, t * 360) }
        bits.words(ui.px); if (signFor > 0f) sign(); if (!taught && signFor <= 0f && run.sky == Sky.CLEAR) teach(); news()
    }
    private fun ground() {
        if (kit.grain >= 1f) { snow(); return }
        kit.batch.flush(); val p = kit.aside { snow() }; kit.batch.setColor(Color.WHITE); kit.batch.draw(p, 0f, 0f, ui.w, ui.h, 0f, 0f, 1f, 1f)
    }
    private fun snow() {
        val s = run.street; val p = cells.pixels; for (q in s.snow.indices) { val h = high(s.snow[q]); if (h != sent[q]) { sent[q] = h; p.put(q * 4, h); stale = true } }; if (stale) { stale = false; field.draw(cells, 0, 0) }
        val b = kit.batch; b.flush()
        // (Asked for first: that a picture is to go on without end is said to whichever place is in use, and would push another out of it.)
        val grass = kit.tile("grass"); val ground = kit.tile("ground"); val noise = kit.tile("noise"); ground.bind(1); field.bind(2); noise.bind(3); Gdx.gl.glActiveTexture(GL20.GL_TEXTURE0)
        b.shader = shader; shader.setUniformi("u_road", 1); shader.setUniformi("u_field", 2); shader.setUniformi("u_noise", 3)
        b.setColor(Color.WHITE); val u0 = -ox / k; val v0 = -oy / k; b.draw(grass, 0f, 0f, ui.w, ui.h, u0, v0, u0 + ui.w / k, v0 + ui.h / k); b.flush(); b.shader = null
    }
    /** Two thin lines where the wheels went. */
    private fun marks() { for (t in tracks) { val a = max(0f, 1 - (time - t[3]) / 9f) * .28f; if (a <= 0f) continue; val q = run.street.at(t[0], t[1]); if (q < 0 || run.street.snow[q] > .15f) continue; val nx = -MathUtils.sinDeg(t[2]) * .19f; val ny = MathUtils.cosDeg(t[2]) * .19f; for (s in intArrayOf(-1, 1)) kit.draw(kit.dot, sx(t[0] + nx * s), sy(t[1] + ny * s), .13f * k, .06f * k, t[2], if (run.street.road[q]) Ink.NIGHT else Ink.CARD, a) } }
    private fun hidden() { for (c in run.street.coins) if (!c.gone) { val q = run.street.at(c.x, c.y); val deep = if (q < 0) 0f else run.street.snow[q]; if (deep < .5f) kit.draw(kit.picture("coin"), sx(c.x), sy(c.y) + sin(time * 4f + c.x) * .04f, .55f * k, .55f * k, 0f, Color.WHITE, 1f) else kit.draw(kit.soft, sx(c.x), sy(c.y), .7f * k, .7f * k, 0f, Ink.GOLD, .30f + .2f * sin(time * 3f + c.y)) } }

    private fun flat(name: String, x: Float, y: Float, size: Float, turn: Float, up: Float = .07f) { val p = kit.picture(name); val z = size * k / max(p.regionWidth, p.regionHeight); val w = p.regionWidth * z; val h = p.regionHeight * z; kit.draw(p, sx(x) + up * k, sy(y) - up * 1.25f * k, w, h, turn, Ink.NIGHT, .38f); kit.draw(p, sx(x), sy(y), w, h, turn) }
    /** Something upright: its foot stands at (x, y), its shadow lies to the lower right. */
    private fun upright(name: String, x: Float, y: Float, wide: Float, sway: Float = 0f) { val p = kit.picture(name); val w = wide * k; val h = w * p.regionHeight / p.regionWidth; kit.draw(p, sx(x) + .10f * k, sy(y) + h / 2 - .10f * k, w, h, sway, Ink.NIGHT, .30f); kit.draw(p, sx(x), sy(y) + h / 2, w, h, sway) }
    private fun things() {
        // From the top of the street to its foot, so that what stands nearer covers what is behind it.
        val all = ArrayList<Pair<Float, () -> Unit>>(); for (t in run.street.things) if (!t.gone) all += (t.y - if (t.kind == 'H') .6f else .25f) to { thing(t) }
        all += run.y to { truck() }; for (b in run.balls) all += b.y to { kit.draw(kit.soft, sx(b.x) + .1f * k, sy(b.y) - .12f * k, b.r * 2.6f * k, b.r * 2.6f * k, 0f, Ink.NIGHT, .5f); kit.draw(kit.picture("part7"), sx(b.x), sy(b.y), b.r * 2.3f * k, b.r * 2.3f * k, -b.roll * 420f) }
        for ((n, t) in run.twins.withIndex()) all += t.second to { flat("pup", t.first, t.second, .74f, run.heading - 90f + sin(time * 9f + n) * 4f) }
        if (bus >= 0f) busAt(bus)?.let { (x, y, a) -> all += y to { flat("bus", x, y, 1.9f, a - 90f + sin(time * 16f) * 1.6f, .10f) } }
        for ((_, d) in all.sortedByDescending { it.first }) d()
    }
    private fun thing(t: Thing) { val b = Rules.TILE; val pop = Interpolation.swingOut.apply(min(1f, max(0f, intro * 1.7f - (t.x + Rules.TALL - t.y) * .026f)))
        when (t.kind) { 'H' -> upright("house${t.look}", t.x, t.y - b * .46f, b * 1.10f * pop); 'T' -> upright("tree${t.look}", t.x, t.y - .42f, b * (if (t.look == 2) .74f else .92f) * pop, sin(time * 1.3f + t.x) * 1.2f); 'S' -> upright("man${t.look}", t.x, t.y - .42f, .92f * pop); 'C' -> flat("car${t.look}", t.x, t.y, 1.12f * max(.01f, pop), t.turn + if (t.hit > .9f) sin(time * 60f) * 5f else 0f) } }
    private fun truck() {
        val a = run.heading - 90f; val dx = MathUtils.cosDeg(run.heading); val dy = MathUtils.sinDeg(run.heading); val jolt = if (run.phase == Phase.DRIVE) sin(time * 47f) * .012f * (1 + heat * 2) else 0f
        if (heat > .05f) for (i in 0..2) { val f = .5f + i * .22f + dice.nextFloat() * .1f; kit.draw(kit.puff[dice.nextInt(4)], sx(run.x - dx * f), sy(run.y - dy * f), (.42f - i * .1f) * k, (.42f - i * .1f) * k, dice.nextFloat() * 360, if (i == 0) Ink.GOLD else Ink.RED, heat * .9f) }
        flat("truck${run.truck.ordinal}", run.x + jolt, run.y, 1.22f, a, .09f)
        val p = kit.picture("blade"); val w = run.blade * 2.12f * k; val h = w * p.regionHeight / p.regionWidth; val bx = sx(run.x + dx * Rules.REACH * 1.08f); val by = sy(run.y + dy * Rules.REACH * 1.08f); kit.draw(p, bx + .06f * k, by - .08f * k, w, h, a, Ink.NIGHT, .35f); kit.draw(p, bx, by, w, h, a)
    }
    private fun flames() { if (run[Part.FLAME] == 0 || run.fire > 0f || run.phase != Phase.DRIVE) return; val dx = MathUtils.cosDeg(run.heading); val dy = MathUtils.sinDeg(run.heading); for (i in 0..13) { val f = .8f + i * .19f; val z = (.3f + i * .06f) * k; val o = (dice.nextFloat() - .5f) * i * .07f; kit.draw(kit.puff[dice.nextInt(4)], sx(run.x + dx * f - dy * o), sy(run.y + dy * f + dx * o), z, z, dice.nextFloat() * 360, if (dice.nextInt(3) == 0) Ink.PAPER else if (dice.nextBoolean()) Ink.GOLD else Ink.RED, .9f) } }
    private fun busAt(far: Float): Triple<Float, Float, Float>? {
        val w = run.street.way; val first = w.first().first to w.first().second + 2f; val last = w.last().first to w.last().second - 3f; val all = listOf(first) + w + last; var d = far
        fun at(x: Float): Pair<Float, Float>? { var r = x; for (i in 0 until all.size - 1) { val (x0, y0) = all[i]; val (x1, y1) = all[i + 1]; val l = hypot(x1 - x0, y1 - y0); if (r <= l) return x0 + (x1 - x0) * r / l to y0 + (y1 - y0) * r / l; r -= l }; return null }
        // (Its middle lies between a place ahead and one behind: so it swings round the corners.)
        val a = at(max(0f, d - .55f)) ?: return null; val b = at(d + .55f) ?: last; d = MathUtils.atan2(b.second - a.second, b.first - a.first) * MathUtils.radiansToDegrees; return Triple((a.first + b.first) / 2, (a.second + b.second) / 2, d)
    }

    private fun head() {
        val top = ui.high; val y = top - 1.05f; kit.draw(kit.picture("band"), ui.w / 2, ui.h - (ui.h - top + 2.85f) / 2 + .06f, ui.w + .6f, ui.h - top + 2.85f, 0f, Ink.NIGHT)
        // The clock: how much time is left, and when it is short, red.
        val part = (run.left / run.whole).coerceIn(0f, 1f); val short = run.left < 6f && run.phase == Phase.DRIVE; val x = 1.75f; val w = ui.w - x - 2.1f; ui.fit("clock", .95f, y + .02f, 1.05f * (1 + clockPop * .2f), 1.05f * (1 + clockPop * .2f), turn = clockPop * 10f)
        kit.box(x, y - .23f, w, .46f, Ink.DARK); kit.box(x, y - .23f, w * part, .46f, if (short) Ink.RED else Ink.GOLD); ui.title(tenths(run.left), x + w / 2, y, .46f, Ink.PAPER, shade = Ink.NIGHT)
        // How much is clear, and how much has to be.
        val y2 = top - 2.15f; val done = run.enough || run.phase == Phase.CLEARED; ui.title("${(shownPart * 100 + .02f).toInt()}%", .42f, y2, .66f, if (done) Ink.GOLD else Ink.PAPER, Align.left); kit.box(x + .25f, y2 - .16f, w - .25f, .32f, Ink.DARK); kit.box(x + .25f, y2 - .16f, (w - .25f) * shownPart, .32f, if (done) MINT else Ink.PAPER)
        val gx = x + .25f + (w - .25f) * run.goal; kit.box(gx - .05f, y2 - .30f, .10f, .60f, Ink.RED); if (!done) ui.words("${(run.goal * 100 + .5f).toInt()}%", gx, y2 + .52f, .28f, Ink.PAPER)
        ui.fit("coin", ui.w - 1.55f, y2, .52f, .52f); ui.title("${run.found}", ui.w - 1.2f, y2, .42f, Ink.GOLD, Align.left)
    }
    private fun foot() {
        val low = ui.low; val h = low + 2.0f; kit.draw(kit.picture("band"), ui.w / 2, h / 2 - .1f, ui.w + .6f, h, 180f, Ink.NIGHT); val y = low + 1.12f
        ui.title(commas((shownScore + .5f).toInt()), .5f, y + .12f, .74f, Ink.PAPER, Align.left, within = 3.2f); ui.words("${run.number}번째 골목", .5f, y - .62f, .34f, Ink.SHADE, Align.left)
        val t = run.times; if (t > 1) ui.title("×$t", 4.45f, y, .82f * (1 + timesPop * .45f), Ink.GOLD, shade = Ink.RED)
        // The turbo fills as snow is cleared; while it burns it runs down.
        val x = 5.4f; val w = ui.w - x - .5f; val full = if (run.turbo > 0f) (run.turbo / (Rules.TURBO_LONG + .9f * run[Part.TURBO])).coerceAtMost(1f) else run.charge; kit.box(x, y - .24f, w, .48f, Ink.DARK); kit.box(x, y - .24f, w * full, .48f, if (run.turbo > 0f) Ink.RED else Ink.BLUE); ui.words("터보", x + w / 2, y, .34f, Ink.PAPER)
        for ((n, p) in Part.entries.filter { run[it] > 0 }.withIndex()) if (n < 9) ui.fit("part${p.ordinal}", x + .2f + n * .46f, y - .62f, .42f, .42f)
    }
    /** Said at the upper edge, so that it does not lie over the street that is being driven through; only the last word, when the bus goes, stands in the middle. */
    private fun sign() { val last = run.phase == Phase.CLEARED; val big = if (last) 1f else .72f; val y = if (last) sy(Rules.TALL * .60f) else sy(Rules.TALL) - .55f; val a = min(1f, signFor * 5f); val z = big * Interpolation.swingOut.apply(min(1f, (1.4f - min(1.4f, signFor)) * 5f + .4f)); kit.draw(kit.picture("bar"), ui.w / 2 + .08f, y - .14f, 8.2f * z, 1.6f * z, 0f, Ink.NIGHT, .5f * a); kit.draw(kit.picture("bar"), ui.w / 2, y, 8.2f * z, 1.6f * z, 0f, signColor, a); ui.title(sign, ui.w / 2, y, .72f * z, if (signColor === Ink.GOLD) Ink.NIGHT else Ink.PAPER, alpha = a, within = 7.2f * big) }
    /** Flakes driven across by the wind, near ones large and fast. */
    private fun storm() {
        kit.box(0f, 0f, ui.w, ui.h, Ink.NIGHT, .16f)
        for (i in 0 until 90) { val near = .35f + (i * 37 % 100) / 100f * .65f; val v = 3.2f + near * 5f; val x = ((i * 1.618f * 7f + time * v * .9f) % (ui.w + 2f)) - 1f; val y = ui.h - ((i * 2.414f * 5f + time * v) % (ui.h + 1f)); val r = .05f + near * .10f; kit.draw(kit.disc, x, y, r, r, 0f, Ink.PAPER, .35f + near * .5f) }
    }
    /** What is special about this street, until one drives off. */
    private fun news() { if (run.sky == Sky.CLEAR || run.phase != Phase.READY) return; val y = sy(Rules.TALL) - 1.3f; val z = Interpolation.swingOut.apply(min(1f, intro * 1.4f)); ui.panel(ui.w / 2, y, 8.8f * z, 1.9f * z, Ink.CREAM); if (z < .9f) return; ui.title(Words.name(run.sky), ui.w / 2, y + .32f, .62f, if (run.sky == Sky.PARTY) Ink.GREEN else Ink.RED); ui.words(Words.effect(run.sky), ui.w / 2, y - .36f, .4f, Ink.DARK, within = 8f) }
    /** What the first street has to say. */
    private fun teach() { val t = when { run.phase == Phase.READY -> "화면을 끌면 그쪽으로 달려요"; run.phase != Phase.DRIVE || run.number > 1 -> return; run.time < 6f -> "길 위의 눈을 옆으로 밀어내요"; run.time < 13f -> "눈이 쌓이면 느려져요. 가끔 털어 내요"; run.time in 16f..22f && !run.enough -> "붉은 눈금을 넘기면 버스가 나가요"; else -> return }; val y = sy(Rules.TALL) - 1.0f; ui.panel(ui.w / 2, y, 8.6f, 1.15f, Ink.CREAM); ui.words(t, ui.w / 2, y, .44f, Ink.DARK, within = 7.8f)
        if (run.phase == Phase.READY) { val f = (time * .7f) % 1f; val x = sx(run.x); kit.draw(kit.disc, x + .9f, sy(run.y) - .2f + f * 2.2f, .7f, .7f, 0f, Ink.PAPER, (1 - f) * .85f) } }
    /** Where the truck is, and how large the street is, in parts of the screen (for tools/play.py). */
    val where get() = "%.2f,%.2f".format(java.util.Locale.ROOT, sx(run.x) / ui.w, 1 - sy(run.y) / ui.h)
    override fun dispose() { shader.dispose(); field.dispose(); cells.dispose(); feel.hum("engine", 0f, 1f); feel.hum("scrape", 0f, 1f) }
    private companion object { val MINT: Color = Color.valueOf("7FC6A4") }
}
