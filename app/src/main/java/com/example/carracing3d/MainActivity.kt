package com.example.carracing3d

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

const val TRACK_LENGTH_METERS = 5000f
const val TRACK_WIDTH_METERS = 50f
const val TOTAL_RACE_CARS = 8
const val MAX_SPEED_KMH = 300f

enum class CarBrand(
    val displayName: String,
    val modelTitle: String,
    val bodyColor: Color,
    val accentColor: Color,
    val baseKmh: Float,
    val nitroBoost: Float,
    val handling: Float
) {
    BMW(
        displayName = "BMW",
        modelTitle = "BMW M5 CS",
        bodyColor = Color(0xFFD32F2F),
        accentColor = Color(0xFF1E88E5),
        baseKmh = 215f,
        nitroBoost = 1.395f,
        handling = 1.15f
    ),
    MERCEDES(
        displayName = "Mers",
        modelTitle = "Mercedes-AMG GT",
        bodyColor = Color(0xFF78909C),
        accentColor = Color(0xFFECEFF1),
        baseKmh = 220f,
        nitroBoost = 1.364f,
        handling = 1.08f
    ),
    CHEVROLET(
        displayName = "Chevrolet",
        modelTitle = "Chevrolet Corvette",
        bodyColor = Color(0xFFF5F5F5),
        accentColor = Color(0xFFFFB300),
        baseKmh = 225f,
        nitroBoost = 1.333f,
        handling = 1.04f
    )
}

data class RivalRacer(
    val id: Int,
    val name: String,
    val brand: CarBrand,
    var lateralMeters: Float,
    var distanceMeters: Float,
    var baseSpeedMps: Float
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Racing3DGameApp()
        }
    }
}

private fun createInitialRivals(): List<RivalRacer> {
    val laneOffsets = listOf(-18f, -12f, -6f, 0f, 6f, 12f, 18f)
    val specs = listOf(
        Triple("BMW M5 #2", CarBrand.BMW, 64f),
        Triple("Mers AMG #3", CarBrand.MERCEDES, 66f),
        Triple("Chevrolet Z06 #4", CarBrand.CHEVROLET, 68f),
        Triple("BMW M4 #5", CarBrand.BMW, 62f),
        Triple("Mers C63 #6", CarBrand.MERCEDES, 67f),
        Triple("Chevrolet Camaro #7", CarBrand.CHEVROLET, 65f),
        Triple("BMW M8 #8", CarBrand.BMW, 69f)
    )
    return specs.mapIndexed { idx, (label, brand, speedMps) ->
        RivalRacer(
            id = idx + 2,
            name = label,
            brand = brand,
            lateralMeters = laneOffsets[idx],
            distanceMeters = 40f + idx * 32f,
            baseSpeedMps = speedMps
        )
    }
}

@Composable
fun Racing3DGameApp() {
    val context = LocalContext.current
    var selectedBrand by remember { mutableStateOf(CarBrand.BMW) }
    var tiltRaw by remember { mutableFloatStateOf(0f) }
    var smoothSteer by remember { mutableFloatStateOf(0f) }

    var playerLateralMeters by remember { mutableFloatStateOf(0f) }
    var playerDistanceMeters by remember { mutableFloatStateOf(0f) }

    var nitroEnergy by remember { mutableFloatStateOf(100f) }
    var nitroActive by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var roadScroll by remember { mutableFloatStateOf(0f) }
    var isGameOver by remember { mutableStateOf(false) }
    var isFinished by remember { mutableStateOf(false) }

    val rivals = remember { mutableStateListOf<RivalRacer>().apply { addAll(createInitialRivals()) } }

    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                if (event != null && event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    tiltRaw = event.values[1] / 4.2f
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (accelerometer != null) {
            sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_GAME)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    fun resetGame() {
        rivals.clear()
        rivals.addAll(createInitialRivals())
        playerLateralMeters = 0f
        playerDistanceMeters = 0f
        smoothSteer = 0f
        nitroEnergy = 100f
        nitroActive = false
        score = 0
        elapsedSec = 0f
        roadScroll = 0f
        isGameOver = false
        isFinished = false
    }

    LaunchedEffect(isGameOver, isFinished, selectedBrand) {
        while (true) {
            val dt = 0.016f
            delay(16L)

            if (!isGameOver && !isFinished) {
                elapsedSec += dt

                val deadZone = 0.06f
                val effectiveTilt = if (abs(tiltRaw) < deadZone) 0f else (tiltRaw * selectedBrand.handling).coerceIn(-1f, 1f)
                smoothSteer += (effectiveTilt - smoothSteer) * (dt * 9f).coerceAtMost(1f)

                val maxHalfLateral = (TRACK_WIDTH_METERS / 2f) - 2.2f
                playerLateralMeters = (playerLateralMeters + smoothSteer * 26f * dt).coerceIn(-maxHalfLateral, maxHalfLateral)

                val canUseNitro = nitroActive && nitroEnergy > 1f
                if (canUseNitro) {
                    nitroEnergy = (nitroEnergy - 28f * dt).coerceAtLeast(0f)
                } else {
                    if (nitroActive && nitroEnergy <= 1f) nitroActive = false
                    nitroEnergy = (nitroEnergy + 14f * dt).coerceAtMost(100f)
                }

                val rawKmh = selectedBrand.baseKmh * (if (canUseNitro) selectedBrand.nitroBoost else 1f)
                val currentKmh = rawKmh.coerceAtMost(MAX_SPEED_KMH)
                val playerSpeedMps = currentKmh / 3.6f

                playerDistanceMeters += playerSpeedMps * dt
                roadScroll = (roadScroll + (playerSpeedMps * dt) / 38f) % 1f
                score += (playerSpeedMps * dt * 2.5f).toInt()

                for (i in rivals.indices) {
                    val rival = rivals[i]
                    val gap = rival.distanceMeters - playerDistanceMeters
                    val rubberBand = when {
                        gap > 220f -> -8f
                        gap < -120f -> 15f
                        else -> 0f
                    }
                    rival.distanceMeters += (rival.baseSpeedMps + rubberBand) * dt

                    if (Random.nextFloat() < 0.01f) {
                        val shift = listOf(-4f, 0f, 4f).random()
                        rival.lateralMeters = (rival.lateralMeters + shift).coerceIn(-maxHalfLateral, maxHalfLateral)
                    }

                    val longDiff = abs(rival.distanceMeters - playerDistanceMeters)
                    val latDiff = abs(rival.lateralMeters - playerLateralMeters)
                    if (longDiff < 4.5f && latDiff < 2.3f) {
                        isGameOver = true
                    }
                }

                if (playerDistanceMeters >= TRACK_LENGTH_METERS) {
                    playerDistanceMeters = TRACK_LENGTH_METERS
                    isFinished = true
                }
            }
        }
    }

    val playerPosition = remember(playerDistanceMeters, rivals.size) {
        val aheadCount = rivals.count { it.distanceMeters > playerDistanceMeters }
        aheadCount + 1
    }

    val currentSpeedKmh = remember(selectedBrand, nitroActive, nitroEnergy, isGameOver, isFinished) {
        if (isGameOver || isFinished) 0
        else {
            val boost = if (nitroActive && nitroEnergy > 1f) selectedBrand.nitroBoost else 1f
            (selectedBrand.baseKmh * boost).coerceAtMost(MAX_SPEED_KMH).toInt()
        }
    }

    val remainingKm = ((TRACK_LENGTH_METERS - playerDistanceMeters).coerceAtLeast(0f)) / 1000f
    val progressRatio = (playerDistanceMeters / TRACK_LENGTH_METERS).coerceIn(0f, 1f)

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF10151C))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            draw3DWideHighwayScene(
                playerLateralMeters = playerLateralMeters,
                playerDistanceMeters = playerDistanceMeters,
                smoothSteer = smoothSteer,
                playerBrand = selectedBrand,
                rivals = rivals,
                roadScroll = roadScroll,
                nitroOn = nitroActive && nitroEnergy > 1f && !isGameOver && !isFinished
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp, start = 18.dp, end = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xAA121822))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "O'RIN: $playerPosition / $TOTAL_RACE_CARS",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
                Text(
                    text = String.format(Locale.US, "MASOFA: %.2f / 5.00 km", playerDistanceMeters / 1000f),
                    color = Color(0xFFFFCA28),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = "Max: 300 km/h • 50 m kenglik • ${selectedBrand.modelTitle}",
                    color = Color(0xFF90CAF9),
                    fontSize = 11.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CarBrand.entries.forEach { brand ->
                    val isSelected = brand == selectedBrand
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) Color(0xFF1976D2) else Color(0x8818202C))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color.White else Color(0x55FFFFFF),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                selectedBrand = brand
                                resetGame()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = brand.displayName,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xAA121822))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "QOLDI: %.2f km", remainingKm),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
                LinearProgressIndicator(
                    progress = { progressRatio },
                    modifier = Modifier.width(115.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = Color(0xFFFFCA28),
                    trackColor = Color(0x44FFFFFF)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text("NITRO (MAX 300)", color = Color(0xFF4FC3F7), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                LinearProgressIndicator(
                    progress = { (nitroEnergy / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.width(115.dp).height(7.dp).clip(RoundedCornerShape(4.dp)),
                    color = Color(0xFF00E5FF),
                    trackColor = Color(0x44FFFFFF)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xAA121822))
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text("5 KM SHOSSE • 50 M • MAX 300 KM/H", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                Text("Rul: telefonni chap-o'ngga eging", color = Color(0xFFB0BEC5), fontSize = 11.sp)
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF))
                        )
                    )
                    .border(2.dp, Color.White, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                nitroActive = true
                                tryAwaitRelease()
                                nitroActive = false
                            }
                        )
                    }
            ) {
                Text("NITRO", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xCC0D131A))
                    .border(2.dp, Color(0xFF29B6F6), CircleShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text("$currentSpeedKmh", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                Text("km/h", color = Color(0xFF81D4FA), fontSize = 10.sp)
            }
        }

        if (isGameOver || isFinished) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xBC000000))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1A222D))
                        .padding(24.dp)
                ) {
                    Text(
                        text = if (isFinished) "FINISH! 5 KM YAKUNLANDI!" else "TO'QNASHUV!",
                        color = if (isFinished) Color(0xFF69F0AE) else Color(0xFFFF5252),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 23.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("O'rin: $playerPosition / $TOTAL_RACE_CARS • ${selectedBrand.modelTitle}", color = Color.White, fontSize = 14.sp)
                    Text(
                        text = String.format(Locale.US, "Bosib o'tildi: %.2f km • Vaqt: %.1f s", playerDistanceMeters / 1000f, elapsedSec),
                        color = Color(0xFFFFCA28),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { resetGame() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
                    ) {
                        Text("QAYTA BOSHLASH", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private fun DrawScope.draw3DWideHighwayScene(
    playerLateralMeters: Float,
    playerDistanceMeters: Float,
    smoothSteer: Float,
    playerBrand: CarBrand,
    rivals: List<RivalRacer>,
    roadScroll: Float,
    nitroOn: Boolean
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.35f

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF283593),
                Color(0xFF6A1B9A),
                Color(0xFFEF6C00),
                Color(0xFFFFB74D)
            ),
            startY = 0f,
            endY = horizonY
        ),
        topLeft = Offset.Zero,
        size = Size(w, horizonY)
    )

    drawRect(
        color = Color(0xFF2E4A27),
        topLeft = Offset(0f, horizonY),
        size = Size(w, h - horizonY)
    )

    val topHalfW = w * 0.14f
    val bottomHalfW = w * 0.47f
    val centerX = w * 0.5f

    val roadPath = Path().apply {
        moveTo(centerX - topHalfW, horizonY)
        lineTo(centerX + topHalfW, horizonY)
        lineTo(centerX + bottomHalfW, h)
        lineTo(centerX - bottomHalfW, h)
        close()
    }
    drawPath(roadPath, color = Color(0xFF2A2E37))

    drawLine(
        color = Color.White,
        start = Offset(centerX - topHalfW, horizonY),
        end = Offset(centerX - bottomHalfW, h),
        strokeWidth = 6f
    )
    drawLine(
        color = Color.White,
        start = Offset(centerX + topHalfW, horizonY),
        end = Offset(centerX + bottomHalfW, h),
        strokeWidth = 6f
    )

    val laneDividers = listOf(-0.66f, -0.33f, 0f, 0.33f, 0.66f)
    for (i in 0..8) {
        val rawZ = ((i / 9f) + roadScroll) % 1f
        val depth = rawZ.pow(1.6f)
        val y1 = horizonY + depth * (h - horizonY)
        val y2 = horizonY + (depth + 0.055f).coerceAtMost(1f) * (h - horizonY)
        val halfWAtY = topHalfW + depth * (bottomHalfW - topHalfW)
        val stroke = (2f + depth * 5f)

        for (div in laneDividers) {
            val x = centerX + div * halfWAtY
            drawLine(
                color = if (div == 0f) Color(0xFFFFCA28) else Color(0xCCFFFFFF),
                start = Offset(x, y1),
                end = Offset(x, y2),
                strokeWidth = stroke
            )
        }
    }

    val visibleRivals = rivals
        .map { it to (it.distanceMeters - playerDistanceMeters) }
        .filter { (_, relDist) -> relDist in -12f..260f }
        .sortedByDescending { (_, relDist) -> relDist }

    for ((rival, relDist) in visibleRivals) {
        val norm = (1f - (relDist + 15f) / 275f).coerceIn(0.02f, 0.98f)
        val depth = norm.pow(1.55f)
        val carY = horizonY + depth * (h - horizonY)
        val halfWAtY = topHalfW + depth * (bottomHalfW - topHalfW)
        val lateralRatio = (rival.lateralMeters / (TRACK_WIDTH_METERS / 2f)).coerceIn(-0.92f, 0.92f)
        val carX = centerX + lateralRatio * halfWAtY
        val carW = (w * 0.022f) + depth * (w * 0.082f)
        val carH = carW * 0.62f

        draw3DCarBoxWide(
            center = Offset(carX, carY - carH * 0.5f),
            width = carW,
            height = carH,
            bodyColor = rival.brand.bodyColor,
            accentColor = rival.brand.accentColor,
            tiltAngle = 0f,
            showNitro = false
        )
    }

    val playerNormLateral = (playerLateralMeters / (TRACK_WIDTH_METERS / 2f)).coerceIn(-0.92f, 0.92f)
    val playerScreenX = centerX + playerNormLateral * bottomHalfW
    val playerScreenY = h * 0.78f
    val pW = w * 0.115f
    val pH = pW * 0.64f

    draw3DCarBoxWide(
        center = Offset(playerScreenX, playerScreenY),
        width = pW,
        height = pH,
        bodyColor = playerBrand.bodyColor,
        accentColor = playerBrand.accentColor,
        tiltAngle = smoothSteer * 11f,
        showNitro = nitroOn
    )
}

private fun DrawScope.draw3DCarBoxWide(
    center: Offset,
    width: Float,
    height: Float,
    bodyColor: Color,
    accentColor: Color,
    tiltAngle: Float,
    showNitro: Boolean
) {
    rotate(degrees = tiltAngle, pivot = center) {
        val left = center.x - width / 2f
        val top = center.y - height / 2f

        if (showNitro) {
            drawCircle(
                color = Color(0xFF00E5FF),
                radius = width * 0.11f,
                center = Offset(center.x - width * 0.22f, top + height + width * 0.06f)
            )
            drawCircle(
                color = Color(0xFFE040FB),
                radius = width * 0.11f,
                center = Offset(center.x + width * 0.22f, top + height + width * 0.06f)
            )
        }

        val wheelW = width * 0.16f
        val wheelH = height * 0.32f
        drawRoundRect(
            color = Color.Black,
            topLeft = Offset(left - wheelW * 0.35f, top + height * 0.18f),
            size = Size(wheelW, wheelH),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = Color.Black,
            topLeft = Offset(left + width - wheelW * 0.65f, top + height * 0.18f),
            size = Size(wheelW, wheelH),
            cornerRadius = CornerRadius(4f, 4f)
        )

        drawRoundRect(
            color = bodyColor,
            topLeft = Offset(left, top),
            size = Size(width, height),
            cornerRadius = CornerRadius(width * 0.18f, width * 0.18f)
        )

        drawRoundRect(
            color = Color(0xFF1C252E),
            topLeft = Offset(left + width * 0.16f, top + height * 0.16f),
            size = Size(width * 0.68f, height * 0.44f),
            cornerRadius = CornerRadius(width * 0.1f, width * 0.1f)
        )

        drawRect(
            color = accentColor,
            topLeft = Offset(left + width * 0.25f, top + height * 0.68f),
            size = Size(width * 0.50f, height * 0.08f)
        )
        drawRoundRect(
            color = Color(0xFFFF1744),
            topLeft = Offset(left + width * 0.10f, top + height * 0.84f),
            size = Size(width * 0.22f, height * 0.09f),
            cornerRadius = CornerRadius(3f, 3f)
        )
        drawRoundRect(
            color = Color(0xFFFF1744),
            topLeft = Offset(left + width * 0.68f, top + height * 0.84f),
            size = Size(width * 0.22f, height * 0.09f),
            cornerRadius = CornerRadius(3f, 3f)
        )
    }
}
