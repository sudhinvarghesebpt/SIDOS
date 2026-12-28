package com.smartrehab
import org.junit.Assert.*
import org.junit.Test

class MotionTest {
    private fun run(d: RepDetector, vararg a: Double, step: Double = 0.5) = a.forEachIndexed { i, v -> d.step(v, i * step) }
    @Test fun fullRepIsValid() = RepDetector(90.0).let { run(it, 0.0, 40.0, 100.0, 40.0, 5.0); assertEquals(1, it.valid) }
    @Test fun shortRangeIsIncomplete() = RepDetector(90.0).let { run(it, 0.0, 40.0, 60.0, 5.0); assertEquals(1, it.incomplete) }
    @Test fun tremorAndJerkIgnored() = RepDetector(90.0).let {
        run(it, 0.0, 22.0, 14.0, 22.0, 14.0); run(it, 0.0, 100.0, 0.0, step = 0.1)
        assertEquals(0, it.valid + it.incomplete)
    }
    @Test fun quaternionAngle() {
        val a = longAxis(floatArrayOf(0f, 0f, 0f, 1f)); val s = 0.70710677f
        assertEquals(90.0, angleBetween(a, longAxis(floatArrayOf(s, 0f, 0f, s))), 0.01)
        assertEquals(0.0, angleBetween(a, longAxis(floatArrayOf(0f, s, 0f, s))), 0.01) // twist ignored
    }
}
