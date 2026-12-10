package splines

import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.draw.isolated
import org.openrndr.draw.loadFont
import org.openrndr.extra.noise.scatter
import org.openrndr.extra.noise.shapes.uniform
import org.openrndr.extra.shapes.arcer.arcer
import org.openrndr.extra.shapes.biarc.biarcs
import org.openrndr.extra.shapes.clothoid.clothoids
import org.openrndr.extra.shapes.elastica.elastica
import org.openrndr.extra.shapes.hobbycurve.hobbyCurve
import org.openrndr.extra.shapes.kcurve.kCurve
import org.openrndr.extra.shapes.mvc.minimumVariationCurve
import org.openrndr.extra.shapes.operators.filletCorners
import org.openrndr.extra.shapes.ph.phQuintics
import org.openrndr.extra.shapes.primitives.grid
import org.openrndr.extra.shapes.simplify.chaikinSmooth
import org.openrndr.extra.shapes.splines.catmullRom
import org.openrndr.extra.shapes.splines.circleSpline
import org.openrndr.extra.shapes.splines.interpolatingBSpline
import org.openrndr.extra.shapes.splines.kochanekBartels
import org.openrndr.extra.shapes.splines.toContour
import org.openrndr.math.Vector2
import org.openrndr.shape.Rectangle
import org.openrndr.shape.ShapeContour
import kotlin.math.atan2
import kotlin.random.Random

/**
 * Compares the methods in orx-shapes that create a smooth closed curve from a list of points.
 *
 * Random points are generated in the first tile, at least 25 pixels apart, and sorted
 * by angle around the center of the tile, to avoid self-intersections. The same points, moved
 * to each of the other tiles, are then turned into curves using a different method per tile.
 *
 * Notice how some curves stay close to the polygon, while others swing
 * wider to keep their curvature smooth. Curves that leave their tile are clipped.
 * Curves through the points: Hobby, Catmull-Rom, B-spline, Kochanek-Bartels,
 * circle spline, clothoids, elastica, minimum variation, κ-curve, PH quintics.
 * Curves made of circular arcs: arcer and biarcs.
 * Note that when the number of points is even, the `arcer` curve sometimes has a kink at the
 * first point: each of its arcs mirrors its entry direction in its chord, and with an even
 * number of arcs no start direction makes the curve arrive back in that same direction,
 * unless the points happen to allow it.
 * Curves that do not pass through the points: Chaikin smoothing.
 * Curves that keep the straight lines and round the corners: fillet corners.
 *
 * Click the mouse to generate a new set of points.
 */
fun main() = application {
    configure {
        width = 720
        height = 900
    }
    program {
        val font = loadFont("demo-data/fonts/IBMPlexMono-Regular.ttf", 14.0)
        val points = mutableListOf<Vector2>()
        val tiles = drawer.bounds.grid(3, 5).flatten()
        val area = tiles.first()

        fun curves(seed: Int): List<Pair<String, ShapeContour>> {
            points.clear()
            points.addAll(area.offsetEdges(-40.0).scatter(25.0, random = Random(seed)))
            points.sortBy { atan2(it.y - area.center.y, it.x - area.center.x) }
            return listOf(
                "points" to ShapeContour.fromPoints(points, closed = true),
                "hobbyCurve" to hobbyCurve(points, closed = true),
                "catmullRom" to points.catmullRom(closed = true).toContour(),
                "interpolatingBSpline" to points.interpolatingBSpline(closed = true).toContour(),
                "kochanekBartels" to points.kochanekBartels(closed = true, tension = 0.5),
                "circleSpline" to points.circleSpline(closed = true),
                "arcer" to points.arcer(closed = true),
                "biarcs" to points.biarcs(closed = true),
                "clothoids" to points.clothoids(closed = true),
                "elastica" to points.elastica(closed = true),
                "minimumVariationCurve" to points.minimumVariationCurve(closed = true),
                "kCurve" to points.kCurve(closed = true),
                "phQuintics" to points.phQuintics(closed = true),
                "filletCorners" to points.filletCorners(20.0, closed = true),
                "chaikinSmooth" to ShapeContour.fromPoints(
                    chaikinSmooth(points, iterations = 4, closed = true), closed = true
                )
            )
        }

        var seed = 0
        var current = curves(seed)
        mouse.buttonDown.listen {
            seed++
            current = curves(seed)
        }

        extend {
            drawer.clear(ColorRGBa.WHITE)
            drawer.fontMap = font
            current.forEachIndexed { i, (name, contour) ->
                val tile = tiles[i]
                val offset = tile.corner - area.corner

                drawer.isolated {
                    // some curves swing far out: keep them inside their tile
                    drawer.drawStyle.clip = tile
                    drawer.translate(offset)

                    // the polygon through the points, for reference
                    drawer.stroke = ColorRGBa.GRAY.opacify(0.4)
                    drawer.strokeWeight = 1.0
                    drawer.lineLoop(points)

                    drawer.stroke = ColorRGBa.BLACK
                    drawer.strokeWeight = 2.0
                    drawer.fill = null
                    drawer.contour(contour)

                    drawer.stroke = null
                    drawer.fill = ColorRGBa.PINK
                    drawer.circles(points, 4.0)
                }

                drawer.fill = ColorRGBa.BLACK
                drawer.text(name, tile.x + 8.0, tile.y + 18.0)
            }

            // tile borders
            drawer.fill = null
            drawer.stroke = ColorRGBa.GRAY.opacify(0.2)
            drawer.strokeWeight = 1.0
            drawer.rectangles(tiles)
        }
    }
}
