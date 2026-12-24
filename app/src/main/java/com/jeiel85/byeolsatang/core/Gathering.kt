package com.jeiel85.byeolsatang.core

import kotlin.math.abs
import kotlin.random.Random

/**
 * One fall of the sweets after a move: on the tray as it lay [before], the sweets on the cells [gone] went into the jar, sparkling sweets came to be on the cells [born],
 * and the tray lay as [after] once the rest had fallen and new sweets had come; [fell] tells for every cell of [after] how many rows its sweet came down.
 * Where [mixed] is true nothing went: no move was left, and the sweets were mixed.
 */
class Fall(val before: IntArray, val gone: Set<Int>, val born: List<Int>, val after: IntArray, val fell: IntArray, val mixed: Boolean)

/** One jar being filled: the moves made so far. [log] is an earlier [Gathering.log]. */
class Gathering(val jar: Jar, log: String = "") {
    private val wide = jar.wide; private val tall = jar.tall
    private val tray = IntArray(jar.cells)
    private var random = Random(0)
    private val moves = ArrayList<String>()
    private val jarred = IntArray(Jar.KINDS)

    /** For the tests alone: a jar whose tray lies as [laid]. */
    internal constructor(jar: Jar, laid: IntArray) : this(jar) { laid.copyInto(tray) }

    init {
        reset()
        // A log is used only when every move in it could have been made.
        val old = log.split(",").filter { it.isNotEmpty() }
        if (!old.all { move -> move.split("-").map { it.toIntOrNull() }.let { it.size == 2 && it[0] != null && it[1] != null && swap(it[0]!!, it[1]!!) != null } }) reset()
    }

    /** The sweet on [cell]: cells are counted row by row from the top left. */
    fun at(cell: Int) = tray[cell]
    /** How many sweets of [kind] are in the jar. */
    fun got(kind: Int) = jarred[kind]
    val log get() = moves.joinToString(",")
    /** How many moves have been made. */
    val count get() = moves.size
    val done get() = jar.wanted.all { (kind, many) -> jarred[kind] >= many }

    fun reset() {
        random = Random(jar.number * 7919L + 89); moves.clear(); jarred.fill(0); tray.fill(0)
        // The tray is laid so that no three lie in a line yet, and so that there is a move to make.
        do for (c in tray.indices) {
            val x = c % wide; val y = c / wide; var sweet: Int
            do sweet = random.nextInt(jar.kinds) while ((x >= 2 && tray[c - 1] == sweet && tray[c - 2] == sweet) || (y >= 2 && tray[c - wide] == sweet && tray[c - 2 * wide] == sweet))
            tray[c] = sweet
        } while (!movable())
    }

    /** Every line of three or more of a kind, across and down. */
    private fun lines(t: IntArray): List<List<Int>> {
        val out = ArrayList<List<Int>>()
        for (y in 0 until tall) { var x = 0; while (x < wide) { var e = x + 1; while (e < wide && Jar.kind(t[y * wide + e]) == Jar.kind(t[y * wide + x])) e++; if (e - x >= 3) out += (x until e).map { y * wide + it }; x = e } }
        for (x in 0 until wide) { var y = 0; while (y < tall) { var e = y + 1; while (e < tall && Jar.kind(t[e * wide + x]) == Jar.kind(t[y * wide + x])) e++; if (e - y >= 3) out += (y until e).map { it * wide + x }; y = e } }
        return out
    }

    private fun beside(a: Int, b: Int) = a in tray.indices && b in tray.indices && abs(a % wide - b % wide) + abs(a / wide - b / wide) == 1
    private fun change(a: Int, b: Int) { val s = tray[a]; tray[a] = tray[b]; tray[b] = s }
    /** The lines that changing [a] and [b] would make; the tray is left as it was. */
    private fun made(a: Int, b: Int): List<List<Int>> { change(a, b); val l = lines(tray); change(a, b); return l }
    private fun pairs() = tray.indices.asSequence().flatMap { c -> sequenceOf(c + 1, c + wide).filter { beside(c, it) }.map { c to it } }
    private fun movable() = pairs().any { (a, b) -> made(a, b).isNotEmpty() }

    /** Whether the sweets on [a] and [b] can change places: they lie beside each other, and the change brings three of a kind into a line. */
    fun can(a: Int, b: Int) = !done && beside(a, b) && made(a, b).isNotEmpty()

    /** Changes the sweets on [a] and [b]. Returns the falls that followed, or null when they cannot change places. */
    fun swap(a: Int, b: Int): List<Fall>? {
        if (!can(a, b)) return null
        change(a, b); moves += "$a-$b"
        val falls = ArrayList<Fall>(); var moved = setOf(a, b)
        while (true) {
            val lines = lines(tray); if (lines.isEmpty()) break
            val before = tray.copyOf(); val gone = HashSet<Int>(); for (l in lines) gone += l
            // A sparkling sweet that goes takes its whole row and column along, and so does every sparkling sweet those catch.
            val burst = HashSet<Int>(); val queue = ArrayDeque(gone.filter { Jar.spark(tray[it]) })
            while (queue.isNotEmpty()) {
                val s = queue.removeFirst(); if (!burst.add(s)) continue
                for (c in tray.indices) if ((c % wide == s % wide || c / wide == s / wide) && gone.add(c) && Jar.spark(tray[c])) queue += c
            }
            // A line of four or more, and two lines that cross, leave a sparkling sweet: where the hand moved if that is in the line, else in the middle or at the crossing.
            val born = ArrayList<Int>()
            for (c in gone) if (lines.count { c in it } >= 2 && !Jar.spark(tray[c])) born += c
            for (l in lines) if (l.size >= 4 && l.none { it in born }) { val spot = l.firstOrNull { it in moved } ?: l[l.size / 2]; if (!Jar.spark(tray[spot])) born += spot }
            gone -= born.toSet()
            for (c in gone) jarred[Jar.kind(tray[c])]++
            for (c in born) tray[c] = tray[c] or Jar.SPARK
            // What is left falls, and new sweets come from above.
            val fell = IntArray(tray.size)
            for (x in 0 until wide) {
                var to = tall - 1
                for (y in tall - 1 downTo 0) { val c = y * wide + x; if (c !in gone) { val at = to * wide + x; tray[at] = before[c] or (tray[c] and Jar.SPARK); fell[at] = to - y; to-- } }
                val fresh = to + 1
                for (y in to downTo 0) { tray[y * wide + x] = random.nextInt(jar.kinds); fell[y * wide + x] = fresh }
            }
            falls += Fall(before, gone, born, tray.copyOf(), fell, false); moved = emptySet()
        }
        mix()?.let { falls += it }
        return falls
    }

    /** With no move left the sweets are mixed, until there is one and nothing lies in a line; null when there is a move, or the jar is full. */
    internal fun mix(): Fall? {
        if (done || movable()) return null
        val before = tray.copyOf(); var tries = 0
        do { tray.shuffle(random); tries++ } while ((lines(tray).isNotEmpty() || !movable()) && tries < 500)
        return Fall(before, emptySet(), emptyList(), tray.copyOf(), IntArray(tray.size), true)
    }

    /** Takes the last move back; false when there is none, or the jar is full. */
    fun undo(): Boolean {
        if (moves.isEmpty() || done) return false
        val keep = moves.dropLast(1); reset()
        for (move in keep) move.split("-").let { swap(it[0].toInt(), it[1].toInt()) }
        return true
    }

    /** A good move, as the two cells to change: the one that brings most of what is still wanted into a line; null when the jar is full. */
    fun hint(): Pair<Int, Int>? {
        if (done) return null
        return pairs().mapNotNull { (a, b) ->
            val lines = made(a, b); if (lines.isEmpty()) return@mapNotNull null
            // The sweets in the lines are counted on the tray as it would lie after the change.
            change(a, b); val worth = lines.sumOf { l -> l.sumOf { c -> val k = Jar.kind(tray[c]); (if ((jar.wanted[k] ?: 0) > jarred[k]) 10 else 1) + (if (Jar.spark(tray[c])) 30 else 0) } + if (l.size >= 4) 25 else 0 }; change(a, b)
            Triple(a, b, worth)
        }.maxByOrNull { it.third }?.let { it.first to it.second }
    }
}
