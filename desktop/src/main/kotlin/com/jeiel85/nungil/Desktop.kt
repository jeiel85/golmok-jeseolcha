package com.jeiel85.nungil

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.graphics.glutils.FrameBuffer
import com.jeiel85.nungil.core.Bot
import com.jeiel85.nungil.core.Driver
import com.jeiel85.nungil.core.Phase
import com.jeiel85.nungil.view.Bare
import com.jeiel85.nungil.view.Game
import com.jeiel85.nungil.view.Over
import java.util.zip.Deflater
import kotlin.random.Random

private val SIZE = (System.getenv("SIZE") ?: "540x1200").split("x").map { it.toInt() }
private val WIDE = SIZE[0]
private val TALL = SIZE[1]

/**
 * No words: the game in a window. "film <folder> <seed> <from> <until> <every> [street]": the game plays itself without a window,
 * and what is seen between two moments (in seconds) is saved every so many seconds, 540x1200 each (or as large as SIZE=1080x1920 in the environment says). With a street (1, 2, ...), the moments count from its beginning.
 * "pages <folder>": every screen once, as after some runs.
 * "monkey <seed> <minutes>": everything is pressed at random, to see whether something breaks (Monkey.kt).
 */
fun main(args: Array<String>) {
    val config = Lwjgl3ApplicationConfiguration(); config.setTitle("골목 제설차")
    if (args.isEmpty()) { config.setWindowedMode(486, 1080); config.setForegroundFPS(60); Lwjgl3Application(Game(Bare("desktop", false)), config); return }
    config.setInitialVisible(false); config.setWindowedMode(270, 600); config.disableAudio(true)
    if (args[0] == "monkey") monkey(args[1].toInt(), args[2].toFloat(), "2;6280;5;12;99999;2,1,0,1,0;1,1,0,0,0,0;1", WIDE, TALL, config) else if (args[0] == "pages") pages(args[1], config) else film(args[1], args[2].toInt(), args[3].toFloat(), args[4].toFloat(), args[5].toFloat(), args.getOrNull(6)?.toInt() ?: 1, config)
}
/** The hand that plays: it looks all around, and takes whatever part is offered. */
private class Hand(val game: Game, seed: Int) {
    private val rng = Random(seed); private val driver = Driver(Bot.SKILLED, seed); private var held = 0f
    fun step(dt: Float) {
        val r = game.town?.run ?: return
        if (game.over == Over.PICK) { held += dt; if (held > 1.6f) { held = 0f; val p = r.offers(); if (p.none { rng.nextInt(3) == 0 && game.ui.tap("달기 ${com.jeiel85.nungil.view.Words.name(it)}") }) game.ui.tap("다음 골목") }; return }
        if (game.over == Over.NONE && (r.phase == Phase.READY && game.town!!.time > .8f || r.phase == Phase.DRIVE)) r.steer(driver.aim(r)); if (r.enough && r.left < 1f) game.ui.tap("버스 보내기")
    }
    /** Plays on unseen until a street begins. */
    fun reach(street: Int) { val r = game.town!!.run; while (r.number < street) { when (r.phase) { Phase.READY, Phase.DRIVE -> { r.steer(driver.aim(r)); r.step() }; Phase.CLEARED -> { r.add(r.offers().first()); r.next() }; Phase.LOST -> r.skip(r.number + 1) } }; r.events.clear(); game.town!!.meet() }
}
private fun shoot(buffer: FrameBuffer, path: String) { buffer.begin(); val p = Pixmap.createFromFrameBuffer(0, 0, WIDE, TALL); buffer.end(); PixmapIO.writePNG(FileHandle(path), p, Deflater.BEST_SPEED, true); p.dispose() }

private fun film(out: String, seed: Int, from: Float, until: Float, every: Float, street: Int, config: Lwjgl3ApplicationConfiguration) {
    val game = Game(Bare()).also { it.seed = seed; it.tick = 1f / 60; it.wide = WIDE; it.tall = TALL }
    Lwjgl3Application(object : ApplicationListener by game {
        override fun render() {
            System.getenv("GRAIN")?.let { game.kit.grain = it.toFloat() }; game.start(); game.town!!.taught = street > 1; val hand = Hand(game, seed); hand.reach(street); val buffer = FrameBuffer(Pixmap.Format.RGBA8888, WIDE, TALL, false); var n = 0; var next = from; var t = 0f; val run = game.town!!.run
            while (t < until) { hand.step(1f / 60); buffer.begin(); game.render(); buffer.end(); if (t >= next) { next += every; shoot(buffer, "$out/%03d.png".format(n++)) }; t += 1f / 60 }
            println("$n pictures, street ${run.number}, ${(run.street.part * 100).toInt()}% of ${(run.goal * 100).toInt()}%, left ${run.left}, ${run.phase}, score ${run.score}"); buffer.dispose(); Gdx.app.exit()
        }
    }, config)
}

private fun pages(out: String, config: Lwjgl3ApplicationConfiguration) {
    val host = Bare("0.3.0").also { it.write("save", "2;6280;5;12;214;2,1,0,1,0;1,1,0,0,0,0;1"); it.write("goals", "1;1,1,1,1,1,0,1,0,0" + ",0".repeat(21) + ";5,7,8;1,0,9") }
    val game = Game(host).also { it.tick = 1f / 60; it.wide = WIDE; it.tall = TALL; it.seed = 11 }
    Lwjgl3Application(object : ApplicationListener by game {
        override fun render() {
            val buffer = FrameBuffer(Pixmap.Format.RGBA8888, WIDE, TALL, false); var n = 0; val hand = Hand(game, 3)
            fun wait(s: Float, play: Boolean = false) { var t = 0f; while (t < s) { if (play) hand.step(1f / 60); buffer.begin(); game.render(); buffer.end(); t += 1f / 60 } }
            fun shot(name: String, after: Float = 1f) { wait(after); shoot(buffer, "$out/%02d-$name.png".format(n++)) }
            shot("logo", .7f); wait(2.4f); shot("title"); game.show(Over.SHOP); shot("garage", .3f); game.ui.tap("정비하기"); shot("gear", .3f)
            for (o in listOf(Over.GOALS, Over.SETTINGS, Over.HOW, Over.CREDITS, Over.WIPE)) { game.show(o); shot(o.name.lowercase(), .3f) }
            game.show(Over.NONE); wait(.1f); game.ui.tap("게임 시작"); wait(5f, true); game.show(Over.PAUSE); shot("pause", .3f); game.show(Over.NONE)
            val run = game.town!!.run; hand.reach(3); var t = 0f; while (game.over != Over.PICK && !run.lost && t < 90f) { wait(.25f, true); t += .25f }; shot("pick", .8f)
            if (run.phase == Phase.CLEARED) run.next(); game.town!!.meet(); game.show(Over.NONE); while (!run.lost) { run.steer(90f); run.step() }; run.events.clear(); run.events += com.jeiel85.nungil.core.Event.Lost(run.street.part); wait(2f); shot("lost", .8f); game.ui.tap("끝내기"); shot("result", 1.6f)
            // A street in a snowstorm: what is said of it, and how it looks after a while.
            game.seed = 1; game.start(); hand.reach(4); shot("sky", .9f); wait(9f, true); shot("storm", .1f); println("$n pages"); buffer.dispose(); Gdx.app.exit()
        }
    }, config)
}
