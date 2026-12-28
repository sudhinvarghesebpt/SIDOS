package com.smartrehab
import kotlin.math.*

/** World direction of the phone's long (Y) axis, from a rotation-vector quaternion (x,y,z,w). */
fun longAxis(q: FloatArray): DoubleArray {
    val x = q[0].toDouble(); val y = q[1].toDouble(); val z = q[2].toDouble(); val w = q[3].toDouble()
    return doubleArrayOf(2 * (x * y - w * z), 1 - 2 * (x * x + z * z), 2 * (y * z + w * x))
}
fun angleBetween(a: DoubleArray, b: DoubleArray): Double {
    val dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    val n = sqrt(a.sumOf { it * it } * b.sumOf { it * it })
    return Math.toDegrees(acos((dot / n).coerceIn(-1.0, 1.0)))
}
class LowPass(private val tau: Double = 0.1) {
    private var y: Double? = null
    fun step(x: Double, dt: Double): Double {
        val next = y?.let { it + dt / (tau + dt) * (x - it) } ?: x
        y = next; return next
    }
}
data class Rep(val valid: Boolean, val peak: Double, val seconds: Double)

/** Hysteresis: leave rest above [start], finish below [rest]. Short or small movements are ignored. */
class RepDetector(private val target: Double, private val start: Double = 20.0, private val rest: Double = 15.0,
                  private val minPeak: Double = 30.0, private val minSec: Double = 0.8) {
    var valid = 0; private set
    var incomplete = 0; private set
    private var began: Double? = null
    private var peak = 0.0
    fun step(angle: Double, t: Double): Rep? {
        val b = began
        if (b == null) { if (angle > start) { began = t; peak = angle }; return null }
        peak = max(peak, angle)
        if (angle >= rest) return null
        began = null
        if (t - b < minSec || peak < minPeak) return null
        val rep = Rep(peak >= target, peak, t - b)
        if (rep.valid) valid++ else incomplete++
        return rep
    }
}
