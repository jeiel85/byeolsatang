package com.jeiel85.byeolsatang

import com.jeiel85.byeolsatang.core.Fall
import com.jeiel85.byeolsatang.core.Gathering
import com.jeiel85.byeolsatang.core.Jar
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class CoreTest {
    private val jars = (1..40).map { Jar(it) }
    private fun Gathering.picture() = IntArray(jar.cells) { at(it) }
    private fun Gathering.jarred() = (0 until Jar.KINDS).map { got(it) }
    /** The lines of three or more of a kind on a tray, found here without the game's help. */
    private fun lines(jar: Jar, t: IntArray): List<List<Int>> {
        val out = ArrayList<List<Int>>()
        for (dir in listOf(1 to 0, 0 to 1)) for (c in t.indices) {
            val x = c % jar.wide; val y = c / jar.wide; val px = x - dir.first; val py = y - dir.second
            if (px >= 0 && py >= 0 && Jar.kind(t[py * jar.wide + px]) == Jar.kind(t[c])) continue   // not the start of its line
            val line = ArrayList<Int>(); var nx = x; var ny = y
            while (nx < jar.wide && ny < jar.tall && Jar.kind(t[ny * jar.wide + nx]) == Jar.kind(t[c])) { line += ny * jar.wide + nx; nx += dir.first; ny += dir.second }
            if (line.size >= 3) out += line
        }
        return out
    }
    private fun beside(jar: Jar, a: Int, b: Int) = a in 0 until jar.cells && b in 0 until jar.cells && abs(a % jar.wide - b % jar.wide) + abs(a / jar.wide - b / jar.wide) == 1
    private fun changed(t: IntArray, a: Int, b: Int) = t.copyOf().also { it[a] = t[b]; it[b] = t[a] }
    private fun makes(jar: Jar, t: IntArray, a: Int, b: Int) = beside(jar, a, b) && lines(jar, changed(t, a, b)).isNotEmpty()
    private fun movable(jar: Jar, t: IntArray) = t.indices.any { c -> makes(jar, t, c, c + 1) || makes(jar, t, c, c + jar.wide) }

    @Test fun `a jar is the same every time, starts at rest with a move to make, and later jars ask for more`() {
        for (n in listOf(1, 8, 21)) { assertArrayEquals(Gathering(Jar(n)).picture(), Gathering(Jar(n)).picture()); assertEquals(Jar(n).wanted, Jar(n).wanted) }
        assertEquals(6, jars[0].wide); assertEquals(7, jars[0].tall); assertEquals(4, jars[0].kinds); assertEquals(1, jars[0].wanted.size); assertEquals(17, jars[0].wanted.values.single())
        assertEquals(Jar.KINDS, jars.last().kinds); assertEquals(3, jars.last().wanted.size)
        assertTrue(jars.zipWithNext().all { (a, b) -> a.kinds <= b.kinds && a.cells <= b.cells })
        for (j in jars) {
            assertTrue(j.wide in 6..7 && j.tall in 7..9); assertTrue(j.wanted.keys.all { it in 0 until j.kinds }); assertTrue("jar ${j.number}: ${j.wanted}", j.wanted.values.all { it in 15..60 })
            val g = Gathering(j); val t = g.picture()
            assertTrue(t.all { it in 0 until j.kinds }); assertTrue(lines(j, t).isEmpty()); assertTrue("jar ${j.number} has no move", movable(j, t))
            assertEquals(0, g.count); assertEquals("", g.log); assertFalse(g.done); assertTrue(g.jarred().all { it == 0 })
        }
    }

    @Test fun `sweets change places only side by side and only when that makes a line`() {
        for (j in listOf(jars[0], jars[6], jars[20])) {
            val g = Gathering(j); val t = g.picture(); var refused = 0; var taken = 0
            for (a in -1..j.cells) for (b in -1..j.cells) {
                val should = makes(j, t, a, b)
                assertEquals("jar ${j.number}: $a and $b", should, g.can(a, b))
                if (!should) { assertNull(g.swap(a, b)); refused++ }
            }
            assertArrayEquals(t, g.picture()); assertEquals("", g.log); assertTrue(refused > j.cells * j.cells)
            for (a in 0 until j.cells) for (b in listOf(a + 1, a + j.wide)) if (taken == 0 && makes(j, t, a, b)) {
                val falls = g.swap(b, a)!!; taken++
                assertTrue(falls.isNotEmpty()); assertEquals("$b-$a", g.log); assertEquals(1, g.count); assertArrayEquals(changed(t, a, b), falls[0].before)
                assertTrue(lines(j, changed(t, a, b)).flatten().toSet().let { made -> falls[0].gone.containsAll(made - falls[0].born.toSet()) })
            }
            assertEquals(1, taken)
        }
    }

    /** Looks at every fall of one move: nothing is lost or made up, the sweets that stay keep their order, and the jar gets what went. */
    private fun sound(j: Jar, falls: List<Fall>, start: IntArray, end: IntArray, gathered: List<Int>): Pair<Int, Int> {
        var now = start; val went = IntArray(Jar.KINDS); var born = 0; var burst = 0
        for (f in falls) {
            assertArrayEquals(now, f.before); now = f.after
            assertTrue(f.after.all { Jar.kind(it) in 0 until j.kinds && it and (Jar.SPARK or 7).inv() == 0 })
            if (f.mixed) {
                assertTrue(f.gone.isEmpty() && f.born.isEmpty()); assertArrayEquals(f.before.sortedArray(), f.after.sortedArray()); assertTrue(f.fell.all { it == 0 })
                assertTrue(lines(j, f.before).isEmpty()); assertFalse("mixed although there was a move", movable(j, f.before)); continue
            }
            val made = lines(j, f.before); assertTrue(made.isNotEmpty())
            val sparks = f.gone.filter { Jar.spark(f.before[it]) }; burst += sparks.size
            // What goes lies in a line, or in the row or column of a sparkling sweet that goes; and all of those go, but for the cells where a sparkling sweet is born.
            val swept = made.flatten().toMutableSet(); for (s in sparks) for (c in f.before.indices) if (c % j.wide == s % j.wide || c / j.wide == s / j.wide) swept += c
            assertEquals(swept - f.born.toSet(), f.gone)
            // A sparkling sweet is born in a line of four or more, or where two lines cross; every such line gets one, unless a sparkling sweet lay in it already.
            for (b in f.born) { assertFalse(Jar.spark(f.before[b])); assertTrue(made.any { b in it && it.size >= 4 } || made.count { b in it } >= 2) }
            for (l in made) if (l.size >= 4) assertTrue("no sparkling sweet came of $l", l.any { it in f.born } || l.any { Jar.spark(f.before[it]) })
            assertEquals(f.born.size, f.born.toSet().size); born += f.born.size
            for (c in f.gone) went[Jar.kind(f.before[c])]++
            // In every column the sweets that stay keep their order and lie at the bottom, each as many rows lower as it says; the new ones above them all came the same way down.
            for (x in 0 until j.wide) {
                val stay = (0 until j.tall).map { it * j.wide + x }.filter { it !in f.gone }; val fresh = j.tall - stay.size
                for ((k, c) in stay.withIndex()) { val to = (fresh + k) * j.wide + x; assertEquals(Jar.kind(f.before[c]), Jar.kind(f.after[to])); assertEquals(Jar.spark(f.before[c]) || c in f.born, Jar.spark(f.after[to])); assertEquals(fresh + k - c / j.wide, f.fell[to]) }
                for (y in 0 until fresh) { assertFalse(Jar.spark(f.after[y * j.wide + x])); assertEquals(fresh, f.fell[y * j.wide + x]) }
            }
        }
        assertArrayEquals(now, end); assertEquals(gathered, went.toList())
        return born to burst
    }

    @Test fun `after every move the tray is full and at rest, nothing is lost, and four in a line leave a sparkling sweet that takes its row and column along`() {
        var born = 0; var burst = 0; var mixed = 0
        for (j in jars) {
            val g = Gathering(j); var guard = 0
            while (!g.done && guard++ < 500) {
                val (a, b) = g.hint()!!; val t = g.picture(); val had = g.jarred()
                assertTrue(makes(j, t, a, b)); val falls = g.swap(a, b)!!
                val (b1, b2) = sound(j, falls, changed(t, a, b), g.picture(), g.jarred().zip(had) { x, y -> x - y }); born += b1; burst += b2; mixed += falls.count { it.mixed }
                assertTrue(lines(j, g.picture()).isEmpty()); if (!g.done) assertTrue(movable(j, g.picture()))
            }
            assertTrue("jar ${j.number} not full after $guard moves", g.done)
        }
        assertTrue("only $born sparkling sweets were born", born > 100); assertTrue("only $burst went", burst > 60)
        println("born $born, burst $burst, mixed $mixed")
    }

    @Test fun `sweets with no move left are mixed until there is one, and none is lost in the mixing`() {
        val j = jars[20]
        // A tray laid in slanting stripes: no three in a line, and no change of two sweets makes one.
        val stuck = (1..5).flatMap { a -> (1..5).map { b -> IntArray(j.cells) { (a * (it % j.wide) + b * (it / j.wide)) % j.kinds } } }.first { lines(j, it).isEmpty() && !movable(j, it) }
        val g = Gathering(j, stuck)
        assertNull(g.hint()); for (a in 0 until j.cells) assertNull(g.swap(a, a + 1))
        val fall = g.mix()!!
        assertTrue(fall.mixed); assertArrayEquals(stuck, fall.before); assertArrayEquals(fall.after, g.picture()); assertArrayEquals(stuck.sortedArray(), fall.after.sortedArray())
        assertTrue(fall.gone.isEmpty() && fall.born.isEmpty() && fall.fell.all { it == 0 })
        assertTrue(lines(j, fall.after).isEmpty()); assertTrue(movable(j, fall.after)); assertNotNull(g.hint()); assertNull(g.mix())
        assertTrue(g.jarred().all { it == 0 }); assertEquals("", g.log)
        // A tray with a move is left alone.
        assertNull(Gathering(j).mix())
    }

    @Test fun `help fills every jar, and a full jar takes no more`() = jars.forEach { j ->
        val g = Gathering(j)
        while (!g.done) { val (a, b) = g.hint()!!; assertTrue(g.can(a, b)); assertNotNull(g.swap(a, b)); assertTrue("jar ${j.number}", g.count < 300) }
        println("jar ${j.number}: ${g.count} moves for ${j.wanted.values.sum()}")
        assertTrue(j.wanted.all { (k, n) -> g.got(k) >= n }); assertNull(g.hint()); assertFalse(g.undo())
        for (a in 0 until j.cells) { assertFalse(g.can(a, a + 1)); assertNull(g.swap(a, a + 1)) }
        assertTrue("jar ${j.number}: ${g.count} moves", g.count in 2..120)
    }

    @Test fun `taking back undoes one move, whatever it set off`() {
        val g = Gathering(jars[13]); val seen = ArrayList<Triple<List<Int>, List<Int>, String>>()
        fun now() = Triple(g.picture().toList(), g.jarred(), g.log)
        assertFalse(g.undo())
        repeat(14) { seen += now(); g.hint()!!.let { (a, b) -> g.swap(a, b) } }
        for (was in seen.reversed()) { assertTrue(g.undo()); assertEquals(was, now()) }
        assertFalse(g.undo()); assertEquals(0, g.count)
    }

    @Test fun `a jar comes back from its log, and a log that could not have been played is not used`() {
        val j = jars[17]; val g = Gathering(j); val first = g.picture()
        repeat(12) { g.hint()!!.let { (a, b) -> g.swap(a, b) } }
        val back = Gathering(j, g.log)
        assertEquals(g.log, back.log); assertArrayEquals(g.picture(), back.picture()); assertEquals(g.jarred(), back.jarred()); assertEquals(12, back.count)
        val idle = (0 until j.cells).first { a -> beside(j, a, a + 1) && !makes(j, first, a, a + 1) }
        for (bad in listOf("x", "0", "0-", "$idle-${idle + 1}", "0-0", "0-999", "-1-0", "0-1-2", "${g.log},x")) { val x = Gathering(j, bad); assertEquals("log $bad", "", x.log); assertArrayEquals(first, x.picture()); assertEquals(0, x.count) }
        val whole = Gathering(j); while (!whole.done) whole.hint()!!.let { (a, b) -> whole.swap(a, b) }
        assertTrue(Gathering(j, whole.log).done)
    }
}
