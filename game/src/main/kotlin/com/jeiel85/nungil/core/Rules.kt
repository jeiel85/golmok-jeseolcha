package com.jeiel85.nungil.core

import kotlin.math.min
import kotlin.math.pow

/** The numbers that make the game easy or hard. Lengths are in units: a street is 10 wide. */
object Rules {
    const val COLS = 6; const val ROWS = 10; const val TILE = 10f / COLS; const val WIDE = 10f; const val TALL = TILE * ROWS
    /** The snow lies on small cells: so many to a tile, and to the whole street. */
    const val PER = 14; const val GW = COLS * PER; const val GH = ROWS * PER; const val CELL = TILE / PER
    const val STEP = 1f / 60
    const val SPEED = 4.8f; const val TURN = 330f; const val BODY = .36f
    /** Half the blade, and how far in front of the truck's middle it is. */
    const val BLADE = .62f; const val REACH = .52f
    /** A place with less snow than this is clear. */
    const val CLEAR = .28f
    /** Seconds without any new clear place until the chain is lost; seconds of clearing for one more times. */
    const val CHAIN = 1.1f; const val LINK = 2.2f; const val MOST = 5
    /** New clear cells until the turbo comes, and how long it lasts. */
    const val TURBO = 900; const val TURBO_LONG = 3.2f
    const val COINS = 6; const val OFFERS = 3
    /** From this street on something may be special. */
    const val PLAIN = 4
    /** In a snowstorm: seconds from one drift to the next, how wide and how high it is. */
    const val DRIFT = 1.5f; const val DRIFT_WIDE = .62f; const val DRIFT_HIGH = .42f
    /** How deep the snow lies on a street (1, 2, ...). */
    fun depth(street: Int) = min(2.4f, .92f + .09f * street)
    /** How much of the road has to be clear for the bus. */
    fun goal(street: Int) = min(.95f, .64f + .035f * street)
    /** Seconds for a street with so many tiles of road. */
    fun time(street: Int, tiles: Int) = 9f + tiles * 1.02f * .97f.pow(street - 1)
    /** What a run brings for the runs to come. */
    fun coins(found: Int, streets: Int, till: Int) = ((found + streets * 6) * (1 + .2f * till)).toInt()
}

/** What is special about a street, from the fourth on: snow falls again on what was cleared, much of the road is ice, cars stand everywhere, snowmen do. `more`: seconds and coins for what is harder; `tile`, `many`: what is put on the road. */
enum class Sky(val more: Float, val coins: Int, val tile: Char, val many: Int) { CLEAR(0f, 0, '#', 0), STORM(3f, 8, '#', 0), ICE(2f, 8, 'I', 15), RUSH(4f, 8, 'C', 6), PARTY(0f, 0, 'S', 6) }

/** What can be put on the truck between two streets. */
enum class Part(val most: Int) {
    /** A wider blade. */ BLADE(3), /** Heaps slow it down less. */ ENGINE(4), /** Faster. */ WHEELS(4), /** Melts what lies around it. */ SALT(3), /** Throws snow far aside. */ BLOWER(3), /** More time. */ FLASK(4),
    /** A small plough that follows. */ TWIN(2), /** Now and then a ball rolls off that eats snow. */ BALL(3), /** Fire, every few seconds. */ FLAME(3), /** A longer turbo, sooner. */ TURBO(3), /** Ice does not matter, cars give way. */ CHAINS(1), /** Snowmen bring more. */ HUNTER(2)
}

/** The streets, from above. # road, C a parked car on it, S a snowman on it, I ice on it, O water (it swallows snow), H a house, T a tree, . a yard. */
object Streets {
    val all: List<List<String>> = """
T#HT#.
.#..#T
.####.
T#HH#.
.#..#H
.####.
H#.T#.
.#HH#T
.####.
T#..#.

.###T.
H#T#.H
.#.##.
T#H.#T
.##.#.
H.#.#H
.TS.#.
.##H#.
.#..#T
T####.

T.##.T
H.##.H
.####.
######
##OO##
##OO##
######
.####.
H.##.H
T.##.T

#.T##T
#H.C#.
####.H
#T.#..
C..##H
##H.#.
.#T.C#
H###.#
.#.###
T#H#.T

######
#H.TH#
#.##.#
###T#S
#H##H#
#T##T#
##T###
#.##.#
#HT.H#
######

T##T##
.#H.#H
.#.##.
H###.T
.#T#H.
.#.###
T#H.C.
.####I
H#T.I#
.#.H##

H.##.T
.##H#.
##.T##
#H###.
###H#T
.T#.##
H.##H#
T#S.##
.##H#.
.#T##.

##.##T
#T.C#H
###S#.
H.#.##
.O##.#
.O.#H#
T###.#
##H###
#.T#I.
##.##T

######
#....#
#.##.#
#.#H.#
#.##.#
#.T#.#
#..C.#
#H.#.#
#.T#.#
####.#

.####.
##HH##
#C..S#
##.T##
.####.
T#O##H
.#OC#.
##..##
#S.H.#
##T###

#I#.##
#H#T#I
#.I##I
##.H.#
H#.T##
.I##I.
T.##.H
.##.##
##H.T#
#I####

######
#H#T##
###S#H
#T####
##H#.#
.###C#
H#T###
##.#H#
#S###.
##T#.T
""".trim().split("\n\n").map { it.lines() }
    fun road(c: Char) = c == '#' || c == 'C' || c == 'S' || c == 'I'
}
