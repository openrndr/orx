package org.openrndr.extra.math.differential

import org.openrndr.math.LinearType
import kotlin.jvm.JvmName

/**
 * Returns the [derivative](https://en.wikipedia.org/wiki/Derivative) of this function: a function
 * that tells how fast, and in which direction, the result of this function changes at a given argument.
 *
 * For a function that returns a position over time, the derivative is the velocity; for a
 * function that describes a curve, it is the tangent.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `t - eps` and `t + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that returns the derivative of this function at the given argument
 */
@JvmName("diffDoubleLinearType")
fun <T : LinearType<T>> ((Double) -> T).diff(eps: Double = 1e-4): (Double) -> T = {
    (this(it + eps) - this(it - eps)) / (2.0 * eps)
}

/**
 * Returns the [derivative](https://en.wikipedia.org/wiki/Derivative) of this function: a function
 * that tells how fast, and in which direction, the result of this function changes at a given argument.
 *
 * For a function of a single number, the derivative is the slope of its graph.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `t - eps` and `t + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that returns the derivative of this function at the given argument
 */
@JvmName("diffDoubleDouble")
fun ((Double) -> Double).diff(eps: Double = 1e-4): (Double) -> Double = {
    (this(it + eps) - this(it - eps)) / (2.0 * eps)
}

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its first argument (x): a function that tells how fast the result of this
 * function changes when only x changes, while y stays the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `x - eps` and `x + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdxDoubleDoubleLinearType")
fun <T : LinearType<T>> ((Double, Double) -> T).diffdx(eps: Double = 1e-4): (Double, Double) -> T =
    { x: Double, y: Double ->
        (this(x + eps, y) - this(x - eps, y)) / (2.0 * eps)
    }

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its second argument (y): a function that tells how fast the result of this
 * function changes when only y changes, while x stays the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `y - eps` and `y + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdyDoubleDoubleLinearType")
fun <T : LinearType<T>> ((Double, Double) -> T).diffdy(eps: Double = 1e-4): (Double, Double) -> T =
    { x: Double, y: Double ->
        (this(x, y + eps) - this(x, y - eps)) / (2.0 * eps)
    }

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its first argument (x): a function that tells how fast the result of this
 * function changes when only x changes, while y stays the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `x - eps` and `x + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdxDoubleDoubleDouble")
fun ((Double, Double) -> Double).diffdx(eps: Double = 1e-4): (Double, Double) -> Double =
    { x: Double, y: Double ->
        (this(x + eps, y) - this(x - eps, y)) / (2.0 * eps)
    }

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its second argument (y): a function that tells how fast the result of this
 * function changes when only y changes, while x stays the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `y - eps` and `y + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdyDoubleDoubleDouble")
fun ((Double, Double) -> Double).diffdy(eps: Double = 1e-4): (Double, Double) -> Double =
    { x: Double, y: Double ->
        (this(x, y + eps) - this(x, y - eps)) / (2.0 * eps)
    }

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its first argument (x): a function that tells how fast the result of this
 * function changes when only x changes, while y and z stay the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `x - eps` and `x + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y, z) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdxDoubleDoubleDoubleLinearType")
fun <T : LinearType<T>> ((Double, Double, Double) -> T).diffdx(eps: Double = 1e-4): (Double, Double, Double) -> T =
    { x: Double, y: Double, z: Double ->
        (this(x + eps, y, z) - this(x - eps, y, z)) / (2.0 * eps)
    }

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its second argument (y): a function that tells how fast the result of this
 * function changes when only y changes, while x and z stay the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `y - eps` and `y + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y, z) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdyDoubleDoubleDoubleLinearType")
fun <T : LinearType<T>> ((Double, Double, Double) -> T).diffdy(eps: Double = 1e-4): (Double, Double, Double) -> T =
    { x, y, z ->
        (this(x, y + eps, z) - this(x, y - eps, z)) / (2.0 * eps)
    }

/**
 * Returns the [partial derivative](https://en.wikipedia.org/wiki/Partial_derivative) of this function
 * with respect to its third argument (z): a function that tells how fast the result of this
 * function changes when only z changes, while x and y stay the same.
 *
 * The derivative is estimated numerically with a
 * [central difference](https://en.wikipedia.org/wiki/Finite_difference): this function is evaluated at
 * `z - eps` and `z + eps`, so each call of the returned function calls this function twice.
 *
 * @param eps half the distance between the two samples. Smaller values follow the function more
 *   closely, but values that are too small lose precision to floating point rounding.
 * @return a function that takes the same arguments (x, y, z) as this function and returns the partial derivative at those arguments
 */
@JvmName("diffdzDoubleDoubleDoubleLinearType")
fun <T : LinearType<T>> ((Double, Double, Double) -> T).diffdz(eps: Double = 1e-4): (Double, Double, Double) -> T =
    { x, y, z ->
        (this(x, y, z + eps) - this(x, y, z - eps)) / (2.0 * eps)
    }
