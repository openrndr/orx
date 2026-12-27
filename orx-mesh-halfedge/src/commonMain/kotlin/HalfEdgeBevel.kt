package org.openrndr.extra.mesh.halfedge

import org.openrndr.math.Vector2
import org.openrndr.math.Vector3

/*
 * A flat shape made a solid by a profile, as the Bevel Profile modifier of 3ds Max does: the outline of the shape
 * moved in or out, every edge of it by the same distance, as far as the profile says at each height, by the
 * straight skeleton of the shape, so that edges that get no room go, and parts that come apart are apart
 */

/** the groups of the faces of what a profile makes of a shape, [beveled]: its two caps, and those the pieces of a [BevelProfile] of [bevelProfile] are of */
const val BEVEL_START_CAP = 0
const val BEVEL_START = 1
const val BEVEL_SIDES = 2
const val BEVEL_END = 3
const val BEVEL_END_CAP = 4

/** the lines a bevel can have from the side of a solid to its face, see [bevelLine] */
enum class Bevel { LINEAR, CONVEX, CONCAVE, HALF_CIRCLE, OGEE, LEDGE, TWO_STEP, THREE_STEP, ENGRAVE }

/**
 * the profile of the side of a solid made of a flat shape, from its start to its end: [points], each how far the
 * outline of the shape is moved in there, x, or out where that is under 0, and how high that is, y; and for each
 * piece between two of them the group its faces are of, [groups]. Made of bevels by [bevelProfile]. One whose
 * last point is its first is closed: a section, see [beveled] and [bevelSection]
 */
class BevelProfile(val points: List<Vector2>, val groups: List<Int> = List(points.size - 1) { BEVEL_SIDES })

/**
 * the line of a bevel, from the side of a solid at (0, 0) to its face, [width] in and [depth] up, as points of a
 * [BevelProfile]: straight; a quarter of a circle that bulges out or one that is hollow, or a wave of both, an
 * ogee, each of [steps] pieces; half a circle, which begins and ends as far in as it is wide and bulges out to the
 * outline between; a ledge, two steps or three; or engraved, a rim about a face that lies deeper. [push] is how
 * much of its curve a curved one has, 0 straight and under 0 curved the other way; of the others it changes nothing
 */
fun bevelLine(preset: Bevel, depth: Double, width: Double = depth, steps: Int = 6, push: Double = 1.0): List<Vector2> {
    fun curve(of: (Double) -> Vector2) = (0..steps).map { k ->
        val s = k / steps.toDouble()
        val p = of(s).let { if (push < 0.0) Vector2(it.y, it.x) else it }
        Vector2(s, s).mix(p, kotlin.math.abs(push))
    }
    val unit = when (preset) {
        Bevel.LINEAR -> listOf(Vector2.ZERO, Vector2.ONE)
        Bevel.CONVEX -> curve { s -> (kotlin.math.PI / 2.0 * s).let { Vector2(1.0 - kotlin.math.cos(it), kotlin.math.sin(it)) } }
        Bevel.CONCAVE -> curve { s -> (kotlin.math.PI / 2.0 * s).let { Vector2(kotlin.math.sin(it), 1.0 - kotlin.math.cos(it)) } }
        Bevel.OGEE -> curve { s -> Vector2(s, (1.0 - kotlin.math.cos(kotlin.math.PI * s)) / 2.0) }
        Bevel.HALF_CIRCLE -> (0..steps).map { k -> (kotlin.math.PI * k / steps).let { Vector2(1.0 - kotlin.math.sin(it), (1.0 - kotlin.math.cos(it)) / 2.0) } }
        Bevel.LEDGE -> listOf(Vector2.ZERO, Vector2(0.0, 0.5), Vector2(1.0, 0.5), Vector2.ONE)
        Bevel.TWO_STEP -> listOf(Vector2.ZERO, Vector2(0.0, 0.5), Vector2(0.5, 0.5), Vector2(0.5, 1.0), Vector2.ONE)
        Bevel.THREE_STEP -> (0..2).flatMap { listOf(Vector2(it / 3.0, it / 3.0), Vector2(it / 3.0, (it + 1) / 3.0)) } + Vector2.ONE
        Bevel.ENGRAVE -> listOf(Vector2.ZERO, Vector2(0.0, 1.0), Vector2(0.3, 1.0), Vector2(1.0, 0.5))
    }
    return unit.map { Vector2(it.x * width, it.y * depth) }
}

/**
 * the profile of a solid [height] high from the lowest of it to the highest: straight sides, of [segments] pieces,
 * with the bevel [end] at its end, above, and the bevel [start] at its start, below, turned over; each a line of
 * [bevelLine], or of one's own, from the side at height 0 to the face. Without either the sides go on to the face.
 * With an [outline] the outline of the shape is moved out by that all the way, in where it is under 0. The pieces
 * are of the groups [BEVEL_START], [BEVEL_SIDES] and [BEVEL_END]
 */
fun bevelProfile(height: Double, end: List<Vector2>? = null, start: List<Vector2>? = null, segments: Int = 1, outline: Double = 0.0): BevelProfile {
    val from = start?.maxOf { it.y } ?: 0.0
    val to = height - (end?.maxOf { it.y } ?: 0.0)
    require(to >= from) { "the bevels are higher than all of it" }
    val points = ArrayList<Vector2>(); val groups = ArrayList<Int>()
    fun add(p: Vector2, group: Int) { val q = Vector2(p.x - outline, p.y); if (points.isEmpty()) points += q else if ((points.last() - q).length > 1e-12) { points += q; groups += group } }
    start?.reversed()?.forEach { add(Vector2(it.x, from - it.y), BEVEL_START) }
    // the sides as far in as the bevels begin, as that of the one there is where there is one only
    val b = end?.first()?.x ?: start?.first()?.x ?: 0.0; val a = start?.first()?.x ?: b
    for (k in 0..segments) (k / segments.toDouble()).let { add(Vector2(a + (b - a) * it, from + (to - from) * it), BEVEL_SIDES) }
    end?.forEach { add(Vector2(it.x, to + it.y), BEVEL_END) }
    return BevelProfile(points, groups)
}

/**
 * a closed profile of the points [section], which need not come round to the first themselves: the section of a
 * ring along the outline of a shape, see [beveled]; x how far in from the outline, y how high. All its pieces of [group]
 */
fun bevelSection(section: List<Vector2>, group: Int = BEVEL_SIDES): BevelProfile =
    (if ((section.first() - section.last()).length < 1e-12) section else section + section.first()).let { BevelProfile(it, List(it.size - 1) { group }) }

// the points of wavefronts, each where it is and how far in from the outline it is, one for all at the same place
private class FrontPoints(val grid: Double) {
    val at = ArrayList<Vector2>(); val inward = ArrayList<Double>()
    private val index = HashMap<Long, IntArray>()
    private fun cell(x: Long, y: Long, z: Long) = x * 73856093L xor y * 19349663L xor z * 83492791L
    fun point(p: Vector2, d: Double): Int {
        // among those of the cells about it, as two that are near each other can be in two cells; cells that share a number only make for more to look at
        val x = kotlin.math.floor(p.x / grid).toLong(); val y = kotlin.math.floor(p.y / grid).toLong(); val z = kotlin.math.floor(d / grid).toLong()
        for (i in -1L..1L) for (j in -1L..1L) for (k in -1L..1L) for (o in index[cell(x + i, y + j, z + k)] ?: continue) {
            if (kotlin.math.abs(at[o].x - p.x) <= grid && kotlin.math.abs(at[o].y - p.y) <= grid && kotlin.math.abs(inward[o] - d) <= grid) return o
        }
        val key = cell(x, y, z)
        index[key] = (index[key] ?: IntArray(0)) + at.size
        at += p; inward += d
        return at.size - 1
    }
}

/*
 * The outline of a shape as it moves in, every edge at the same speed, [loops] going round with the shape to their
 * left: the wavefront of its straight skeleton. Each vertex of it goes straight, where the two edges it is between
 * meet, until an edge between two of them is gone, and the two are one, or one at a hollow corner comes to an edge
 * across from it and splits the front there in two; those events one after another, by when they come. What each
 * edge passes over between two of the [levels], which are how far in and go up from 0, is kept as polygons of
 * points, [strips], that fit each other without gaps, each of one edge; and the front as it is at each level,
 * [fronts], its loops of points, each with the edge that goes on from it. [sign] is 1, or -1 where the loops are
 * those of a shape turned about, and the front so moves out from it: how far in its points are is under 0 then
 */
private class Wavefront(loops: List<List<Vector2>>, val levels: List<Double>, val points: FrontPoints, val sign: Double, size: Double) {
    class Vertex(val p0: Vector2, val t0: Double, val l: Int, val r: Int) {
        var v = Vector2.ZERO; var stuck = false; var reflex = false; var alive = true
        lateinit var prev: Vertex; lateinit var next: Vertex; lateinit var seg: Segment
    }
    // a stretch of the front along the edge e, from a vertex to the next: the points up its two sides so far
    class Segment(val e: Int, var from: Vertex) { val left = ArrayList<Int>(); val right = ArrayList<Int>() }
    class Event(val t: Double, val split: Boolean, val a: Vertex, val b: Vertex?, val e: Int)
    class Piece(val ids: IntArray, val e: Int)

    val q = ArrayList<Vector2>(); val dir = ArrayList<Vector2>(); val normal = ArrayList<Vector2>(); val along = ArrayList<Double>()
    val strips = List(levels.size) { ArrayList<Piece>() }
    val fronts = ArrayList<List<List<Pair<Int, Int>>>>()
    private val live = ArrayList<LinkedHashSet<Segment>>()
    private val alive = LinkedHashSet<Vertex>()
    private val queue = PriorityQueue<Event>(compareBy<Event> { it.t }.thenBy { it.split })
    private var now = 0.0
    private var strip = 0
    private val soon = 1e-9 * size; private val near = 1e-7 * size
    private val last = levels.last()

    init {
        for (loop in loops) {
            val first = q.size; var length = 0.0
            for (i in loop.indices) {
                val d = (loop[(i + 1) % loop.size] - loop[i])
                q += loop[i]; dir += d.normalized; normal += d.normalized.let { Vector2(-it.y, it.x) }; along += length; live += LinkedHashSet<Segment>()
                length += d.length
            }
            val made = loop.indices.map { i -> vertex(loop[i], 0.0, first + (i + loop.size - 1) % loop.size, first + i) }
            for ((i, v) in made.withIndex()) {
                v.prev = made[(i + made.size - 1) % made.size]; v.next = made[(i + 1) % made.size]
                segment(v, points.point(loop[i], 0.0), points.point(loop[(i + 1) % loop.size], 0.0))
            }
        }
        for (v in alive.toList()) { meeting(v); splitting(v) }
        var events = 0
        val most = 200 * q.size + 1000
        for (level in levels) {
            while (true) {
                val event = queue.peek() ?: break
                if (event.t > level + soon) break
                queue.poll()
                if (event.split) split(event) else meet(event)
                check(events++ < most) { "the outline does not come to an end as it moves in: it may cross itself" }
            }
            snapshot(level)
        }
    }

    private fun vertex(p: Vector2, t: Double, l: Int, r: Int) = Vertex(p, t, l, r).also {
        val a = normal[l]; val b = normal[r]
        val det = a.x * b.y - a.y * b.x
        // between two edges that go the same way it goes as they do; between two that go against each other, or all but, it has nowhere to go: they
        // have met, see zip. All but: by less than a twentieth of a degree, where which way they turn is not to be told, and it would go a thousand times as fast as they
        if (a.dot(b) < 0.0 && kotlin.math.abs(det) < 1e-3) it.stuck = true
        else if (kotlin.math.abs(det) < 1e-9) it.v = a
        else it.v = Vector2((b.y - a.y) / det, (a.x - b.x) / det)
        it.reflex = !it.stuck && dir[l].x * dir[r].y - dir[l].y * dir[r].x < -1e-12
        alive += it
    }

    private fun segment(from: Vertex, a: Int, b: Int) = Segment(from.r, from).also { it.left += a; it.right += b; from.seg = it; live[from.r] += it }

    private fun at(v: Vertex, t: Double = now) = v.p0 + v.v * (t - v.t0)
    private fun point(p: Vector2) = points.point(p, sign * now)

    // what a segment has passed over, kept, going round to the left: up its right side, across by way of top where there is one, and down its left side
    private fun close(s: Segment, top: Int? = null) {
        live[s.e] -= s
        val round = ArrayList<Int>()
        for (i in s.right + listOfNotNull(top) + s.left.reversed()) if (round.isEmpty() || round.last() != i) round += i
        while (round.size > 1 && round.first() == round.last()) round.removeAt(round.size - 1)
        if (round.distinct().size >= 3) strips[strip] += Piece(round.toIntArray(), s.e)
    }

    // when the edge from a to the one after it is gone
    private fun meeting(a: Vertex) {
        val b = a.next
        if (b === a) return
        val d = dir[a.r]
        val rate = (b.v - a.v).dot(d)
        if (rate >= -1e-12) return
        val t = now + kotlin.math.max((at(b) - at(a)).dot(d), 0.0) / -rate
        if (t <= last + soon) queue += Event(t, false, a, b, a.r)
    }

    // when a vertex at a hollow corner comes to the line of each edge it is in front of; whether the edge is there then is seen then
    private fun splitting(v: Vertex) {
        if (!v.reflex) return
        val p = at(v)
        for (e in q.indices) {
            if (e == v.l || e == v.r) continue
            val gap = (p - q[e]).dot(normal[e]) - now
            val rate = 1.0 - v.v.dot(normal[e])
            if (gap <= near || rate <= 1e-12) continue
            val t = now + gap / rate
            if (t <= last + soon) queue += Event(t, true, v, null, e)
        }
    }

    private fun small(v: Vertex) = v.next.next === v

    // two edges left that lie on each other: both are done
    private fun finish(u: Vertex) {
        val w = u.next
        val pu = point(at(u)); val pw = point(at(w))
        u.seg.left += pu; u.seg.right += pw; close(u.seg)
        if (w !== u) { w.seg.left += pw; w.seg.right += pu; close(w.seg) }
        u.alive = false; w.alive = false; alive -= u; alive -= w
    }

    private fun meet(event: Event) {
        val a = event.a; val b = event.b!!
        if (!a.alive || !b.alive || a.next !== b) return
        now = kotlin.math.max(now, event.t)
        val place = (at(a) + at(b)) * 0.5
        val p = point(place)
        a.seg.left += p; a.seg.right += p; close(a.seg)
        a.prev.seg.right += p; b.seg.left += p
        val w = vertex(place, now, a.l, b.r)
        w.prev = a.prev; w.next = b.next; w.prev.next = w; w.next.prev = w
        w.seg = b.seg; w.seg.from = w
        a.alive = false; b.alive = false; alive -= a; alive -= b
        settle(w)
    }

    /*
     * a vertex between two edges that go against each other: they have met, and lie on each other from it on, as
     * far as the shorter of the two stretches at it goes. That one is done, and the vertex at its other end is on
     * the longer one: the vertex made there is between what was beyond the shorter and the longer. Gives it
     */
    private fun zip(s: Vertex): Vertex {
        val before = s.prev; val after = s.next
        val ps = point(at(s))
        val made: Vertex
        if ((at(after) - at(s)).length <= (at(before) - at(s)).length) {
            val pn = point(at(after))
            s.seg.left += ps; s.seg.right += pn; close(s.seg)
            before.seg.right += ps; before.seg.right += pn
            after.seg.left += pn
            made = vertex(at(after), now, s.l, after.r)
            made.prev = before; made.next = after.next
            made.seg = after.seg
        } else {
            val pp = point(at(before))
            before.seg.left += pp; before.seg.right += ps; close(before.seg)
            s.seg.left += ps; s.seg.left += pp
            before.prev.seg.right += pp
            made = vertex(at(before), now, before.l, s.r)
            made.prev = before.prev; made.next = after
            made.seg = s.seg
        }
        made.seg.from = made; made.prev.next = made; made.next.prev = made
        for (gone in listOf(s, if (made.next === after) before else after)) { gone.alive = false; alive -= gone }
        return made
    }

    // a vertex just made, put in order: the last two edges of what is gone done, edges that lie on each other done, a vertex at the place of the one next to it and not parting from it made one with it; then when it meets what is told
    private fun settle(made: Vertex) {
        var v = made
        while (v.alive) {
            if (small(v)) { finish(v); return }
            if (v.stuck) { v = zip(v); continue }
            for ((c, d) in listOf(v.prev to v, v to v.next)) {
                if (!c.stuck && !d.stuck && (at(d) - at(c)).length <= near && (d.v - c.v).dot(dir[c.r]) <= 1e-9) { meet(Event(now, false, c, d, c.r)); return }
            }
            meeting(v.prev); meeting(v); splitting(v)
            return
        }
    }

    private fun split(event: Event) {
        val v = event.a; val e = event.e
        if (!v.alive) return
        val t = kotlin.math.max(now, event.t)
        val x = at(v, t)
        // the stretch of the edge that is there, the one it is furthest inside of
        var best: Segment? = null; var room = -near
        for (s in live[e]) {
            val a = at(s.from, t); val b = at(s.from.next, t)
            val along = (x - a).dot(dir[e])
            val inside = kotlin.math.min(along, (b - a).dot(dir[e]) - along)
            if (inside >= room) { room = inside; best = s }
        }
        val s = best ?: return
        now = t
        val a = s.from; val b = a.next
        val p = point(x); val pa = point(at(a)); val pb = point(at(b))
        s.left += pa; a.prev.seg.right += pa
        s.right += pb; b.seg.left += pb
        close(s, p)
        v.prev.seg.right += p; v.seg.left += p
        // the one between the edge and what went on from the vertex, and the one between what came to it and the edge
        val one = vertex(x, now, e, v.r); val two = vertex(x, now, v.l, e)
        val before = v.prev; val after = v.next
        one.seg = v.seg; one.seg.from = one
        segment(a, pa, p)
        segment(two, p, pb)
        a.next = one; one.prev = a; one.next = after; after.prev = one
        before.next = two; two.prev = before; two.next = b; b.prev = two
        v.alive = false; alive -= v
        // where it came to an end of the stretch, a vertex and not an edge, nothing of the edge is between the two there: they are one
        val atStart = (at(a) - x).length <= near; val atEnd = (at(b) - x).length <= near
        if (atStart && one.alive && a.alive && a.next === one && !small(one)) meet(Event(now, false, a, one, e))
        if (atEnd && two.alive && b.alive && two.next === b && !small(two)) meet(Event(now, false, two, b, e))
        settle(one); settle(two)
    }

    // the front as it is at a level: what every segment has passed over is kept, and each begins anew there
    private fun snapshot(level: Double) {
        now = kotlin.math.max(now, level)
        val here = alive.associateWith { points.point(at(it), sign * level) }
        val loops = ArrayList<List<Pair<Int, Int>>>(); val seen = HashSet<Vertex>()
        for (first in alive) {
            if (first in seen) continue
            val loop = ArrayList<Pair<Int, Int>>()
            var v = first
            do { seen += v; loop += here.getValue(v) to v.r; v = v.next } while (v !== first)
            loops += loop
        }
        for (v in alive) {
            val s = v.seg
            s.left += here.getValue(v); s.right += here.getValue(v.next)
            close(s)
            segment(v, here.getValue(v), here.getValue(v.next))
        }
        if (fronts.isNotEmpty()) strip++
        fronts += loops
    }

    /** how far along its loop a point of the edge [e] is */
    fun alongOf(e: Int, p: Vector2) = along[e] + (p - q[e]).dot(dir[e])
}

private fun areaOf(loop: List<Vector2>) = loop.indices.sumOf { loop[it].x * loop[(it + 1) % loop.size].y - loop[it].y * loop[(it + 1) % loop.size].x } / 2.0

private fun insideOf(p: Vector2, loop: List<Vector2>): Boolean {
    var inside = false
    for (i in loop.indices) {
        val a = loop[i]; val b = loop[(i + 1) % loop.size]
        if ((a.y > p.y) != (b.y > p.y) && p.x < a.x + (p.y - a.y) / (b.y - a.y) * (b.x - a.x)) inside = !inside
    }
    return inside
}

// the loops of a shape, each without points twice after each other, going round with the shape to its left: to the left those that are in none or in two of the others, to the right the holes
private fun orientedLoops(outlines: List<List<Vector2>>): List<List<Vector2>> {
    val clean = outlines.map { loop -> loop.filterIndexed { i, p -> (p - loop[(i + 1) % loop.size]).length > 1e-12 } }.filter { it.size >= 3 }
    return clean.mapIndexed { i, loop ->
        val hole = clean.indices.count { it != i && insideOf(loop[0], clean[it]) } % 2 == 1
        if ((areaOf(loop) < 0.0) != hole) loop.reversed() else loop
    }
}

// loops of a front as the outlines of faces: those that go round to the left each with the holes that lie in it
private fun nested(loops: List<List<Int>>, at: (Int) -> Vector2): List<List<List<Int>>> {
    val flat = loops.map { loop -> loop.map(at) }
    val areas = flat.map { areaOf(it) }
    val outer = loops.indices.filter { areas[it] > 0.0 }
    val holes = outer.associateWith { ArrayList<Int>() }
    for (h in loops.indices) if (areas[h] < 0.0) outer.filter { insideOf(flat[h][0], flat[it]) }.minByOrNull { areas[it] }?.let { holes.getValue(it) += h }
    return outer.map { o -> listOf(loops[o]) + holes.getValue(o).map { loops[it] } }
}

// what a profile makes of a shape: its vertices, its faces, each its loops, with their texture coordinates and groups; and of each point of each loop given the vertex at the start of the profile, or -1
private class BeveledParts(val positions: List<Vector3>, val polygons: List<List<IntArray>>, val coords: List<List<List<Vector2>>>, val groups: List<Int>, val rim: List<List<Int>>)

private fun beveledParts(outlines: List<List<Vector2>>, profile: BevelProfile, startCap: Boolean, endCap: Boolean): BeveledParts {
    require(profile.points.size >= 2) { "a profile of two points or more" }
    // a profile that comes round to where it began is the section of a ring along the outline, with nothing to close: it is to go round to the right, as one with caps does from its start by way of its sides to its end
    val closed = profile.points.size > 3 && (profile.points.first() - profile.points.last()).length < 1e-12
    val turnedRound = closed && areaOf(profile.points.dropLast(1)) > 0.0
    val line = if (turnedRound) profile.points.reversed() else profile.points
    val groupOf = if (turnedRound) profile.groups.reversed() else profile.groups
    fun tagOf(i: Int) = if (closed && i == line.size - 1) 0 else i
    val low = Vector2(outlines.minOf { l -> l.minOf { it.x } }, outlines.minOf { l -> l.minOf { it.y } })
    val high = Vector2(outlines.maxOf { l -> l.maxOf { it.x } }, outlines.maxOf { l -> l.maxOf { it.y } })
    val size = (high - low).length
    val points = FrontPoints(1e-8 * size)
    // as far in as a level: by no more than points are one by, and a little
    val same = 3e-8 * size
    fun levelsOf(values: List<Double>) = (listOf(0.0) + values.sorted()).fold(ArrayList<Double>()) { all, d -> if (all.isEmpty() || d - all.last() > same) all += d; all }
    val inner = Wavefront(outlines, levelsOf(line.filter { it.x > 0.0 }.map { it.x }), points, 1.0, size)
    val outer = if (line.any { it.x < -same }) Wavefront(outlines.map { it.reversed() }, levelsOf(line.filter { it.x < 0.0 }.map { -it.x }), points, -1.0, size) else null
    fun frontOf(d: Double) = if (d < -same) outer!! else inner
    fun levelOf(front: Wavefront, d: Double) = front.levels.indexOfFirst { kotlin.math.abs(it - kotlin.math.abs(d)) <= same }

    val positions = ArrayList<Vector3>(); val polygons = ArrayList<List<IntArray>>(); val coords = ArrayList<List<List<Vector2>>>(); val groups = ArrayList<Int>()
    val vertices = HashMap<Pair<Int, Int>, Int>()
    fun vertex(p: Int, tag: Int, z: Double) = vertices.getOrPut(p to tag) { positions.size.also { positions += Vector3(points.at[p].x, points.at[p].y, z) } }
    // how far along the profile each of its points is, for the texture
    val up = line.indices.runningFold(0.0) { sum, i -> if (i == 0) 0.0 else sum + (line[i] - line[i - 1]).length }.drop(1)
    fun face(loop: List<Pair<Int, Vector2>>, group: Int, turned: Boolean) {
        val round = ArrayList<Pair<Int, Vector2>>()
        for (c in loop) if (round.isEmpty() || round.last().first != c.first) round += c
        while (round.size > 1 && round.first().first == round.last().first) round.removeAt(round.size - 1)
        if (round.map { it.first }.distinct().size < 3) return
        if (turned) round.reverse()
        polygons += listOf(IntArray(round.size) { round[it].first }); coords += listOf(round.map { it.second }); groups += group
    }

    for (i in 0 until line.size - 1) {
        val a = line[i]; val b = line[i + 1]
        val group = groupOf[i]
        if (kotlin.math.abs(b.x - a.x) <= same) {
            // straight up or down: a wall on the front as it is there, which faces out where it goes up and in where it goes down as it is made
            if (kotlin.math.abs(b.y - a.y) <= 1e-12) continue
            val front = frontOf(a.x)
            val level = levelOf(front, a.x)
            for (loop in front.fronts[level]) for (k in loop.indices) {
                val (p, e) = loop[k]; val r = loop[(k + 1) % loop.size].first
                val s = front.alongOf(e, points.at[p]); val t = front.alongOf(e, points.at[r])
                face(listOf(vertex(p, i, a.y) to Vector2(s, up[i]), vertex(r, i, a.y) to Vector2(t, up[i]), vertex(r, tagOf(i + 1), b.y) to Vector2(t, up[i + 1]), vertex(p, tagOf(i + 1), b.y) to Vector2(s, up[i + 1])),
                    group, front === outer)
            }
            continue
        }
        // in or out: what the front passes over between the two, as high at each point as the profile is where the front is that far in
        val parts = if (a.x * b.x < 0.0 && kotlin.math.abs(a.x) > same && kotlin.math.abs(b.x) > same) listOf(a.x to 0.0, 0.0 to b.x) else listOf(a.x to b.x)
        for ((from, to) in parts) {
            val front = frontOf(if (kotlin.math.abs(from) > same) from else to)
            val levels = listOf(levelOf(front, from), levelOf(front, to)).sorted()
            for (strip in levels[0] until levels[1]) for (piece in front.strips[strip]) {
                face(piece.ids.map { p ->
                    val d = points.inward[p]
                    val part = ((d - a.x) / (b.x - a.x)).coerceIn(0.0, 1.0)
                    val tag = if (kotlin.math.abs(d - a.x) <= same) i else if (kotlin.math.abs(d - b.x) <= same) tagOf(i + 1) else -(i + 1)
                    vertex(p, tag, a.y + (b.y - a.y) * part) to Vector2(front.alongOf(piece.e, points.at[p]), up[i] + (up[i + 1] - up[i]) * part)
                }, group, b.x < a.x)
            }
        }
    }
    // the caps: what is within the front at the start and at the end of the profile, the first facing down and the last up
    for ((i, on) in listOf(0 to startCap, line.size - 1 to endCap)) {
        if (!on || closed) continue
        val front = frontOf(line[i].x)
        val loops = front.fronts[levelOf(front, line[i].x)].map { loop -> loop.map { it.first }.let { if (front === outer) it.reversed() else it } }
            .map { loop -> loop.filterIndexed { k, p -> p != loop[(k + 1) % loop.size] } }.filter { it.size >= 3 }
        for (shape in nested(loops) { points.at[it] }) {
            val turned = shape.map { if (i == 0) it.reversed() else it }
            polygons += turned.map { loop -> IntArray(loop.size) { vertex(loop[it], i, line[i].y) } }
            coords += turned.map { loop -> loop.map { points.at[it] } }
            groups += if (i == 0) BEVEL_START_CAP else BEVEL_END_CAP
        }
    }
    val rim = outlines.map { loop -> loop.map { vertices[points.point(it, 0.0) to 0] ?: -1 } }
    return BeveledParts(positions, polygons, coords, groups, rim)
}

/**
 * a solid of a flat shape, by a [profile], as the Bevel Profile modifier of 3ds Max makes one: the shape of
 * [outlines], each a loop of points, those inside another its holes, whichever way round they go, in the plane of
 * x and y; and the solid what its outline passes over as it is moved in by as much as the profile says at each
 * height, or out where that is under 0, and lifted that high along z. Its outline is moved as the edges of the
 * shape themselves are, each by the same distance: one that gets no room is gone further in, a part that gets too
 * narrow comes to a ridge and ends, and what hangs together by it comes apart; where it is moved out, parts that
 * meet become one. So no side goes through another, however far in the profile goes, and one that goes in further
 * than the shape is wide makes a roof of it. Closed below with [startCap] and above with [endCap], each what is
 * within the outline there, with its holes. Its faces are of the groups [BEVEL_START_CAP] and [BEVEL_END_CAP] and
 * of those of the pieces of the profile; its texture goes along the outline and up the profile, a meter of it a
 * meter of the solid, and lies flat on the caps. The outline is not to cross itself.
 *
 * A profile that comes round to its first point is not the side of a solid but the section of a ring: what is
 * made is that section taken along the outline, hollow within it, as a frame about a picture or a tube bent to the
 * shape, with no caps; whichever way round the profile goes
 */
fun HalfEdgeMesh.Companion.beveled(outlines: List<List<Vector2>>, profile: BevelProfile, startCap: Boolean = true, endCap: Boolean = true): HalfEdgeMesh {
    val parts = beveledParts(orientedLoops(outlines), profile, startCap, endCap)
    return ofLoops(parts.positions, parts.polygons, parts.coords, parts.groups)
}

// what is left of what lies to the left of loops, the outlines of one part of the plane, which may come to a point more than once and run back along themselves, when they are moved in by distance: its loops. For a thing as large as size
internal fun movedIn(loops: List<List<Vector2>>, distance: Double, size: Double): List<List<Vector2>> {
    val points = FrontPoints(1e-8 * size)
    return Wavefront(loops, listOf(0.0, distance), points, 1.0, size).fronts[1].map { front -> front.map { it.first } }
        .map { l -> l.filterIndexed { k, p -> p != l[(k + 1) % l.size] } }.filter { it.size >= 3 }.map { l -> l.map { points.at[it] } }
}

/** the loops of [shape] as [beveled] takes them: its contours, their curves as straight pieces no further from them than [tolerance] */
fun outlinesOf(shape: org.openrndr.shape.Shape, tolerance: Double = 0.5): List<List<Vector2>> = shape.contours.map { it.adaptivePositions(tolerance) }

/**
 * the outline of the shape of [outlines] moved in by [distance], or out where that is under 0, as the edges of the
 * shape themselves are, see [beveled]: its loops, those of holes going round the other way, none where nothing is
 * left of it
 */
fun offsetOutlines(outlines: List<List<Vector2>>, distance: Double): List<List<Vector2>> {
    val loops = orientedLoops(outlines)
    val size = (Vector2(loops.maxOf { l -> l.maxOf { it.x } }, loops.maxOf { l -> l.maxOf { it.y } }) - Vector2(loops.minOf { l -> l.minOf { it.x } }, loops.minOf { l -> l.minOf { it.y } })).length
    val points = FrontPoints(1e-8 * size)
    if (kotlin.math.abs(distance) <= 1e-9 * size) return loops
    val front = Wavefront(if (distance < 0.0) loops.map { it.reversed() } else loops, listOf(0.0, kotlin.math.abs(distance)), points, if (distance < 0.0) -1.0 else 1.0, size)
    return front.fronts[1].map { loop -> loop.map { it.first }.let { if (distance < 0.0) it.reversed() else it } }
        .map { loop -> loop.filterIndexed { k, p -> p != loop[(k + 1) % loop.size] } }.filter { it.size >= 3 }.map { loop -> loop.map { points.at[it] } }
}

/**
 * the faces of [region], which lie in one plane, made what a [profile] makes of their outline, see [beveled], in
 * place of them: the profile begins at the outline as it is, at 0 in and 0 high, and goes up along the normal of
 * the region; its end is closed with [endCap]. This is made anew for it: its faces have other numbers after, those
 * that stay in the order they were in and what is made after them. Gives the faces made
 */
fun HalfEdgeMesh.extrudeProfile(region: Collection<Int>, profile: BevelProfile, endCap: Boolean = true): List<Int> {
    require(profile.points.first().length < 1e-12) { "a profile that begins at 0 in and 0 high" }
    val inside = region.toHashSet()
    val normal = region.fold(Vector3.ZERO) { sum, f -> sum + faceNormal(f) }.normalized
    val u = (if (kotlin.math.abs(normal.x) < 0.9) Vector3.UNIT_X else Vector3.UNIT_Y).cross(normal).normalized
    val v = normal.cross(u)
    // the loops of its outline, by the half-edges of the region along it, each to the one that goes on from its end
    val rim = region.flatMap { faceEdges(it) }.filter { face[twin(it)] !in inside }
    val from = rim.associateBy { origin[it] }
    require(from.size == rim.size) { "a region that does not meet itself at a vertex" }
    val left = rim.toMutableSet(); val loops = ArrayList<List<Int>>()
    while (left.isNotEmpty()) {
        val loop = ArrayList<Int>()
        var h = left.first()
        while (left.remove(h)) { loop += origin[h]; h = from.getValue(target(h)) }
        loops += loop
    }
    val at = position(loops[0][0])
    val flat = loops.map { loop -> loop.map { (position(it) - at).let { p -> Vector2(p.dot(u), p.dot(v)) } } }
    val parts = beveledParts(flat, profile, false, endCap)
    // the vertices made, but for those at the start of the profile, which are those of the outline
    val number = IntArray(parts.positions.size) { -1 }
    for ((l, loop) in parts.rim.withIndex()) for ((i, made) in loop.withIndex()) if (made >= 0) number[made] = loops[l][i]
    val kept = vertexList
    val index = IntArray(vertices) { -1 }.also { for ((i, w) in kept.withIndex()) it[w] = i }
    val places = kept.map { position(it) }.toMutableList(); val sources = kept.toMutableList()
    for (i in number.indices) {
        if (number[i] >= 0) { number[i] = index[number[i]]; continue }
        number[i] = places.size
        places += parts.positions[i].let { at + u * it.x + v * it.y + normal * it.z }; sources += loops[0][0]
    }
    val stay = faceList.filter { it !in inside }
    val order = parts.polygons.map { face -> HalfEdgeMesh.bridged(face.map { loop -> loop.map { parts.positions[it] } }) }
    val made = parts.polygons.indices.map { f -> order[f].map { (l, i) -> number[parts.polygons[f][l][i]] }.toIntArray() }
    val paint = colors?.let { meanColor(region.flatMap { faceVertices(it) }).let { mean -> kept.map { w -> color(w) } + List(places.size - kept.size) { mean } } }
    replaceBy(HalfEdgeMesh.of(places, stay.map { f -> faceEdges(f).map { index[origin[it]] }.toIntArray() } + made,
        texCoords?.let { stay.map { f -> faceEdges(f).map { texCoord(it) } } + parts.polygons.indices.map { f -> order[f].map { (l, i) -> parts.coords[f][l][i] } } },
        stay.map { groups[it] } + parts.groups, colors = paint, layersOf = this, vertexOf = sources, faceOf = stay + List(made.size) { region.first() }))
    return (stay.size until stay.size + made.size).toList()
}
