package com.smartrehab
import android.hardware.SensorManager
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.io.File

val Teal = Color(0xFF00796B)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val rec = Recorder(getSystemService(SENSOR_SERVICE) as SensorManager)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Teal)) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(20.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                        if (FirebaseApp.getApps(this@MainActivity).isEmpty()) Controller(rec) else {
                            var uid by remember { mutableStateOf(FirebaseAuth.getInstance().currentUser?.uid) }
                            uid?.let { Session(it, rec) { FirebaseAuth.getInstance().signOut(); uid = null } } ?: Login { uid = it }
                        }
                    }
                }
            }
        }
    }

    /** Sends the live calibrated angle to the desktop games on the same Wi-Fi. */
    @Composable fun PcLink(rec: Recorder) {
        var ip by remember { mutableStateOf("") }
        var on by remember { mutableStateOf(false) }
        OutlinedTextField(ip, { ip = it; on = false }, label = { Text("PC address shown in the game") })
        Button({ on = !on }, enabled = ip.isNotBlank()) { Text(if (on) "Stop controlling PC" else "Control PC games") }
        LaunchedEffect(on) {
            if (on) withContext(Dispatchers.IO) {
                runCatching {
                    DatagramSocket().use { socket ->
                        val host = InetAddress.getByName(ip.trim())
                        while (isActive) {
                            if (rec.calibrated && SystemClock.elapsedRealtime() - rec.lastSeen < 200) {
                                val bytes = rec.angle.toString().toByteArray()
                                socket.send(DatagramPacket(bytes, bytes.size, host, 5005))
                            }
                            delay(33)
                        }
                    }
                }.onFailure { if (it !is CancellationException) rec.status = "Could not send to the PC. Check the address and Wi-Fi." }
            }
        }
    }

    @Composable fun Controller(rec: Recorder) {
        DisposableEffect(Unit) { rec.start(50); onDispose { rec.stop() } }
        if (!rec.supported) { Text("This phone lacks a required motion sensor."); return }
        Text("Smart Rehab controller", fontSize = 24.sp)
        Text("Strap the phone to the outer forearm, top edge towards the elbow. Keep your upper arm against your side.")
        Text(rec.status)
        Text("${rec.angle.toInt()}°", fontSize = 64.sp, color = Teal)
        Button({ rec.calibrate() }) { Text("Calibrate rest position") }
        PcLink(rec)
    }

    @Composable fun Login(done: (String) -> Unit) {
        var email by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var error by remember { mutableStateOf("") }
        Text("Smart Rehab", fontSize = 28.sp)
        OutlinedTextField(email, { email = it }, label = { Text("Email") })
        OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation())
        Button(enabled = email.isNotBlank() && pass.isNotBlank(), onClick = {
            FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), pass)
                .addOnSuccessListener { done(it.user!!.uid) }.addOnFailureListener { error = it.message ?: "Login failed" }
        }) { Text("Log in") }
        Text(error, color = Color.Red)
    }

    @Composable fun Session(uid: String, rec: Recorder, logout: () -> Unit) {
        val db = FirebaseFirestore.getInstance()
        var side by remember { mutableStateOf("Left") }
        var hz by remember { mutableStateOf(50) }
        var profile by remember { mutableStateOf<Map<String, Any>?>(null) }
        var plan by remember { mutableStateOf<Map<String, Any>?>(null) }
        var lost by remember { mutableStateOf(false) }
        DisposableEffect(uid) {
            val a = db.document("users/$uid").addSnapshotListener { s, _ -> profile = s?.data }
            val b = db.document("prescriptions/$uid").addSnapshotListener { s, _ -> plan = s?.data }
            onDispose { a.remove(); b.remove() }
        }
        DisposableEffect(hz) { rec.start(hz); onDispose { rec.stop() } }
        LaunchedEffect(Unit) { while (true) { delay(500); lost = SystemClock.elapsedRealtime() - rec.lastSeen > 500 } }

        if (!rec.supported) { Text("This phone lacks a required motion sensor (accelerometer, gyroscope or rotation vector)."); return }
        val target = (plan?.get("targetDeg") as? Number)?.toDouble()
        val limit = (plan?.get("maxDeg") as? Number)?.toDouble()
        Text("Elbow flexion and extension", fontSize = 24.sp)
        if (target == null || limit == null) Text("No prescription yet. Ask your physiotherapist.")
        else Text("Target ${target.toInt()}°, limit ${limit.toInt()}°, ${plan?.get("reps")} repetitions")
        Text("Sit upright. Strap the phone to the outer forearm just above the wrist, top edge towards the elbow. Keep your upper arm still against your side. Stop if you feel pain or dizziness.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Left", "Right").forEach { FilterChip(side == it, { side = it }, { Text(it) }, enabled = !rec.recording) }
            listOf(50, 100).forEach { FilterChip(hz == it, { hz = it }, { Text("$it Hz") }, enabled = !rec.recording) }
        }
        Text(rec.status)
        if (lost) Text("No sensor data. Stop and restart the app.", color = Color.Red)
        Text("${rec.angle.toInt()}°", fontSize = 64.sp, color = Teal)
        if (limit != null && rec.angle > limit) Text("Past your limit. Ease back.", color = Color.Red, fontSize = 24.sp)
        Text("Valid ${rec.valid}   Incomplete ${rec.incomplete}", fontSize = 22.sp)
        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
            val dx = size.width / 200
            fun y(v: Float) = size.height * (1 - v / 180f)
            target?.let { drawLine(Color.Gray, Offset(0f, y(it.toFloat())), Offset(size.width, y(it.toFloat()))) }
            for (i in 1 until rec.trace.size) drawLine(Teal, Offset((i - 1) * dx, y(rec.trace[i - 1])), Offset(i * dx, y(rec.trace[i])), 4f)
        }
        Text("Angular velocity ${rec.speed.toInt()}°/s\nAcceleration x, y, z: ${rec.accel} m/s²")
        PcLink(rec)
        if (!rec.recording) {
            Button({ rec.calibrate() }, Modifier.fillMaxWidth()) { Text("Calibrate rest position") }
            Button({ rec.begin(target!!) }, Modifier.fillMaxWidth(), enabled = rec.calibrated && target != null && profile != null) { Text("Start session") }
            TextButton(logout) { Text("Log out") }
        } else Button({
            val data = rec.finish() + mapOf("patientId" to uid, "physioId" to profile!!["physioId"]!!,
                "patientCode" to (profile!!["patientCode"] ?: ""), "side" to side, "sampleHz" to hz,
                "targetDeg" to target!!, "createdAt" to System.currentTimeMillis())
            val doc = db.collection("sessions").document()
            doc.set(data)
            File(getExternalFilesDir(null), "${doc.id}.csv").writeText(rec.csv.toString())
        }, Modifier.fillMaxWidth()) { Text("Finish and save") }
    }
}
