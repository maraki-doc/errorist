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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener

data class CoachCommand(
    val code: String = "",
    val label: String = "",
    val timestamp: Long = 0L
)

data class TelemetryCueStyle(
    val code: String,
    val accentColor: Color,
    val surfaceColor: Color,
    val contentColor: Color,
    val hapticTag: String,
    val timings: LongArray
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            MaterialTheme {
                AthleteTelemetryScreen()
            }
        }
    }
}

@Composable
fun AthleteTelemetryScreen() {
    val context = LocalContext.current
    var activeCommand by remember { mutableStateOf<CoachCommand?>(null) }
    var lastCommandLabel by remember { mutableStateOf("NO SIGNAL") }
    var isConnected by remember { mutableStateOf(false) }

    val countdownProgress = remember { Animatable(1f) }

    DisposableEffect(Unit) {
        val database = FirebaseDatabase.getInstance()
        val commandRef = database.getReference("commands/latest")
        val connectedRef = database.getReference(".info/connected")

        var initialTimestamp: Long? = null
        var isFirstSnapshot = true

        val connListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                isConnected = snapshot.getValue(Boolean::class.java) ?: false
            }
            override fun onCancelled(error: DatabaseError) {
                isConnected = false
            }
        }

        val cmdListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val cmd = snapshot.getValue(CoachCommand::class.java) ?: return

                if (isFirstSnapshot) {
                    isFirstSnapshot = false
                    initialTimestamp = cmd.timestamp
                    if (cmd.label.isNotBlank()) {
                        lastCommandLabel = cmd.label.uppercase()
                    }
                    return
                }

                if (cmd.timestamp != 0L && cmd.timestamp != initialTimestamp) {
                    initialTimestamp = cmd.timestamp
                    lastCommandLabel = cmd.label.uppercase()
                    activeCommand = cmd
                    triggerHapticPattern(context, cmd.code)
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        }

        connectedRef.addValueEventListener(connListener)
        commandRef.addValueEventListener(cmdListener)

        onDispose {
            connectedRef.removeEventListener(connListener)
            commandRef.removeEventListener(cmdListener)
        }
    }

    LaunchedEffect(activeCommand?.timestamp) {
        if (activeCommand != null) {
            countdownProgress.snapTo(1f)
            countdownProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 5000, easing = LinearEasing)
            )
            activeCommand = null
        }
    }

    val cueStyle = activeCommand?.let { getCueStyle(it.code) }
    val targetBg = cueStyle?.surfaceColor ?: Color(0xFF06070A)
    val animatedBg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 150),
        label = "bg"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(animatedBg),
        contentAlignment = Alignment.Center
    ) {
        if (activeCommand != null && cueStyle != null) {
            CircularProgressIndicator(
                progress = countdownProgress.value,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                indicatorColor = cueStyle.accentColor,
                trackColor = Color.White.copy(alpha = 0.14f),
                strokeWidth = 5.dp
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(13.dp)
                    .border(1.dp, cueStyle.accentColor.copy(alpha = 0.35f), CircleShape)
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    KinetiqLogoMark(
                        color = cueStyle.contentColor.copy(alpha = 0.78f),
                        modifier = Modifier.size(width = 16.dp, height = 10.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "KINETIQ",
                        color = cueStyle.contentColor.copy(alpha = 0.78f),
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        fontStyle = FontStyle.Italic,
                        letterSpacing = 1.4.sp
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                TelemetryVectorGlyph(
                    code = cueStyle.code,
                    color = cueStyle.contentColor,
                    modifier = Modifier.size(40.dp)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = activeCommand!!.label.uppercase(),
                    color = cueStyle.contentColor,
                    fontSize = if (activeCommand!!.label.length > 10) 17.sp else 22.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.6.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 22.sp
                )

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = cueStyle.hapticTag,
                    color = cueStyle.contentColor.copy(alpha = 0.72f),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp
                )
            }
        } else {
            Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                val strokeThin = Stroke(width = 1.dp.toPx())
                drawCircle(
                    color = Color.White.copy(alpha = 0.09f),
                    style = strokeThin
                )
                val rOuter = size.minDimension / 2f
                val rInner = rOuter - 6.dp.toPx()
                val cx = size.width / 2f
                val cy = size.height / 2f
                val tickColor = Color.White.copy(alpha = 0.25f)
                val tickWidth = 1.5.dp.toPx()

                drawLine(tickColor, Offset(cx, cy - rOuter), Offset(cx, cy - rInner), tickWidth)
                drawLine(tickColor, Offset(cx, cy + rOuter), Offset(cx, cy + rInner), tickWidth)
                drawLine(tickColor, Offset(cx - rOuter, cy), Offset(cx - rInner, cy), tickWidth)
                drawLine(tickColor, Offset(cx + rOuter, cy), Offset(cx + rInner, cy), tickWidth)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 22.dp, horizontal = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) Color(0xFF10B981) else Color(0xFFC8303A))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isConnected) "LINKED" else "OFFLINE",
                        color = if (isConnected) Color(0xFF10B981) else Color(0xFFC8303A),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        KinetiqLogoMark(
                            color = Color(0xFFFAF8F9),
                            modifier = Modifier.size(width = 24.dp, height = 15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "KINETIQ",
                            color = Color(0xFFFAF8F9),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic,
                            letterSpacing = 1.6.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "READY",
                        color = Color(0xFFA1A1AA),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.2.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "LAST CUE",
                        color = Color(0xFF52525B),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = lastCommandLabel,
                        color = Color(0xFFD4D4D8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun KinetiqLogoMark(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        val slash = Path().apply {
            moveTo(w * 0.56f, h * 0.18f)
            lineTo(w * 0.82f, h * 0.18f)
            lineTo(w * 0.42f, h * 0.76f)
            lineTo(w * 0.16f, h * 0.76f)
            close()
        }

        val leg = Path().apply {
            moveTo(w * 0.65f, h * 0.48f)
            lineTo(w * 0.77f, h * 0.48f)
            lineTo(w * 0.96f, h * 0.84f)
            lineTo(w * 0.41f, h * 0.84f)
            close()
        }

        drawPath(slash, color = color)
        drawPath(leg, color = color)
    }
}

@Composable
fun TelemetryVectorGlyph(code: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(
            width = 3.2.dp.toPx(),
            cap = StrokeCap.Square,
            join = StrokeJoin.Miter
        )

        when (code.uppercase()) {
            "TEMPO" -> {
                val offsets = listOf(0.14f, 0.38f, 0.62f)
                offsets.forEach { startX ->
                    val path = Path().apply {
                        moveTo(w * startX, h * 0.22f)
                        lineTo(w * (startX + 0.22f), h * 0.50f)
                        lineTo(w * startX, h * 0.78f)
                    }
                    drawPath(path, color = color, style = stroke)
                }
            }
            "DEFENSE" -> {
                val chevron = Path().apply {
                    moveTo(w * 0.22f, h * 0.20f)
                    lineTo(w * 0.50f, h * 0.52f)
                    lineTo(w * 0.78f, h * 0.20f)
                }
                drawPath(chevron, color = color, style = stroke)
                drawLine(
                    color = color,
                    start = Offset(w * 0.16f, h * 0.76f),
                    end = Offset(w * 0.84f, h * 0.76f),
                    strokeWidth = 4.dp.toPx(),
                    cap = StrokeCap.Square
                )
            }
            "FOUL" -> {
                drawLine(color, Offset(w * 0.22f, h * 0.22f), Offset(w * 0.78f, h * 0.78f), 3.6.dp.toPx(), StrokeCap.Square)
                drawLine(color, Offset(w * 0.78f, h * 0.22f), Offset(w * 0.22f, h * 0.78f), 3.6.dp.toPx(), StrokeCap.Square)
            }
            "PENALTY", "TIMEOUT" -> {
                drawLine(color, Offset(w * 0.50f, h * 0.16f), Offset(w * 0.50f, h * 0.62f), 4.2.dp.toPx(), StrokeCap.Square)
                drawRect(
                    color = color,
                    topLeft = Offset(w * 0.50f - 2.4.dp.toPx(), h * 0.76f),
                    size = Size(4.8.dp.toPx(), 4.8.dp.toPx())
                )
            }
            "SUB" -> {
                val topArrow = Path().apply {
                    moveTo(w * 0.18f, h * 0.34f)
                    lineTo(w * 0.80f, h * 0.34f)
                    lineTo(w * 0.64f, h * 0.18f)
                }
                val bottomArrow = Path().apply {
                    moveTo(w * 0.82f, h * 0.66f)
                    lineTo(w * 0.20f, h * 0.66f)
                    lineTo(w * 0.36f, h * 0.82f)
                }
                drawPath(topArrow, color = color, style = stroke)
                drawPath(bottomArrow, color = color, style = stroke)
            }
            "FOCUS" -> {
                drawRect(
                    color = color,
                    topLeft = Offset(w * 0.42f, h * 0.42f),
                    size = Size(w * 0.16f, h * 0.16f)
                )
                val b = 0.18f
                val l = 0.20f
                drawLine(color, Offset(w * b, h * b), Offset(w * (b + l), h * b), 2.8.dp.toPx())
                drawLine(color, Offset(w * b, h * b), Offset(w * b, h * (b + l)), 2.8.dp.toPx())

                drawLine(color, Offset(w * (1 - b), h * b), Offset(w * (1 - b - l), h * b), 2.8.dp.toPx())
                drawLine(color, Offset(w * (1 - b), h * b), Offset(w * (1 - b), h * (b + l)), 2.8.dp.toPx())

                drawLine(color, Offset(w * b, h * (1 - b)), Offset(w * (b + l), h * (1 - b)), 2.8.dp.toPx())
                drawLine(color, Offset(w * b, h * (1 - b)), Offset(w * b, h * (1 - b - l)), 2.8.dp.toPx())

                drawLine(color, Offset(w * (1 - b), h * (1 - b)), Offset(w * (1 - b - l), h * (1 - b)), 2.8.dp.toPx())
                drawLine(color, Offset(w * (1 - b), h * (1 - b)), Offset(w * (1 - b), h * (1 - b - l)), 2.8.dp.toPx())
            }
            "END" -> {
                drawLine(color, Offset(w * 0.36f, h * 0.20f), Offset(w * 0.36f, h * 0.80f), 4.dp.toPx())
                drawLine(color, Offset(w * 0.64f, h * 0.20f), Offset(w * 0.64f, h * 0.80f), 4.dp.toPx())
            }
            else -> {
                val wave = Path().apply {
                    moveTo(w * 0.12f, h * 0.50f)
                    lineTo(w * 0.30f, h * 0.50f)
                    lineTo(w * 0.42f, h * 0.22f)
                    lineTo(w * 0.58f, h * 0.78f)
                    lineTo(w * 0.70f, h * 0.50f)
                    lineTo(w * 0.88f, h * 0.50f)
                }
                drawPath(wave, color = color, style = stroke)
            }
        }
    }
}

fun getCueStyle(code: String): TelemetryCueStyle {
    return when (code.uppercase()) {
        "TEMPO" -> TelemetryCueStyle(
            code = "TEMPO",
            accentColor = Color(0xFF10B981),
            surfaceColor = Color(0xFF063B2B),
            contentColor = Color(0xFFECFDF5),
            hapticTag = "HAPTIC // ACCEL 3X",
            timings = longArrayOf(0, 110, 60, 110, 60, 240)
        )
        "DEFENSE" -> TelemetryCueStyle(
            code = "DEFENSE",
            accentColor = Color(0xFF3B82F6),
            surfaceColor = Color(0xFF0E2554),
            contentColor = Color(0xFFEFF6FF),
            hapticTag = "HAPTIC // HOLD 2X",
            timings = longArrayOf(0, 320, 140, 320)
        )
        "FOUL" -> TelemetryCueStyle(
            code = "FOUL",
            accentColor = Color(0xFFF43F5E),
            surfaceColor = Color(0xFF580C1F),
            contentColor = Color(0xFFFFF1F2),
            hapticTag = "HAPTIC // STOP 3X",
            timings = longArrayOf(0, 180, 90, 180, 90, 180)
        )
        "PENALTY", "TIMEOUT" -> TelemetryCueStyle(
            code = code.uppercase(),
            accentColor = Color(0xFFF97316),
            surfaceColor = Color(0xFF5A2108),
            contentColor = Color(0xFFFFF7ED),
            hapticTag = "HAPTIC // ALERT",
            timings = longArrayOf(0, 140, 80, 140, 100, 550)
        )
        "SUB" -> TelemetryCueStyle(
            code = "SUB",
            accentColor = Color(0xFF0EA5E9),
            surfaceColor = Color(0xFF08334A),
            contentColor = Color(0xFFF0F9FF),
            hapticTag = "HAPTIC // ROTATE",
            timings = longArrayOf(0, 220, 180, 220)
        )
        "FOCUS" -> TelemetryCueStyle(
            code = "FOCUS",
            accentColor = Color(0xFFFACC15),
            surfaceColor = Color(0xFFFACC15),
            contentColor = Color(0xFF090A0D),
            hapticTag = "HAPTIC // PULSE 1X",
            timings = longArrayOf(0, 220)
        )
        "END" -> TelemetryCueStyle(
            code = "END",
            accentColor = Color(0xFF22C55E),
            surfaceColor = Color(0xFF0B3B1E),
            contentColor = Color(0xFFF0FDF4),
            hapticTag = "HAPTIC // FINAL 1.4S",
            timings = longArrayOf(0, 1400)
        )
        else -> TelemetryCueStyle(
            code = "CUSTOM",
            accentColor = Color(0xFFC8303A),
            surfaceColor = Color(0xFF16161A),
            contentColor = Color(0xFFFAF8F9),
            hapticTag = "HAPTIC // VOICE CUE",
            timings = longArrayOf(0, 110, 90, 110)
        )
    }
}

fun triggerHapticPattern(context: Context, code: String) {
    val style = getCueStyle(code)
    val timings = style.timings
    val amplitudes = IntArray(timings.size) { index ->
        if (index % 2 == 1) 255 else 0
    }

    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vibratorManager.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    if (vibrator.hasVibrator()) {
        val effect = VibrationEffect.createWaveform(timings, amplitudes, -1)
        vibrator.vibrate(effect)
    }
}
