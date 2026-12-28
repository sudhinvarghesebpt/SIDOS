package com.smartrehab
import android.hardware.*
import android.os.SystemClock
import androidx.compose.runtime.*
import kotlin.math.*

class Recorder(private val sm: SensorManager) : SensorEventListener {
    private val types = listOf(Sensor.TYPE_ACCELEROMETER, Sensor.TYPE_GYROSCOPE, Sensor.TYPE_GAME_ROTATION_VECTOR)
    val supported = types.all { sm.getDefaultSensor(it) != null }
    var status by mutableStateOf("Strap the phone on, let your arm hang straight, then calibrate.")
    var calibrated by mutableStateOf(false); private set
    var recording by mutableStateOf(false); private set
    var angle by mutableStateOf(0.0); private set
    var speed by mutableStateOf(0.0); private set
    var accel by mutableStateOf("—"); private set
    var valid by mutableStateOf(0); private set
    var incomplete by mutableStateOf(0); private set
    val trace = mutableStateListOf<Float>()
    var lastSeen = 0L; private set
    val csv = StringBuilder()
    private var calStart: Long? = null
    private val samples = mutableListOf<DoubleArray>()
    private var ref: DoubleArray? = null
    private var filter = LowPass()
    private var detector = RepDetector(90.0)
    private var prev = 0L; private var began = 0L; private var count = 0
    private var gaps = 0; private var maxA = 0.0; private var minA = 180.0; private var peakV = 0.0

    fun start(hz: Int) { types.forEach { t -> sm.getDefaultSensor(t)?.let { sm.registerListener(this, it, 1_000_000 / hz) } } }
    fun stop() = sm.unregisterListener(this)
    fun calibrate() { calibrated = false; samples.clear(); calStart = SystemClock.elapsedRealtime(); status = "Hold still, arm straight down…" }
    fun begin(target: Double) {
        detector = RepDetector(target); filter = LowPass(); csv.clear().append("timestamp_ns,sensor,v0,v1,v2,v3\n")
        valid = 0; incomplete = 0; gaps = 0; maxA = 0.0; minA = 180.0; peakV = 0.0; count = 0; prev = 0L
        trace.clear(); began = SystemClock.elapsedRealtime(); recording = true; status = "Bend and straighten your elbow slowly."
    }
    fun finish(): Map<String, Any> {
        recording = false; status = "Session saved. It uploads when you are online."
        return mapOf("validReps" to valid, "incompleteReps" to incomplete, "maxDeg" to maxA, "minDeg" to minA,
            "peakDegPerSec" to peakV, "durationSec" to (SystemClock.elapsedRealtime() - began) / 1000.0,
            "sampleGaps" to gaps, "samples" to count, "measurement" to "estimated forearm inclination (single phone)")
    }
    override fun onSensorChanged(e: SensorEvent) {
        val now = SystemClock.elapsedRealtime(); lastSeen = now
        if (recording) csv.append("${e.timestamp},${e.sensor.type},${e.values.take(4).joinToString(",")}\n")
        when (e.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> accel = e.values.take(3).joinToString { "%.1f".format(it) }
            Sensor.TYPE_GYROSCOPE -> {
                speed = Math.toDegrees(sqrt(e.values.take(3).sumOf { (it * it).toDouble() }))
                if (recording) peakV = max(peakV, speed)
                if (calStart?.let { now - it > 3000 } == true && speed > 10) { calStart = null; status = "You moved. Calibrate again." }
            }
            else -> onRotation(e, now)
        }
    }
    private fun onRotation(e: SensorEvent, now: Long) {
        val axis = longAxis(e.values)
        calStart?.let { s ->
            if (now - s > 3000) samples.add(axis) // 3 s to get into position, then 2 s of samples
            if (now - s > 5000) {
                calStart = null
                if (samples.size >= 40) {
                    ref = DoubleArray(3) { i -> samples.sumOf { it[i] } / samples.size }
                    calibrated = true; status = "Calibrated. Ready to start."
                } else status = "Too few sensor samples. Calibrate again."
            }
        }
        val r = ref ?: return
        val dt = if (prev == 0L) 0.02 else (e.timestamp - prev) / 1e9
        prev = e.timestamp
        angle = filter.step(angleBetween(r, axis), dt)
        if (!recording) return
        if (dt > 0.1) gaps++
        maxA = max(maxA, angle); minA = min(minA, angle)
        detector.step(angle, e.timestamp / 1e9); valid = detector.valid; incomplete = detector.incomplete
        if (count++ % 3 == 0) { trace.add(angle.toFloat()); if (trace.size > 200) trace.removeAt(0) }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
