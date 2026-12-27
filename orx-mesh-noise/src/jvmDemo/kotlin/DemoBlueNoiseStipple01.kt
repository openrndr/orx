import org.openrndr.WindowMultisample
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.color.Linearity
import org.openrndr.draw.isolated
import org.openrndr.draw.loadImage
import org.openrndr.extra.mesh.noise.blueNoise
import org.openrndr.extra.mesh.noise.tiledBlueNoise
import org.openrndr.math.Vector2
import org.openrndr.shape.Rectangle
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Stippling an image with blue noise by sample elimination: at the top left the image, then the same in black dots
 * twice, many where it is dark and few where it is light, none crowding another, made in two ways; each a square of
 * it about the cheetah, as large as it is. At the bottom right the whole image, smaller, the square drawn on it.
 *
 * At the top right, by the order of [tiledBlueNoise], in which every first part of its positions is spread as blue
 * noise too. Laid over the image in tiles, the one of rank `i` of `n` is kept where the density the image asks for is
 * more than `i / n` of the most: where it asks for half, the first half of the positions are kept.
 *
 * At the bottom left, by [org.openrndr.shape.Rectangle.blueNoise] with that density: the positions are thrown as many as it
 * says and kept apart by as much as there are of them there, so that they are spread evenly also where it changes, as
 * along the spots.
 *
 * The density is that of dots which cover as much of the paper as the image is dark: dark by the luminance of its
 * light, linear, which is what the eye averages over the dots, the light and the dark of the image, but for a few,
 * stretched to the paper and to dots that just touch. Dots of blue noise hardly overlap, so that n of radius r in a
 * pixel cover n π r² of it. The darkness is first sharpened, so that the spots keep their edges, and then blurred by a
 * pixel or so, about as far as dots are apart where it is darkest, so that a single pixel does not decide where a dot
 * goes; and it is read between the pixels.
 *
 * Matched so, the grass is nearly as dark as the spots of the cheetah, as it is in the light of the image. A contrast
 * curve, the darkness to a [contrast] power, lightens what is half dark more than what is darkest, so that the spots
 * stand out from the grass; at 1 the dots match the image.
 */
fun main() = application {
    configure {
        width = 720
        height = 720
        multisample = WindowMultisample.SampleCount(4)
    }
    program {
        val image = loadImage("demo-data/images/image-001.png")
        image.shadow.download()
        val w = image.width
        val h = image.height

        // the image holds the numbers of sRGB, whatever its shadow says
        val luminance = DoubleArray(w * h) { image.shadow[it % w, it / w].copy(linearity = Linearity.SRGB).luminance }
        val sorted = luminance.sorted()
        val light = sorted[sorted.size * 98 / 100]
        val dark = sorted[sorted.size * 2 / 100]

        // how much of the paper the dots cover where they touch, packed hexagonally, and their radius
        val most = PI / (2.0 * sqrt(3.0))
        val radius = 1.0

        // [values] blurred by a gaussian of [sigma] pixels, along the rows and then along the columns
        fun blurred(values: DoubleArray, sigma: Double): DoubleArray {
            val k = ceil(3.0 * sigma).toInt()
            val g = DoubleArray(2 * k + 1) { exp(-(it - k) * (it - k) / (2.0 * sigma * sigma)) }
            val kernel = g.map { it / g.sum() }
            fun pass(from: DoubleArray, along: Int, across: Int, at: (Int, Int) -> Int) = DoubleArray(w * h).also { to ->
                for (j in 0 until across) for (i in 0 until along) {
                    var sum = 0.0
                    for (o in -k..k) sum += kernel[o + k] * from[at((i + o).coerceIn(0, along - 1), j)]
                    to[at(i, j)] = sum
                }
            }
            return pass(pass(values, w, h) { x, y -> y * w + x }, h, w) { y, x -> y * w + x }
        }

        // above 1 the half dark lighter, so that the darkest stands out; 1 to match the image
        val contrast = 2.2
        val covered = DoubleArray(w * h) { ((light - luminance[it]) / (light - dark)).coerceIn(0.0, 1.0).pow(contrast) }
        val wide = blurred(covered, 4.0)
        val sharpened = DoubleArray(w * h) { (covered[it] + 0.6 * (covered[it] - wide[it])).coerceIn(0.0, 1.0) }
        val coverage = blurred(sharpened, 1.0)

        // the dots in a pixel for the coverage, read between the pixels
        val densest = most / (PI * radius * radius)
        fun density(p: Vector2): Double {
            val x = (p.x - 0.5).coerceIn(0.0, w - 1.0)
            val y = (p.y - 0.5).coerceIn(0.0, h - 1.0)
            val x0 = floor(x).toInt().coerceAtMost(w - 2)
            val y0 = floor(y).toInt().coerceAtMost(h - 2)
            val fx = x - x0
            val fy = y - y0
            fun c(i: Int, j: Int) = coverage[j * w + i]
            return ((c(x0, y0) * (1 - fx) + c(x0 + 1, y0) * fx) * (1 - fy) + (c(x0, y0 + 1) * (1 - fx) + c(x0 + 1, y0 + 1) * fx) * fy) * densest
        }
        val count = (coverage.sum() * densest).toInt()

        // tiles of 160 pixels, each with the same positions, as many as where it is darkest
        val tile = 160.0
        val positions = tiledBlueNoise((densest * tile * tile).toInt(), random = Random(0))
        val ranked = mutableListOf<Vector2>()
        for (ty in 0 until (h / tile).toInt()) for (tx in 0 until (w / tile).toInt()) {
            for ((i, p) in positions.withIndex()) {
                val at = (p + Vector2(tx.toDouble(), ty.toDouble())) * tile
                if (density(at) / densest > i.toDouble() / positions.size) ranked += at
            }
        }

        val weighted = image.bounds.blueNoise(count, random = Random(0), density = ::density)

        // a square as large as a corner of the window, about the cheetah
        val square = Rectangle(140.0, 60.0, 360.0, 360.0)

        extend {
            drawer.clear(ColorRGBa.WHITE)
            // the image and the dots, each in a corner of the window, the square of them in it
            for ((i, dots) in listOf(null, ranked, weighted).withIndex()) drawer.isolated {
                val corner = Vector2((i % 2) * 360.0, (i / 2) * 360.0)
                drawStyle.clip = Rectangle(corner, 360.0, 360.0)
                translate(corner - square.corner)
                if (dots == null) image(image) else {
                    fill = ColorRGBa.BLACK
                    stroke = null
                    circles(dots, radius)
                }
            }
            // the whole image, to fit the last corner, and the square on it
            val small = Rectangle(360.0, 360.0 + (360.0 - h * 360.0 / w) / 2.0, 360.0, h * 360.0 / w)
            drawer.image(image, small.x, small.y, small.width, small.height)
            drawer.fill = null
            drawer.stroke = ColorRGBa.WHITE
            drawer.rectangle(square.corner * (360.0 / w) + small.corner, 360.0 * 360.0 / w, 360.0 * 360.0 / w)
        }
    }
}
