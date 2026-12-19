package org.openrndr.extra.math.rbf

import org.openrndr.extra.math.matrix.Matrix
import org.openrndr.extra.math.matrix.columnMean
import org.openrndr.extra.math.matrix.minus
import org.openrndr.extra.math.matrix.solveCholesky
import org.openrndr.math.EuclideanVector
import org.openrndr.math.Vector2
import org.openrndr.math.Vector3
import org.openrndr.math.Vector4
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

typealias Rbf = (Double) -> Double

/**
 * Creates a Gaussian radial basis function (RBF) with the given scale.
 *
 * The RBF takes the squared distance `d` as input and returns `exp(-scale^2 * d)`: 1 at distance 0,
 * falling smoothly towards 0 further away. At distance `1 / scale` it has dropped to 1/e, about 37%.
 *
 * @param scale The inverse of the distance at which the RBF drops to about 37%. Larger values give
 *              narrower bumps that fall off faster; smaller values give wider, gentler ones.
 *              One divided by the typical distance between points is a good starting value.
 * @return A function that takes a squared distance and returns the value of the Gaussian RBF there.
 */
fun rbfGaussian(scale: Double): Rbf {
    val scale2 = scale * scale
    return { d ->
        exp(-d * scale2)
    }
}

/**
 * Creates the derivative of the Gaussian radial basis function, see [rbfGaussian].
 *
 * Like the radial basis function itself, the derivative takes the squared distance `d` as input,
 * and it is the derivative with respect to that squared distance: `-scale^2 * exp(-scale^2 * d)`.
 * Pass it as `rbfDerivative` together with an `rbf` created with the same `scale`.
 *
 * @param scale The same scale as passed to [rbfGaussian].
 * @return A function that takes a squared distance and returns the derivative of the Gaussian RBF there.
 */
fun rbfGaussianDerivative(scale: Double): Rbf {
    val scale2 = scale * scale
    return { d ->
        -scale2 * exp(-d * scale2)
    }
}

/**
 * Radial basis function (RBF) using the inverse quadratic formula.
 *
 * Creates an RBF that calculates the inverse quadratic function based on the given scale.
 *
 * @param scale A scaling factor that determines the influence range of the RBF.
 * @return A lambda function representing the inverse quadratic RBF.
 */
fun rbfInverseQuadratic(scale: Double): Rbf {
    val scale2 = scale * scale
    return { d ->
        1.0 / (1.0 + d * scale2)
    }
}

/**
 * Creates the derivative of the inverse quadratic radial basis function, see [rbfInverseQuadratic].
 *
 * Like the radial basis function itself, the derivative takes the squared distance `d` as input,
 * and it is the derivative with respect to that squared distance: `-scale^2 / (1 + scale^2 * d)^2`.
 * Pass it as `rbfDerivative` together with an `rbf` created with the same `scale`.
 *
 * @param scale The same scale as passed to [rbfInverseQuadratic].
 * @return A function that takes a squared distance and returns the derivative of the inverse quadratic RBF there.
 */
fun rbfInverseQuadraticDerivative(scale: Double): Rbf {
    val scale2 = scale * scale
    return { d ->
        val dn = (scale2 * d + 1)
        -scale2 / (dn * dn)
    }
}

/**
 * Generates a radial basis function (RBF) using the inverse multiquadratic kernel.
 *
 * @param scale The scaling factor that influences the spread and shape of the RBF.
 * @return A function representing the inverse multiquadratic RBF, which computes the value
 *         based on the given squared distance.
 */
fun rbfInverseMultiQuadratic(scale: Double): Rbf {
    val scale2 = scale * scale
    return { d ->
        1.0 / sqrt(1.0 + d * scale2)
    }
}

/**
 * Creates the derivative of the inverse multiquadratic radial basis function, see [rbfInverseMultiQuadratic].
 *
 * Like the radial basis function itself, the derivative takes the squared distance `d` as input,
 * and it is the derivative with respect to that squared distance: `-0.5 * scale^2 / (1 + scale^2 * d)^(3/2)`.
 * Pass it as `rbfDerivative` together with an `rbf` created with the same `scale`.
 *
 * @param scale The same scale as passed to [rbfInverseMultiQuadratic].
 * @return A function that takes a squared distance and returns the derivative of the inverse multiquadratic RBF there.
 */
fun rbfInverseMultiQuadraticDerivative(scale: Double): Rbf {
    val scale2 = scale * scale
    return { d ->
        -(0.5 * scale2) / (scale2 * d + 1).pow(3.0 / 2.0)
    }
}

/**
 * Smoothly interpolates values that are known at scattered points, using a
 * [radial basis function](https://en.wikipedia.org/wiki/Radial_basis_function_interpolation) (RBF).
 *
 * Each point contributes a bump, shaped by [rbf], that fades with the distance from the point.
 * [interpolate] adds up the bumps, multiplied by the [weights], and adds the [mean]. Far from all
 * points, where the bumps fade out, the result tends to the [mean]. [points], [weights] and [mean]
 * are all that is needed to evaluate the interpolation elsewhere, for instance in a shader.
 *
 * To create an interpolator from points and values, use the function
 * `RbfNDInterpolator(points, values, smoothing, rbf, rbfDerivative)` or one of `Rbf2DInterpolator`,
 * `Rbf3DInterpolator` and `Rbf4DInterpolator`: they compute the [weights] and the [mean].
 * The constructor takes weights that have already been computed.
 *
 * @param T The vector type of the positions. [interpolate] works with any `EuclideanVector`;
 *   [jacobian] and [gradient] only support `Vector2`, `Vector3` and `Vector4`.
 * @property points The positions at which the values are known.
 * @property weights The weights of the bumps: one array per point, in the same order as [points],
 *   with one weight per interpolated value.
 * @property values The known values, one array per point, in the same order as [points]. The interpolator
 *   only uses them for the number of values it interpolates.
 * @property rbf The radial basis function, which takes a squared distance, for instance one created by
 *   [rbfGaussian], [rbfInverseQuadratic] or [rbfInverseMultiQuadratic].
 * @property rbfDerivative The derivative of [rbf] with respect to the squared distance, for instance one
 *   created by [rbfGaussianDerivative], [rbfInverseQuadraticDerivative] or [rbfInverseMultiQuadraticDerivative]
 *   with the same scale as [rbf]. Used by [jacobian] and [gradient].
 * @property mean The average of each value over all [points], one element per interpolated value.
 *   The [weights] are computed for the values minus the mean, and [interpolate] adds it back.
 */
class RbfNDInterpolator<T : EuclideanVector<T>>(
    val points: List<T>,
    val weights: Array<DoubleArray>,
    val values: Array<DoubleArray>,
    val rbf: (Double) -> Double,
    val rbfDerivative: (Double) -> Double,
    val mean: DoubleArray
) {

    /**
     * Computes the [Jacobian matrix](https://en.wikipedia.org/wiki/Jacobian_matrix_and_determinant)
     * of the interpolation at [x]: how fast each of the interpolated values changes when [x] moves
     * along each of the axes.
     *
     * Element `[i, k]` of the result is the rate of change of interpolated value `i` along axis `k`.
     * It is computed exactly from [rbfDerivative], no numerical approximation is involved.
     *
     * @param x The position at which to compute the Jacobian.
     * @return A matrix with one row per interpolated value and one column per axis of [x].
     * @throws IllegalStateException If [x] is not a `Vector2`, `Vector3` or `Vector4`.
     */
    fun jacobian(x: T): Matrix {
        val dims = when (x) {
            is Vector2 -> 2
            is Vector3 -> 3
            is Vector4 -> 4
            else -> error("unsupported vector type")
        }
        val outputDims = values[0].size
        val jac = Matrix(outputDims, dims)

        for (j in points.indices) {
            val diff = x - points[j]
            val diffArray = when (diff) {
                is Vector2 -> doubleArrayOf(diff.x, diff.y)
                is Vector3 -> doubleArrayOf(diff.x, diff.y, diff.z)
                is Vector4 -> doubleArrayOf(diff.x, diff.y, diff.z, diff.w)
                else -> error("unsupported vector type")
            }
            val sqDist = points[j].squaredDistanceTo(x)
            val rbfDeriv = rbfDerivative(sqDist)

            for (i in 0 until outputDims) {
                for (k in 0 until dims) {
                    jac[i, k] += 2.0 * weights[j][i] * rbfDeriv * diffArray[k]
                }
            }
        }
        return jac
    }

    /**
     * For each interpolated value, computes the sum of its rates of change along all axes at [x].
     *
     * This equals the sum of each row of [jacobian], or the rate of change when moving in the
     * direction `(1, 1)` (or `(1, 1, 1)`, `(1, 1, 1, 1)`). It is not the gradient vector; use
     * [jacobian] to get the rate of change along each axis separately.
     *
     * @param x The position at which to compute the rates of change.
     * @return An array with one element per interpolated value.
     * @throws IllegalStateException If [x] is not a `Vector2`, `Vector3` or `Vector4`.
     */
    fun gradient(x: T): DoubleArray {
        val grad = DoubleArray(values[0].size)

        for (j in points.indices) {
            val diff = x - points[j]
            val dims = when (diff) {
                is Vector2 -> 2
                is Vector3 -> 3
                is Vector4 -> 4
                else -> error("unsupported vector type")
            }
            val diffArray = when(diff) {
                is Vector2 -> doubleArrayOf(diff.x, diff.y)
                is Vector3 -> doubleArrayOf(diff.x, diff.y, diff.z)
                is Vector4 -> doubleArrayOf(diff.x, diff.y, diff.z, diff.w)
                else -> error("unsupported vector type")
            }
            val sqDist = points[j].squaredDistanceTo(x)
            val rbfDeriv = rbfDerivative(sqDist)

            for (i in 0 until grad.size) {
                for (k in 0 until dims) {
                    grad[i] += 2.0 * weights[j][i] * rbfDeriv * diffArray[k]
                }
            }
        }
        return grad
    }

    /**
     * Computes the interpolated values at [x].
     *
     * The result is the sum of the [rbf] of the squared distance from [x] to each of the [points],
     * multiplied by the [weights], plus the [mean]. Without smoothing, the result at one of the
     * [points] equals the values given for that point.
     *
     * @param x The position at which to interpolate.
     * @return An array with one element per interpolated value, the same size as each array in [values].
     */
    fun interpolate(x: T): DoubleArray {
        val c = DoubleArray(values[0].size)
        for (j in points.indices) {
            val r = rbf(points[j].squaredDistanceTo(x))
            for (i in 0 until c.size) {
                c[i] += weights[j][i] * r
            }
        }
        for (i in 0 until c.size) {
            c[i] += mean[i]
        }
        return c
    }
}

/**
 * Creates a [RbfNDInterpolator] that smoothly interpolates values known at scattered [points].
 *
 * The weights of the interpolator are found by solving a system of linear equations, with one
 * equation per point, so creating an interpolator for many points is slow. Interpolating is
 * fast in comparison.
 *
 * @param T The vector type of the positions.
 * @param points The positions at which the values are known. With `smoothing` at `0.0` they must all be
 *   different, as points at the same position can not be given separate values.
 * @param values The known values, one array per point, in the same order as [points]. All arrays must
 *   have the same size: the number of values interpolated, for instance 3 for the components of an RGB color.
 * @param smoothing Relaxes the interpolation. With `0.0` the result passes exactly through the given values,
 *   larger values trade exactness for a smoother result. Technically, it is added to the diagonal of the
 *   matrix that is solved to find the weights.
 * @param rbf The radial basis function, which takes a squared distance, for instance [rbfGaussian].
 * @param rbfDerivative The derivative of [rbf] with respect to the squared distance, for instance
 *   [rbfGaussianDerivative]. It is only used by [RbfNDInterpolator.jacobian] and [RbfNDInterpolator.gradient].
 * @return The interpolator.
 * @throws IllegalArgumentException If the weights can not be solved. This can happen when points are at the same
 *   position, or so close together relative to the scale of [rbf] that they can not be told apart;
 *   a little smoothing usually helps.
 */
fun <T : EuclideanVector<T>> RbfNDInterpolator(
    points: List<T>,
    values: Array<DoubleArray>,
    smoothing: Double = 0.0,
    rbf: Rbf,
    rbfDerivative: Rbf,
): RbfNDInterpolator<T> {

    val rmat = Matrix(points.size, points.size)
    for (j in points.indices) {
        for (i in points.indices) {
            rmat[i, j] = rbf(points[i].squaredDistanceTo(points[j])) + if (j == i) smoothing else 0.0
        }
    }

    val vmat = Matrix(points.size, values[0].size)
    for (j in points.indices) {
        for (i in values[0].indices) {
            vmat[j, i] = values[j][i]
        }
    }
    val mean = vmat.columnMean()
    val vwmat = vmat - mean

    val wmat = solveCholesky(rmat, vwmat)
    return RbfNDInterpolator(points, wmat.data, values, rbf, rbfDerivative, mean.data[0])
}

typealias Rbf2DInterpolator = RbfNDInterpolator<Vector2>
typealias Rbf3DInterpolator = RbfNDInterpolator<Vector3>
typealias Rbf4DInterpolator = RbfNDInterpolator<Vector4>

/**
 * Creates a [Rbf2DInterpolator] that smoothly interpolates values known at scattered `Vector2` [points].
 *
 * See [RbfNDInterpolator] for details.
 *
 * @param points The positions at which the values are known. With `smoothing` at `0.0` they must all be
 *   different, as points at the same position can not be given separate values.
 * @param values The known values, one array per point, in the same order as [points]. All arrays must
 *   have the same size: the number of values interpolated, for instance 3 for the components of an RGB color.
 * @param smoothing Relaxes the interpolation. With `0.0` the result passes exactly through the given values,
 *   larger values trade exactness for a smoother result. Technically, it is added to the diagonal of the
 *   matrix that is solved to find the weights.
 * @param rbf The radial basis function, which takes a squared distance, for instance [rbfGaussian].
 * @param rbfDerivative The derivative of [rbf] with respect to the squared distance, for instance
 *   [rbfGaussianDerivative]. It is only used by [RbfNDInterpolator.jacobian] and [RbfNDInterpolator.gradient].
 * @return The interpolator.
 * @throws IllegalArgumentException If the weights can not be solved. This can happen when points are at the same
 *   position, or so close together relative to the scale of [rbf] that they can not be told apart;
 *   a little smoothing usually helps.
 */
fun Rbf2DInterpolator(
    points: List<Vector2>,
    values: Array<DoubleArray>,
    smoothing: Double = 0.0,
    rbf: Rbf,
    rbfDerivative: Rbf
) = RbfNDInterpolator(points, values, smoothing, rbf, rbfDerivative)

/**
 * Creates a [Rbf3DInterpolator] that smoothly interpolates values known at scattered `Vector3` [points].
 *
 * See [RbfNDInterpolator] for details.
 *
 * @param points The positions at which the values are known. With `smoothing` at `0.0` they must all be
 *   different, as points at the same position can not be given separate values.
 * @param values The known values, one array per point, in the same order as [points]. All arrays must
 *   have the same size: the number of values interpolated, for instance 3 for the components of an RGB color.
 * @param smoothing Relaxes the interpolation. With `0.0` the result passes exactly through the given values,
 *   larger values trade exactness for a smoother result. Technically, it is added to the diagonal of the
 *   matrix that is solved to find the weights.
 * @param rbf The radial basis function, which takes a squared distance, for instance [rbfGaussian].
 * @param rbfDerivative The derivative of [rbf] with respect to the squared distance, for instance
 *   [rbfGaussianDerivative]. It is only used by [RbfNDInterpolator.jacobian] and [RbfNDInterpolator.gradient].
 * @return The interpolator.
 * @throws IllegalArgumentException If the weights can not be solved. This can happen when points are at the same
 *   position, or so close together relative to the scale of [rbf] that they can not be told apart;
 *   a little smoothing usually helps.
 */
fun Rbf3DInterpolator(
    points: List<Vector3>,
    values: Array<DoubleArray>,
    smoothing: Double = 0.0,
    rbf: Rbf,
    rbfDerivative: Rbf
) = RbfNDInterpolator(points, values, smoothing, rbf, rbfDerivative)

/**
 * Creates a [Rbf4DInterpolator] that smoothly interpolates values known at scattered `Vector4` [points].
 *
 * See [RbfNDInterpolator] for details.
 *
 * @param points The positions at which the values are known. With `smoothing` at `0.0` they must all be
 *   different, as points at the same position can not be given separate values.
 * @param values The known values, one array per point, in the same order as [points]. All arrays must
 *   have the same size: the number of values interpolated, for instance 3 for the components of an RGB color.
 * @param smoothing Relaxes the interpolation. With `0.0` the result passes exactly through the given values,
 *   larger values trade exactness for a smoother result. Technically, it is added to the diagonal of the
 *   matrix that is solved to find the weights.
 * @param rbf The radial basis function, which takes a squared distance, for instance [rbfGaussian].
 * @param rbfDerivative The derivative of [rbf] with respect to the squared distance, for instance
 *   [rbfGaussianDerivative]. It is only used by [RbfNDInterpolator.jacobian] and [RbfNDInterpolator.gradient].
 * @return The interpolator.
 * @throws IllegalArgumentException If the weights can not be solved. This can happen when points are at the same
 *   position, or so close together relative to the scale of [rbf] that they can not be told apart;
 *   a little smoothing usually helps.
 */
fun Rbf4DInterpolator(
    points: List<Vector4>,
    values: Array<DoubleArray>,
    smoothing: Double = 0.0,
    rbf: Rbf,
    rbfDerivative: Rbf
) = RbfNDInterpolator(points, values, smoothing, rbf, rbfDerivative)