package com.coachsignal.wear

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Icon
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import kotlinx.coroutines.delay

// ?????????????????????????????????????????????????????????????
// Haptic & Visual Lexicon
// ?????????????????????????????????????????????????????????????
enum class CommandType(
    val defaultLabel: String,
    val background: Color,
    val foreground: Color,
    val icon: ImageVector,
    val timings: LongArray
) {
    FOUL("?????", Color(0xFFD32F2F), Color.White, Icons.Filled.Close,
        longArrayOf(0, 200, 100, 200, 100, 200)),
    PENALTY("???????", Color(0xFFF57C00), Color.White, Icons.Filled.PriorityHigh,
        longArrayOf(0, 150, 80, 150, 100, 600)),
    SUB("??????", Color(0xFF1976D2), Color.White, Icons.Filled.SwapHoriz,
        longArrayOf(0, 250, 200, 250)),
    FOCUS("???????", Color(0xFFFBC02D), Color(0xFF111111), Icons.Filled.CenterFocusStrong,
        longArrayOf(0, 200)),
    END("?????", Color(0xFF2E7D32), Color.White, Icons.Filled.Flag,
        longArrayOf(0, 1500)),
    CUSTOM("", Color(0xFF37474F), Color.White, Icons.Filled.RecordVoiceOver,
        longArrayOf(0, 120, 100, 120));

    companion object {
        fun from(code: String?): CommandType? = entries.firstOrNull { it.name == code }
    }
}

data class Command(val type: CommandType, val label: String, val timestamp: Long)

private const val ALERT_DURATION_MS = 5_000L
private const val CUSTOM_MAX_CHARS = 25
private val StandbyGreen = Color(0xFF00E58F)

// ?????????????????????????????????????????????????????????????
// Activity
// ?????????????????????????????????????????????????????????????
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // ? ????? ????? ??????? ???' ??? ?? ???????? ??? ?????
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            MaterialTheme {
                CoachSignalScreen()
            }
        }
    }
}

// ?????????????????????????????????????????????????????????????
// Haptics (VibratorManager ?? API 31+, Vibrator ?? fallback)
// ?????????????????????????????????????????????????????????????
private fun getVibrator(context: Context): Vibrator =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

private fun vibrate(vibrator: Vibrator, timings: LongArray) {
    if (!vibrator.hasVibrator()) return
    vibrator.cancel()
    val effect = if (vibrator.hasAmplitudeControl()) {
        // ????? ??????? = ????? (0), ????? = ?????? ??? ??????? (255)
        val amplitudes = IntArray(timings.size) { i -> if (i % 2 == 0) 0 else 255 }
        VibrationEffect.createWaveform(timings, amplitudes, -1)
    } else {
        VibrationEffect.createWaveform(timings, -1)
    }
    vibrator.vibrate(effect)
}

// ?????????????????????????????????????????????????????????????
// UI
// ?????????????????????????????????????????????????????????????
@Composable
fun CoachSignalScreen() {
    val context = LocalContext.current
    val vibrator = remember { getVibrator(context) }

    var connected by remember { mutableStateOf(false) }
    var lastCommand by remember { mutableStateOf<Command?>(null) }
    var alertActive by remember { mutableStateOf(false) }

    // Firebase listeners
    DisposableEffect(Unit) {
        val db = FirebaseDatabase.getInstance()
        val latestRef = db.getReference("commands/latest")
        val connectedRef = db.getReference(".info/connected")

        var baselineTimestamp: Long? = null   // null = ??? ???? ????? ????? ?? ????? snapshot

        val commandListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val ts = snapshot.child("timestamp").getValue(Long::class.java) ?: 0L
                val type = CommandType.from(snapshot.child("code").getValue(String::class.java))
                val rawLabel = snapshot.child("label").getValue(String::class.java)

                // ????? ???????: ??????? ???? ?? baseline, ????? ?????????? ??? ????? state
                if (baselineTimestamp == null) {
                    baselineTimestamp = ts
                    return
                }
                if (ts == baselineTimestamp || type == null) return
                baselineTimestamp = ts

                val label = when (type) {
                    CommandType.CUSTOM -> (rawLabel ?: "").take(CUSTOM_MAX_CHARS)
                    else -> rawLabel?.takeIf { it.isNotBlank() } ?: type.defaultLabel
                }
                lastCommand = Command(type, label, ts)
                alertActive = true
                vibrate(vibrator, type.timings)
            }

            override fun onCancelled(error: DatabaseError) {
                connected = false
            }
        }

        val connectedListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                connected = snapshot.getValue(Boolean::class.java) == true
            }
            override fun onCancelled(error: DatabaseError) {}
        }

        latestRef.keepSynced(true)
        latestRef.addValueEventListener(commandListener)
        connectedRef.addValueEventListener(connectedListener)

        onDispose {
            latestRef.removeEventListener(commandListener)
            connectedRef.removeEventListener(connectedListener)
            vibrator.cancel()
        }
    }

    // ???????? ????????? ?? standby ???? ??? 5s (??????????? ?? ???? ??? ??????)
    LaunchedEffect(lastCommand?.timestamp) {
        if (lastCommand != null) {
            delay(ALERT_DURATION_MS)
            alertActive = false
        }
    }

    AnimatedContent(
        targetState = if (alertActive) lastCommand else null,
        transitionSpec = { fadeIn(tween(60)) togetherWith fadeOut(tween(250)) },
        label = "screen"
    ) { active ->
        if (active != null) {
            AlertScreen(active)
        } else {
            StandbyScreen(connected = connected, last = lastCommand)
        }
    }
}

@Composable
fun AlertScreen(cmd: Command) {
    val isCustom = cmd.type == CommandType.CUSTOM
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cmd.type.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 18.dp)
        ) {
            Icon(
                imageVector = cmd.type.icon,
                contentDescription = null,
                tint = cmd.type.foreground,
                modifier = Modifier.size(if (isCustom) 44.dp else 64.dp)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = cmd.label,
                color = cmd.type.foreground,
                fontSize = when {
                    !isCustom -> 34.sp
                    cmd.label.length <= 12 -> 24.sp
                    else -> 19.sp
                },
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center,
                lineHeight = if (isCustom) 22.sp else 36.sp,
                maxLines = if (isCustom) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StandbyScreen(connected: Boolean, last: Command?) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (connected) StandbyGreen else Color(0xFF5A5A5A), CircleShape)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (connected) "?? ???????" else "????????",
                color = Color(0xFF9E9E9E),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp
            )
        }

        if (last != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 30.dp, start = 30.dp, end = 30.dp)
            ) {
                Icon(
                    imageVector = last.type.icon,
                    contentDescription = null,
                    tint = last.type.background.copy(alpha = 0.8f),
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = last.label,
                    color = Color(0xFF6E6E6E),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
