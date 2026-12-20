import kotlinx.coroutines.runBlocking
import org.openrndr.application
import org.openrndr.color.ColorRGBa
import org.openrndr.extra.force2d.*
import org.openrndr.extra.noise.scatter
import org.openrndr.math.Vector2
import org.openrndr.shape.Circle

/**
 * This demo creates a particle simulation.
 *
 * It starts by creating a collection of `Vector2`s using the
 * `Rectangle.scatter` method, then converts them into
 * a body of particles by calling [pointsToBody].
 *
 * The particles are affected by
 * [gravity](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-gravity-force/index.html),
 * a [nodeCollisionConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-collision-constraint/index.html)
 * that makes them bump into each other,
 * and a [nodeCircleConstraint](https://orx.openrndr.org/orx-force-2d/org.openrndr.extra.force2d/-node-circle-constraint/index.html)
 * which pulls them onto the outline of a circle.
 *
 * Try increasing the `compliance` value of the node-circle constraint to relax it,
 * giving some priority to gravity. If, on the other hand, you lower that value,
 * the particles are strictly placed on the outline of the circle.
 */
fun main() {
    application {
        configure {
            width = 720
            height = 720
        }
        program {
            val sim = ForceSimulation()
            val gravity = GravityForce()

            val pts = drawer.bounds.scatter(20.0)
            val body = pointsToBody(pts, radius = 10.0) {
                gravity(gravity)
                nodeCollisionConstraint {
                    compliance = 1E-3
                }
                nodeCircleConstraint {
                    compliance = 1.0
                    circle = { Circle(360.0, 360.0, 300.0) }
                }
            }
            sim.bodies.add(body)

            // For a better README.md screenshot
            gravity.gravity = Vector2(-250.0)
            repeat(35) { sim.simulate(1.0 / 60.0, 10) }

            extend {
                gravity.gravity = (mouse.position - drawer.bounds.center) * 1.0

                drawer.clear(ColorRGBa.PINK)
                runBlocking {
                    sim.simulate(1.0 / 60.0, 10)
                }
                val circles = sim.bodies[0].nodes.map { it.position }
                drawer.circles(circles, 10.0)
            }
        }
    }
}