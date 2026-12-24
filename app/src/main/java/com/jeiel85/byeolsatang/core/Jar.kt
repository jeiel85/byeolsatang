package com.jeiel85.byeolsatang.core

import kotlin.random.Random

/**
 * Jar [number]: a tray of sweets from which some kinds are to be gathered into the jar. Two sweets beside each other change places when that brings
 * three or more of a kind into a line; those go into the jar, the sweets above fall, and new ones come from the top.
 * The number seeds everything, so a jar is the same for everyone.
 */
class Jar(val number: Int) {
    val wide = if (number <= 4) 6 else 7
    val tall = if (number <= 4) 7 else if (number <= 14) 8 else 9
    /** How many kinds of sweets lie on the tray. */
    val kinds = if (number <= 3) 4 else if (number <= 12) 5 else KINDS
    /** What is to be gathered: kind -> how many. */
    val wanted: Map<Int, Int>
    val cells get() = wide * tall

    init {
        val random = Random(number * 7919L + 83)
        val sorts = if (number <= 2) 1 else if (number <= 9) 2 else 3
        val each = if (sorts == 1) 14 + number * 3 else if (sorts == 2) 16 + number * 2 else (24 + number).coerceAtMost(60)
        wanted = (0 until kinds).shuffled(random).take(sorts).sorted().associateWith { each }
    }

    companion object {
        const val KINDS = 6
        /** A sweet on the tray is its kind, plus [SPARK] when it is a sparkling one. */
        const val SPARK = 8
        fun kind(sweet: Int) = sweet and 7
        fun spark(sweet: Int) = sweet and SPARK != 0
    }
}
