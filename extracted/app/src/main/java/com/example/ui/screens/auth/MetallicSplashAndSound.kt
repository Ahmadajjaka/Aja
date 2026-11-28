package com.example.ui.screens.auth

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CairoFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object MetallicPalette {
    val BgBase = Color(0xFF0B0D10)
    val BgTopGlow = Color(0xFF20252C)
    val SteelLight = Color(0xFFE9EDF1)
    val Steel = Color(0xFFB9C0C8)
    val SteelDark = Color(0xFF6D747C)
    val TextPrimary = Color(0xFFEEF1F4)
    val TextMuted = Color(0xFF8C949D)
    val OrangeBright = Color(0xFFFFB04D)
    val Orange = Color(0xFFF08A1C)
    val OrangeDark = Color(0xFFC46A08)
    val OrangeGlowGold = Color(0xFFFFC069)
    val PanelBorder = Color(0x17FFFFFF)
    val CardTop = Color(0xD9282D34)
    val CardBottom = Color(0xE0121418)
    val InputBg = Color(0xA608090B)
    val ButtonTextDark = Color(0xFF1B1204)
}

/**
 * Pure PCM metallic audio synthesizer (no external sound files required).
 * Generates clink, heavy thud, ratchet ticks, whoosh, UI tick, and success chime via AudioTrack.
 */
object MetallicSoundEngine {
    private const val SAMPLE_RATE = 44100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var isMuted: Boolean = false

    fun clink(delayMs: Long = 0L, baseFreq: Double = 1400.0, volume: Double = 0.5, durationSec: Double = 1.1) {
        if (isMuted) return
        scope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (isMuted) return@launch
            val totalSamples = (SAMPLE_RATE * durationSec).toInt().coerceAtLeast(1)
            val pcm = ShortArray(totalSamples)
            val partials = doubleArrayOf(1.0, 2.76, 5.40, 8.93, 13.3)
            val rng = Random(System.nanoTime())
            val noiseSamples = (SAMPLE_RATE * 0.045).toInt()

            for (n in 0 until totalSamples) {
                val t = n.toDouble() / SAMPLE_RATE
                var sum = 0.0
                for (i in partials.indices) {
                    val decayDur = durationSec / (i * 0.5 + 1.0)
                    val env = exp(-4.5 * t / decayDur) * (if (t < 0.002) t / 0.002 else 1.0)
                    val amp = volume / (i * 1.6 + 1.0)
                    sum += sin(2.0 * PI * baseFreq * partials[i] * t) * amp * env
                }
                if (n < noiseSamples) {
                    val nEnv = 1.0 - (n.toDouble() / noiseSamples)
                    sum += (rng.nextDouble() * 2.0 - 1.0) * volume * 0.25 * nEnv
                }
                pcm[n] = (sum.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).roundToInt().toShort()
            }
            playPcm(pcm)
        }
    }

    fun thud(delayMs: Long = 0L, volume: Double = 0.9) {
        if (isMuted) return
        scope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (isMuted) return@launch
            val durationSec = 0.36
            val totalSamples = (SAMPLE_RATE * durationSec).toInt()
            val pcm = ShortArray(totalSamples)
            val rng = Random(System.nanoTime())
            var phase = 0.0
            var lpState = 0.0
            for (n in 0 until totalSamples) {
                val t = n.toDouble() / SAMPLE_RATE
                val freq = 38.0 + (150.0 - 38.0) * exp(-t / 0.08)
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val body = sin(phase) * volume * exp(-t / 0.11)
                var noise = 0.0
                if (t < 0.11) {
                    val raw = rng.nextDouble() * 2.0 - 1.0
                    lpState += 0.14 * (raw - lpState)
                    noise = lpState * volume * 0.6 * exp(-t / 0.035)
                }
                pcm[n] = ((body + noise).coerceIn(-0.95, 0.95) * Short.MAX_VALUE).roundToInt().toShort()
            }
            playPcm(pcm)
        }
    }

    fun ratchet(delayMs: Long = 0L, count: Int = 14, gapMs: Double = 60.0, volume: Double = 0.28) {
        if (isMuted) return
        scope.launch {
            if (delayMs > 0L) delay(delayMs)
            val rng = Random(System.nanoTime())
            for (i in 0 until count) {
                if (isMuted) return@launch
                val clickSamples = (SAMPLE_RATE * 0.028).toInt()
                val pcm = ShortArray(clickSamples)
                val centerFreq = 2600.0 + rng.nextDouble() * 900.0
                for (n in 0 until clickSamples) {
                    val t = n.toDouble() / SAMPLE_RATE
                    val env = exp(-t / 0.008)
                    val tone = sin(2.0 * PI * centerFreq * t)
                    val grit = (rng.nextDouble() * 2.0 - 1.0) * 0.45
                    pcm[n] = (((tone * 0.65 + grit) * volume * env).coerceIn(-0.95, 0.95) * Short.MAX_VALUE)
                        .roundToInt()
                        .toShort()
                }
                playPcm(pcm)
                delay((gapMs * (1.0 + i * 0.015)).toLong())
            }
        }
    }

    fun whoosh(delayMs: Long = 0L, durationSec: Double = 0.9, volume: Double = 0.25) {
        if (isMuted) return
        scope.launch {
            if (delayMs > 0L) delay(delayMs)
            if (isMuted) return@launch
            val totalSamples = (SAMPLE_RATE * durationSec).toInt()
            val pcm = ShortArray(totalSamples)
            val rng = Random(System.nanoTime())
            var lp = 0.0
            for (n in 0 until totalSamples) {
                val t = n.toDouble() / SAMPLE_RATE
                val p = t / durationSec
                val env = if (p < 0.4) p / 0.4 else (1.0 - p) / 0.6
                val alpha = (0.04 + 0.38 * p).coerceIn(0.02, 0.5)
                val raw = rng.nextDouble() * 2.0 - 1.0
                lp += alpha * (raw - lp)
                val sample = (raw - lp * 0.55) * volume * env.coerceAtLeast(0.0)
                pcm[n] = (sample.coerceIn(-0.95, 0.95) * Short.MAX_VALUE).roundToInt().toShort()
            }
            playPcm(pcm)
        }
    }

    fun tick() = clink(delayMs = 0L, baseFreq = 2400.0, volume = 0.14, durationSec = 0.18)

    fun success() {
        clink(delayMs = 0L, baseFreq = 1500.0, volume = 0.35, durationSec = 0.8)
        clink(delayMs = 120L, baseFreq = 2000.0, volume = 0.30, durationSec = 1.0)
    }

    private fun playPcm(pcm: ShortArray) {
        runCatching {
            val byteSize = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteSize.coerceAtLeast(4096))
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            val durMs = (pcm.size * 1000L) / SAMPLE_RATE + 80L
            scope.launch {
                delay(durMs)
                runCatching {
                    track.stop()
                    track.release()
                }
            }
        }
    }
}

@Composable
fun MetallicSteelBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = MetallicPalette.BgBase)

        // Top cool metallic radial light
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MetallicPalette.BgTopGlow, Color.Transparent),
                center = Offset(size.width * 0.5f, 0f),
                radius = size.maxDimension * 0.78f
            )
        )

        // Bottom warm furnace orange radial glow
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(MetallicPalette.Orange.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 1.05f),
                radius = size.maxDimension * 0.65f
            )
        )

        // Subtle brushed vertical steel texture lines
        val stepPx = 4.dp.toPx().coerceAtLeast(3f)
        var x = 0f
        while (x < size.width) {
            drawLine(
                color = Color.White.copy(alpha = 0.018f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1f
            )
            x += stepPx
        }

        // Edge vignette
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = size.maxDimension * 0.68f
            )
        )
    }
}

private fun buildHexagonPath(left: Float, top: Float, width: Float, height: Float): Path {
    return Path().apply {
        moveTo(left + width * 0.25f, top + height * 0.03f)
        lineTo(left + width * 0.75f, top + height * 0.03f)
        lineTo(left + width * 1.00f, top + height * 0.50f)
        lineTo(left + width * 0.75f, top + height * 0.97f)
        lineTo(left + width * 0.25f, top + height * 0.97f)
        lineTo(left + width * 0.00f, top + height * 0.50f)
        close()
    }
}

@Composable
fun MiniHexNutBadge(size: Dp = 46.dp) {
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outer = buildHexagonPath(0f, 0f, this.size.width, this.size.height)
            drawPath(
                path = outer,
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF6E757D), Color(0xFFE9EDF1), Color(0xFF8B929A),
                        Color(0xFFF6F8FA), Color(0xFF5D646B), Color(0xFFCFD5DB), Color(0xFF6E757D)
                    )
                )
            )
            val midPad = 2.dp.toPx()
            val mid = buildHexagonPath(midPad, midPad, this.size.width - midPad * 2, this.size.height - midPad * 2)
            drawPath(
                path = mid,
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFFA9B0B7), Color(0xFF5A6168), Color(0xFFD9DEE3),
                        Color(0xFF7D848B), Color(0xFFE7EBEF), Color(0xFFA9B0B7)
                    )
                )
            )
            val facePad = 5.dp.toPx()
            val face = buildHexagonPath(facePad, facePad, this.size.width - facePad * 2, this.size.height - facePad * 2)
            drawPath(
                path = face,
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFFC3C9CF), Color(0xFF8A9199), Color(0xFFAEB5BC)),
                    start = Offset.Zero,
                    end = Offset(this.size.width, this.size.height)
                )
            )
        }
        Text(
            text = "م",
            style = TextStyle(
                fontFamily = CairoFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 22.sp,
                color = MetallicPalette.OrangeDark,
                shadow = Shadow(color = Color.White.copy(alpha = 0.45f), offset = Offset(0f, 1f), blurRadius = 1f)
            )
        )
    }
}

private data class SparkParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val decay: Float
)

/**
 * Exact Kotlin/Compose implementation of the falling & bouncing metallic hex nut,
 * sparks burst, 360° spin, threaded hole, 'م' emblem, shine sweep, brand typography,
 * orange loading gauge, and synthesized metallic sound sequence.
 */
@Composable
fun BrandedSplashOverlay(
    onFinished: () -> Unit
) {
    var muted by remember { mutableStateOf(MetallicSoundEngine.isMuted) }
    val glowAlpha = remember { Animatable(0f) }
    val dropProgress = remember { Animatable(0f) }
    val spinDeg = remember { Animatable(0f) }
    val letterAlpha = remember { Animatable(0f) }
    val shineProgress = remember { Animatable(0f) }
    val brandAlpha = remember { Animatable(0f) }
    val brandOffsetDp = remember { Animatable(14f) }
    val gaugeAlpha = remember { Animatable(0f) }
    val gaugeProgress = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    val sparks = remember { mutableStateListOf<SparkParticle>() }
    var stageBottomCenter by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(Unit) {
        // Yield briefly so Android WindowManager/SurfaceSyncGroup completes initial frame transaction immediately.
        delay(45)

        // Synchronized metallic sound sequence
        launch {
            MetallicSoundEngine.clink(delayMs = 1120L, baseFreq = 1250.0, volume = 0.55, durationSec = 1.4)
            MetallicSoundEngine.thud(delayMs = 1120L, volume = 0.80)
            MetallicSoundEngine.clink(delayMs = 1500L, baseFreq = 1800.0, volume = 0.20, durationSec = 0.7)
            MetallicSoundEngine.ratchet(delayMs = 1350L, count = 16, gapMs = 65.0, volume = 0.30)
            MetallicSoundEngine.whoosh(delayMs = 2550L, durationSec = 0.9, volume = 0.22)
            MetallicSoundEngine.clink(delayMs = 3050L, baseFreq = 3000.0, volume = 0.18, durationSec = 1.2)
            MetallicSoundEngine.thud(delayMs = 2550L, volume = 0.45)
            MetallicSoundEngine.clink(delayMs = 5000L, baseFreq = 2100.0, volume = 0.28, durationSec = 0.9)
        }

        // Nut drop + bounce (0.25s -> 1.25s)
        launch {
            delay(250)
            dropProgress.animateTo(1f, animationSpec = tween(durationMillis = 1000, easing = LinearEasing))
        }

        // Sparks loop & bursts at 1.13s and 1.50s
        launch {
            delay(1130)
            repeat(60) {
                val ang = -PI * Random.nextDouble()
                val sp = 2.5 + Random.nextDouble() * 7.5
                sparks.add(
                    SparkParticle(
                        x = stageBottomCenter.x,
                        y = stageBottomCenter.y,
                        vx = (cos(ang) * sp * (if (Random.nextBoolean()) 1 else -1)).toFloat(),
                        vy = (sin(ang) * sp).toFloat(),
                        life = 1f,
                        decay = (0.014f + Random.nextFloat() * 0.02f)
                    )
                )
            }
            delay(370)
            repeat(22) {
                val ang = -PI * Random.nextDouble()
                val sp = 2.0 + Random.nextDouble() * 6.0
                sparks.add(
                    SparkParticle(
                        x = stageBottomCenter.x,
                        y = stageBottomCenter.y,
                        vx = (cos(ang) * sp * (if (Random.nextBoolean()) 1 else -1)).toFloat(),
                        vy = (sin(ang) * sp).toFloat(),
                        life = 1f,
                        decay = (0.016f + Random.nextFloat() * 0.02f)
                    )
                )
            }
        }

        // Physics tick for spark particles
        launch {
            while (isActive) {
                if (sparks.isNotEmpty()) {
                    for (idx in sparks.indices.reversed()) {
                        val p = sparks[idx]
                        p.vy += 0.42f
                        p.x += p.vx * 2.1f
                        p.y += p.vy * 2.1f
                        p.vx *= 0.985f
                        p.life -= p.decay
                        if (p.life <= 0f) {
                            sparks.removeAt(idx)
                        } else {
                            sparks[idx] = p.copy()
                        }
                    }
                }
                delay(16L)
            }
        }

        // Glow at 1.1s
        launch {
            delay(1100)
            glowAlpha.animateTo(1f, animationSpec = tween(1600, easing = FastOutSlowInEasing))
        }

        // 360° Spin at 1.35s
        launch {
            delay(1350)
            spinDeg.animateTo(360f, animationSpec = tween(1300, easing = FastOutSlowInEasing))
        }

        // 'م' emblem fade-in at 2.3s
        launch {
            delay(2300)
            letterAlpha.animateTo(1f, animationSpec = tween(800, easing = FastOutSlowInEasing))
        }

        // Brand title rise at 2.5s
        launch {
            delay(2500)
            launch { brandAlpha.animateTo(1f, animationSpec = tween(900, easing = FastOutSlowInEasing)) }
            launch { brandOffsetDp.animateTo(0f, animationSpec = tween(900, easing = FastOutSlowInEasing)) }
        }

        // Metallic diagonal shine sweep at 2.6s
        launch {
            delay(2600)
            shineProgress.animateTo(1f, animationSpec = tween(1200, easing = FastOutSlowInEasing))
        }

        // Bottom orange gauge at 2.8s -> 5.0s
        launch {
            delay(2800)
            launch { gaugeAlpha.animateTo(1f, animationSpec = tween(600)) }
            gaugeProgress.animateTo(1f, animationSpec = tween(2200, easing = FastOutSlowInEasing))
        }

        // Finish at 5.2s with smooth out transition
        delay(5200)
        launch { exitAlpha.animateTo(0f, animationSpec = tween(550)) }
        launch { exitScale.animateTo(1.06f, animationSpec = tween(550)) }
        delay(560)
        onFinished()
    }

    // Bounce Y & rotation matching CSS keyframe drop
    val dpOffsetY: Float
    val dropRot: Float
    val t = dropProgress.value
    when {
        t <= 0.001f -> {
            dpOffsetY = -520f
            dropRot = -40f
        }
        t < 0.62f -> {
            val k = (t / 0.62f).pow(1.4f)
            dpOffsetY = -520f * (1f - k)
            dropRot = -40f * (1f - k)
        }
        t < 0.76f -> {
            val k = sin(((t - 0.62f) / 0.14f) * PI).toFloat()
            dpOffsetY = -26f * k
            dropRot = 0f
        }
        t < 0.88f -> {
            dpOffsetY = 0f
            dropRot = 0f
        }
        t < 0.94f -> {
            val k = sin(((t - 0.88f) / 0.06f) * PI).toFloat()
            dpOffsetY = -6f * k
            dropRot = 0f
        }
        else -> {
            dpOffsetY = 0f
            dropRot = 0f
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
    ) {
        MetallicSteelBackdrop()

        // Sparks Particle Canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            stageBottomCenter = Offset(size.width * 0.5f, size.height * 0.44f)
            sparks.forEach { p ->
                val g = (150 + p.life * 90).toInt().coerceIn(0, 255)
                val b = (40 + p.life * 60).toInt().coerceIn(0, 255)
                val endX = p.x - p.vx * 2.2f
                val endY = p.y - p.vy * 2.2f
                drawLine(
                    color = Color(255, g, b, (p.life * 255).toInt().coerceIn(0, 255)),
                    start = Offset(p.x, p.y),
                    end = Offset(endX, endY),
                    strokeWidth = (1.6f * p.life + 0.4f).dp.toPx(),
                    cap = StrokeCap.Round,
                    blendMode = BlendMode.Plus
                )
            }
        }

        // Top-left Mute/Unmute Sound Toggle + Top-right Skip pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xB314161A),
                border = BorderStroke(1.dp, MetallicPalette.PanelBorder),
                modifier = Modifier.size(40.dp)
            ) {
                IconButton(
                    onClick = {
                        muted = !muted
                        MetallicSoundEngine.isMuted = muted
                    },
                    modifier = Modifier.testTag("splash_sound_toggle")
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (muted) "تشغيل الصوت" else "كتم الصوت",
                        tint = MetallicPalette.Steel,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x8814161A),
                border = BorderStroke(1.dp, MetallicPalette.PanelBorder),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onFinished() }
                    .testTag("splash_skip_button")
            ) {
                Text(
                    text = "تخطي",
                    style = MaterialTheme.typography.labelMedium,
                    color = MetallicPalette.Steel,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
        }

        // Center Stage + Brand Identity
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
        ) {
            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center
            ) {
                // Warm orange radial glow behind the nut
                Canvas(
                    modifier = Modifier
                        .size(320.dp)
                        .alpha(glowAlpha.value)
                ) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                MetallicPalette.Orange.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
                }

                // Falling, bouncing, 360-spinning metallic hex nut + threaded center + 'م' + shine sweep
                Box(
                    modifier = Modifier
                        .size(200.dp)
                        .offset(y = dpOffsetY.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val totalRotation = dropRot + spinDeg.value
                        rotate(degrees = totalRotation) {
                            val outer = buildHexagonPath(0f, 0f, size.width, size.height)
                            drawPath(
                                path = outer,
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color(0xFF6E757D), Color(0xFFE9EDF1), Color(0xFF8B929A),
                                        Color(0xFFF6F8FA), Color(0xFF5D646B), Color(0xFFCFD5DB),
                                        Color(0xFF7A828A), Color(0xFFEEF1F4), Color(0xFF6E757D)
                                    )
                                )
                            )

                            val midPad = 5.dp.toPx()
                            val mid = buildHexagonPath(midPad, midPad, size.width - midPad * 2, size.height - midPad * 2)
                            drawPath(
                                path = mid,
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        Color(0xFFA9B0B7), Color(0xFF5A6168), Color(0xFFD9DEE3),
                                        Color(0xFF7D848B), Color(0xFFE7EBEF), Color(0xFF656C73),
                                        Color(0xFFB9C0C7), Color(0xFFA9B0B7)
                                    )
                                )
                            )

                            val facePad = 11.dp.toPx()
                            val face = buildHexagonPath(facePad, facePad, size.width - facePad * 2, size.height - facePad * 2)
                            drawPath(
                                path = face,
                                brush = Brush.linearGradient(
                                    colors = listOf(Color(0xFFC3C9CF), Color(0xFF8A9199), Color(0xFFAEB5BC)),
                                    start = Offset.Zero,
                                    end = Offset(size.width, size.height)
                                )
                            )
                            drawPath(
                                path = face,
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                                    center = Offset(size.width * 0.30f, size.height * 0.25f),
                                    radius = size.minDimension * 0.45f
                                )
                            )

                            // Concentric bevel rings around center hole
                            val holeRadius = size.minDimension * 0.29f
                            drawCircle(color = Color(0xFF596067), radius = holeRadius + 7.dp.toPx(), style = Stroke(2.dp.toPx()))
                            drawCircle(color = Color(0xFFD4D9DE), radius = holeRadius + 5.dp.toPx(), style = Stroke(2.dp.toPx()))
                            drawCircle(color = Color(0xFF7C838B), radius = holeRadius + 3.dp.toPx(), style = Stroke(3.dp.toPx()))

                            // Dark center bore
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color(0xFF16191D), Color(0xFF07080A)),
                                    center = Offset(size.width * 0.5f, size.height * 0.44f),
                                    radius = holeRadius
                                ),
                                radius = holeRadius
                            )

                            // Internal metallic screw thread grooves
                            val threadRadius = holeRadius - 5.dp.toPx()
                            var deg = 0f
                            while (deg < 360f) {
                                drawArc(
                                    color = Color(0xFF969EA6).copy(alpha = 0.35f),
                                    startAngle = deg,
                                    sweepAngle = 3.5f,
                                    useCenter = false,
                                    topLeft = Offset(center.x - threadRadius, center.y - threadRadius),
                                    size = Size(threadRadius * 2f, threadRadius * 2f),
                                    style = Stroke(width = 6.dp.toPx())
                                )
                                deg += 11f
                            }
                        }

                        // Diagonal white metallic shine sweep clipped to hex contour
                        if (shineProgress.value in 0.01f..0.99f) {
                            val outer = buildHexagonPath(0f, 0f, size.width, size.height)
                            clipPath(outer) {
                                val bandX = (-0.6f + 1.9f * shineProgress.value) * size.width
                                val bandW = size.width * 0.34f
                                rotate(degrees = -18f, pivot = Offset(bandX + bandW / 2f, size.height * 0.5f)) {
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.75f), Color.Transparent),
                                            startX = bandX,
                                            endX = bandX + bandW
                                        ),
                                        topLeft = Offset(bandX, -size.height * 0.25f),
                                        size = Size(bandW, size.height * 1.5f)
                                    )
                                }
                            }
                        }
                    }

                    // Glowing orange 'م' emblem inside center hole
                    Text(
                        text = "م",
                        modifier = Modifier.alpha(letterAlpha.value),
                        style = TextStyle(
                            fontFamily = CairoFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 68.sp,
                            color = MetallicPalette.Orange,
                            shadow = Shadow(
                                color = MetallicPalette.Orange.copy(alpha = 0.55f),
                                offset = Offset(0f, 2f),
                                blurRadius = 18f
                            )
                        )
                    )
                }
            }

            Spacer(Modifier.height(34.dp))

            // Brand Typography: خردوات المامو / AL-MAMU HARDWARE / بإدارة أحمد نوار المامو
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset(y = brandOffsetDp.value.dp)
                    .alpha(brandAlpha.value)
            ) {
                Text(
                    text = "خردوات المامو",
                    style = TextStyle(
                        fontFamily = CairoFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 42.sp,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White, Color(0xFFC8CED4), Color(0xFF8B939B))
                        ),
                        shadow = Shadow(color = Color.Black.copy(alpha = 0.7f), offset = Offset(0f, 3f), blurRadius = 6f)
                    ),
                    textAlign = TextAlign.Center
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(1.dp)
                            .background(Brush.horizontalGradient(listOf(Color.Transparent, MetallicPalette.Orange)))
                    )
                    Text(
                        text = "AL-MAMU HARDWARE",
                        style = TextStyle(
                            fontFamily = CairoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            letterSpacing = 3.sp,
                            color = MetallicPalette.Orange
                        )
                    )
                    Box(
                        modifier = Modifier
                            .width(34.dp)
                            .height(1.dp)
                            .background(Brush.horizontalGradient(listOf(MetallicPalette.Orange, Color.Transparent)))
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "بإدارة",
                        style = MaterialTheme.typography.bodySmall,
                        color = MetallicPalette.TextMuted
                    )
                    Text(
                        text = "أحمد نوار المامو",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MetallicPalette.Steel
                    )
                }
            }
        }

        // Bottom Metallic Orange Loading Gauge
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 46.dp)
                .widthIn(max = 260.dp)
                .fillMaxWidth(0.64f)
                .alpha(gaugeAlpha.value)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF1B1F24))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(gaugeProgress.value.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(5.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    MetallicPalette.OrangeDark,
                                    MetallicPalette.Orange,
                                    MetallicPalette.OrangeGlowGold
                                )
                            )
                        )
                )
            }
            Spacer(Modifier.height(9.dp))
            Text(
                text = "جارٍ تجهيز المتجر…",
                style = MaterialTheme.typography.labelSmall,
                color = MetallicPalette.TextMuted,
                letterSpacing = 1.sp
            )
        }
    }
}
