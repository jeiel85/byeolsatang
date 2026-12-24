package com.jeiel85.byeolsatang.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.byeolsatang.core.Fall
import com.jeiel85.byeolsatang.core.Gathering
import com.jeiel85.byeolsatang.core.Jar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val sp = getSharedPreferences("play", Context.MODE_PRIVATE)
        setContent {
            var number by remember { mutableIntStateOf(sp.getInt("jar", 1)) }
            var album by rememberSaveable { mutableStateOf(false) }
            var on by remember { mutableStateOf(sp.getBoolean("sound", true)) }
            val gathering = remember(number) { Gathering(Jar(number), sp.getString("log", "").orEmpty()) }
            val hour = if (album) SHELVES[0] else gathering.jar.shelf
            sound.on = on
            LaunchedEffect(hour) { (if (hour.ground.luminance() < .4f) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)).let { enableEdgeToEdge(it, it) } }
            MaterialTheme(lightColorScheme(primary = hour.ink, surface = hour.ground, onSurface = hour.ink)) {
                Box(Modifier.fillMaxSize().background(hour.ground)) {
                    if (album) Album(if (gathering.done) number else number - 1, hour) { album = false }
                    else key(number) {
                        Play(gathering, sound, on, { on = !on; sp.edit { putBoolean("sound", on) } }, { sp.edit { putString("log", it) } }, { album = true }) {
                            sp.edit { putInt("jar", number + 1); putString("log", "") }; number++
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private val WORDS = listOf("한 줄씩 맞추다 보면 병이 차올라요.", "달콤한 건 천천히 모아도 좋아요.", "막히면 사탕이 알아서 섞여요.", "반짝이는 사탕은 아껴 두어도 돼요.", "오늘 몫의 달콤함을 다 모았어요.")

private class Fly(var at: Offset, val speed: Offset, var life: Float, val size: Float, val beat: Float)

@Composable
private fun Play(gathering: Gathering, sound: Sound, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, album: () -> Unit, next: () -> Unit) {
    val jar = gathering.jar; val shelf = jar.shelf
    val haptic = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(gathering.done) }
    // The sweet that a tap has chosen, and the two that last would not change places (they lean toward each other and back).
    var picked by remember { mutableIntStateOf(-1) }
    var refused by remember { mutableStateOf(-1 to -1) }
    var nudge by remember { mutableFloatStateOf(1f) }
    // What is drawn runs a little behind what has happened: the tray as it is shown, the two sweets that are changing places, the falls still to be shown,
    // and how far the first of them has come (stage 1: sweets go, stage 2: the rest falls).
    var shown by remember { mutableStateOf(IntArray(jar.cells) { gathering.at(it) }) }
    var pair by remember { mutableStateOf(-1 to -1) }
    val pending = remember { ArrayDeque<Fall>() }
    var stage by remember { mutableIntStateOf(1) }
    var moving by remember { mutableFloatStateOf(0f) }
    var notes by remember { mutableIntStateOf(0) }
    val flies = remember { ArrayList<Fly>() }
    /** Shows at once all that has happened. */
    fun catchUp() { pending.clear(); pair = -1 to -1; stage = 1; moving = 0f; shown = IntArray(jar.cells) { gathering.at(it) } }
    fun beside(a: Int, b: Int) = abs(a % jar.wide - b % jar.wide) + abs(a / jar.wide - b / jar.wide) == 1

    /** Changes the sweets on [a] and [b], or has them lean and come back when they cannot change places. */
    fun go(a: Int, b: Int): Boolean {
        catchUp()
        val falls = gathering.swap(a, b)
        picked = -1; version++
        if (falls == null) { refused = a to b; nudge = 0f; sound.tok(.1f); return false }
        // The tray is still shown as it lay: first the two change places, then the falls follow one by one.
        pair = a to b; pending += falls; notes = 0
        sound.tok(.16f); save(gathering.log)
        return true
    }
    /** A tap chooses a sweet; a tap on the one beside it then changes the two. */
    fun tap(cell: Int) {
        when { picked == cell -> picked = -1; picked >= 0 && beside(picked, cell) -> go(picked, cell); else -> { picked = cell; sound.tok(.1f) } }
        version++
    }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val px = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val wide = w > h; val bar = 60 * px; val gap = 12 * px; val chips = 44 * px
        val area = if (wide) Rect(gap, bar + chips, w * .58f, h - bar) else Rect(gap, bar + chips, w - gap, h - bar - 4 * px)
        val tray = remember(w, h) { Tray(jar, area, 72 * px) }
        val c = tray.cell

        LaunchedEffect(w, h) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.04f); last = t
                val fall = pending.firstOrNull(); val busy = pair.first >= 0 || fall != null
                if (pair.first >= 0) {
                    moving += dt / .14f
                    if (moving >= 1f) { moving = 0f; pair = -1 to -1; stage = 1; if (fall != null) shown = fall.before }
                } else if (fall != null) {
                    moving += dt / if (stage == 1) (if (fall.mixed) .26f else .18f) else .24f
                    if (moving >= 1f) {
                        moving = 0f
                        if (stage == 1) {
                            // The sweets are gone: the tray is shown as it lies after the fall, each sweet still as high as it was.
                            shown = fall.after; stage = 2
                            if (fall.mixed) sound.tok(.2f) else { sound.place(notes++); if (fall.gone.size >= 6) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        } else { pending.removeFirst(); stage = 1; pending.firstOrNull()?.let { shown = it.before } }
                    }
                } else if (!finished && gathering.done) { finished = true; sound.bowl(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                // The tray is drawn anew only while something on it moves.
                if (finished || busy || flies.isNotEmpty() || nudge < 1f) time += dt
                if (nudge < 1f) nudge = (nudge + dt / .3f).coerceAtMost(1f)
                flies.removeAll { f -> f.at += f.speed * dt; f.life -= dt * .14f; f.life <= 0 }
                if (finished && flies.size < 26 && Random.nextFloat() < dt * 5) flies += Fly(Offset(Random.nextFloat() * w, h * (.2f + Random.nextFloat() * .6f)), Offset((Random.nextFloat() - .5f) * 30 * px, -(8 + Random.nextFloat() * 22) * px), 1f, (1.6f + Random.nextFloat() * 2) * px, Random.nextFloat() * 6f)
            }
        }

        val saying = if (version >= 0 && finished) "${jar.number}번째 병을 ${gathering.count}번 옮겨 다 채웠어요" else "${jar.number}번째 병의 사탕판, 가로 ${jar.wide}칸 세로 ${jar.tall}칸"
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = saying }.pointerInput(w, h) {
            awaitEachGesture {
                val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                down.consume(); val from = tray.cellAt(down.position); var pushed = false; var far = false; var taken = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // A touch that the system takes away comes as a lift already used up: nothing happens for that.
                    if (!change.pressed && change.isConsumed) taken = true
                    val d = change.position - down.position
                    if (d.getDistance() > viewConfiguration.touchSlop) far = true
                    change.consume()
                    // A sweet pushed a third of a cell toward the one beside it changes places with it.
                    if (!pushed && !taken && from != null && d.getDistance() > maxOf(c * .33f, viewConfiguration.touchSlop)) {
                        pushed = true
                        val x = from % jar.wide; val y = from / jar.wide
                        val to = if (abs(d.x) > abs(d.y)) (if (d.x > 0) (if (x < jar.wide - 1) from + 1 else -1) else (if (x > 0) from - 1 else -1)) else (if (d.y > 0) (if (y < jar.tall - 1) from + jar.wide else -1) else (if (y > 0) from - jar.wide else -1))
                        if (to >= 0) go(from, to)
                    }
                    if (!change.pressed) break
                }
                if (!pushed && !far && !taken && from != null) tap(from)
            }
        }) {
            time; version
            tray(tray, shelf)
            val fall = if (pair.first >= 0) null else pending.firstOrNull()
            val ease = moving * moving * (3 - 2 * moving)
            if (picked >= 0) drawRoundRect(shelf.ink.copy(alpha = .2f), tray.at(picked) - Offset(c * .48f, c * .48f), Size(c * .96f, c * .96f), CornerRadius(c * .22f))
            onTray(tray) {
                for (cell in 0 until jar.cells) {
                    var at = tray.at(cell); var size = c
                    if (pair.first >= 0) { val other = if (cell == pair.first) pair.second else if (cell == pair.second) pair.first else -1; if (other >= 0) at += (tray.at(other) - at) * ease }
                    else if (fall != null && stage == 1) { if (fall.mixed || cell in fall.gone) size = c * (1f - moving) }
                    else if (fall != null && stage == 2) { if (fall.mixed) size = c * moving else at -= Offset(0f, fall.fell[cell] * c * (1f - ease)) }
                    if (nudge < 1f && (cell == refused.first || cell == refused.second)) { val other = if (cell == refused.first) refused.second else refused.first; at += (tray.at(other) - at) * (sin(nudge * 3.1416f) * .26f) }
                    sweet(shown[cell], at, size)
                }
            }
            for (f in flies) { val a = (f.life * 3).coerceAtMost(1f) * (.5f + .5f * sin(time * 4f + f.beat)); drawCircle(Color(0xFFFFD98A).copy(alpha = .25f * a), f.size * 3.2f, f.at); drawCircle(Color(0xFFFFF6DC).copy(alpha = a), f.size, f.at) }
        }
        // The tray as a screen reader meets it: every sweet by its row, column and kind; a sweet is chosen, and then the one beside it.
        if (version >= 0 && !finished) for (cell in 0 until jar.cells) {
            val sweet = gathering.at(cell)
            val words = "${cell / jar.wide + 1}행 ${cell % jar.wide + 1}열 ${NAMES[Jar.kind(sweet).mod(NAMES.size)]}" + (if (Jar.spark(sweet)) ", 반짝" else "") + if (cell == picked) ", 고름" else ""
            Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset((tray.at(cell).x - c * .45f).roundToInt(), (tray.at(cell).y - c * .45f).roundToInt()) }.size((c * .9f / px).dp).semantics {
                contentDescription = words
                onClick("고르기") { tap(cell); true }
            })
        }
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${jar.number}번째 병", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = shelf.ink)
            Text(if (version >= 0) "${gathering.count}번 옮김 · ${shelf.name.substringBefore(' ')}" else "", Modifier.weight(1f).padding(start = 10.dp), color = shelf.ink, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Tool(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", shelf.ink, setSound)
            Tool(Icons.Outlined.GridView, "다 채운 병 보기", shelf.ink, album)
        }
        // What the jar still wants: the kind, and how many of how many are in.
        Row(Modifier.padding(top = 60.dp).fillMaxWidth(if (wide && finished) .58f else 1f).height(44.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            for ((kind, many) in jar.wanted) {
                val got = if (version >= 0) minOf(gathering.got(kind), many) else 0
                Row(Modifier.padding(end = 18.dp).semantics(mergeDescendants = true) { contentDescription = "병에 담을 ${NAMES[kind]} ${many}개 중 ${got}개" }, verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(30.dp)) { sweet(kind, center, size.minDimension * 1.05f, if (got >= many) .45f else 1f) }
                    Text("$got/$many", Modifier.padding(start = 4.dp), color = shelf.ink.copy(alpha = if (got >= many) .5f else 1f), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        if (!finished) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (jar.number < 3) "이웃한 사탕 둘을 밀어 바꿔요. 셋이 한 줄이 되면 병에 담겨요" else if (jar.number == 3) "넷을 한 줄로 맞추면 반짝 사탕이 생겨요" else "",
                Modifier.weight(1f).padding(start = 4.dp), color = shelf.ink, fontSize = 14.sp, lineHeight = 19.sp, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Tool(Icons.AutoMirrored.Outlined.Undo, "하나 되돌리기", shelf.ink) { if (gathering.undo()) { catchUp(); picked = -1; version++; save(gathering.log); sound.tok(.18f) } }
            Tool(Icons.Outlined.Lightbulb, "하나 옮겨 주기", shelf.ink) { gathering.hint()?.let { (a, b) -> go(a, b) } }
        }
        AnimatedVisibility(finished, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).fillMaxWidth(if (wide) .42f else 1f), enter = slideInVertically { it / 2 } + fadeIn()) {
            Column(Modifier.verticalScroll(rememberScrollState()).background(shelf.ground.copy(alpha = .88f)).padding(24.dp)) {
                Text("${gathering.count}번 옮겨\n병을 다 채웠어요", color = shelf.ink, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Text(WORDS[jar.number % WORDS.size], Modifier.padding(top = 8.dp, bottom = 20.dp), color = shelf.ink, fontSize = 16.sp)
                Button(next, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(shelf.ink, shelf.ground)) { Text("다음 병으로", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, name: String, ink: Color, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, name, tint = ink) }

@Composable
private fun Album(done: Int, hour: Shelf, back: () -> Unit) {
    BackHandler(onBack = back)
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 0.dp, 16.dp, 24.dp)).asPaddingValues(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp)) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = hour.ink) }
                Text(if (done == 0) "아직 다 채운 병이\n없어요" else "다 채운 병\n${done}개", fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = hour.ink)
            }
        }
        items(done) { k ->
            val i = done - k
            // Drawn once and off the main thread, so that scrolling only moves pictures.
            val card by produceState<Pair<Jar, ImageBitmap>?>(null, i) { value = withContext(Dispatchers.Default) { Jar(i).let { it to portrait(it) } } }
            val light = card?.first?.shelf ?: hour
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(if (card == null) hour.ink.copy(alpha = .08f) else lerpGround(light))) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "${i}번째 병" }) {
                    card?.let { drawImage(it.second, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium) }
                }
                Text("${i}번째 · ${light.name}", Modifier.padding(start = 14.dp, bottom = 12.dp), color = if (card == null) hour.ink else light.ink, fontSize = 14.sp)
            }
        }
    }
}

/** A card is a little apart from the page it lies on, also when both have the same light. */
private fun lerpGround(hour: Shelf) = androidx.compose.ui.graphics.lerp(hour.ground, hour.ink, .07f)
