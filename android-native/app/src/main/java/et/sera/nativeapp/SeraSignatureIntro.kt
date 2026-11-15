package et.sera.nativeapp

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

// Official Sera Signature Direction 03 artwork, normalized to the 108-unit splash canvas.
internal const val SERA_LOGO_UPPER = "M125 10C91 14 47 29 20 49C-4 67 2 88 29 99C43 105 60 108 78 111C89 103 94 94 86 85C81 79 70 74 56 69C70 60 89 55 106 48C124 40 134 24 136 12C136 9 131 9 125 10Z"
internal const val SERA_LOGO_LOWER = "M79 77C107 81 135 95 143 113C153 137 127 158 91 175C68 186 38 193 11 198C6 199 5 195 8 187C16 163 34 147 57 136C79 126 101 116 102 103C104 94 96 85 79 77Z"
internal const val SERA_LOGO_ACCENT = "M153 10H167A5 5 0 0 1 172 15V29A5 5 0 0 1 167 34H153A5 5 0 0 1 148 29V15A5 5 0 0 1 153 10Z"
private val signatureTeal = Color(0xFF0D7C86)
private val signaturePurple = Color(0xFF7C3AED)

private fun smoothSegment(position: Float, start: Float, end: Float): Float {
    val t = ((position - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * The platform splash is the static first frame. This draws the signature
 * expansion on top of the REAL app while session restoration happens.
 *
 * Never run for a warm start, saved-instance restoration, or deep link.
 * A system-disabled animation skips the sequence entirely.
 */
@Composable
internal fun SeraSignatureIntro(
    destinationReady: Boolean,
    onWhiteFrame: () -> Unit,
    onComplete: () -> Unit
) {
    val progress = remember { Animatable(0f) }
    val overlayOpacity = remember { Animatable(1f) }
    val readyNow = rememberUpdatedState(destinationReady)
    val onWhiteNow = rememberUpdatedState(onWhiteFrame)
    val onCompleteNow = rememberUpdatedState(onComplete)
    val upper = remember { PathParser().parsePathString(SERA_LOGO_UPPER).toPath() }
    val lower = remember { PathParser().parsePathString(SERA_LOGO_LOWER).toPath() }
    val accentPath = remember { PathParser().parsePathString(SERA_LOGO_ACCENT).toPath() }

    LaunchedEffect(Unit) {
        val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
        if (animationsEnabled) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1700, easing = LinearEasing)
            )
        } else {
            progress.snapTo(1f)
        }
        // Hold at the clean white endpoint if authentication still needs time.
        while (!readyNow.value) delay(32)
        onWhiteNow.value()
        if (animationsEnabled) {
            overlayOpacity.animateTo(0f, tween(durationMillis = 230))
        }
        onCompleteNow.value()
    }

    Box(
        modifier = Modifier.fillMaxSize()
            .alpha(overlayOpacity.value)
            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val frame = progress.value
            if (frame >= 0.94f) {
                drawRect(Color.White)
            } else {
                drawRect(Color.White)

                // Scene 1: logo awakens; scene 2: almost-imperceptible rotation.
                val awaken = smoothSegment(frame, 0.02f, 0.22f)
                val breathe = smoothSegment(frame, 0.22f, 0.48f)
                val expansion = smoothSegment(frame, 0.50f, 0.92f)
                val logoScale = 0.92f + 0.08f * awaken + 0.045f * breathe +
                    3.35f * expansion
                val tilt = if (frame < 0.50f)
                    (1.2 * sin((frame / 0.50f).toDouble() * PI)).toFloat() else 0f
                val visibility = (1f - expansion).coerceIn(0f, 1f)

                // Scale the ORIGINAL vector geometry. The silhouette itself
                // grows a rounded white boundary until the entire screen is white.
                val baseSize = minOf(size.width * 0.53f, size.height * 0.26f)
                val pixelsPerUnit = baseSize / 108f
                withTransform({
                    translate(
                        left = size.width / 2f - 54f,
                        top = size.height / 2f - 54f
                    )
                    scale(
                        scaleX = pixelsPerUnit * logoScale,
                        scaleY = pixelsPerUnit * logoScale,
                        pivot = Offset(54f, 54f)
                    )
                    rotate(tilt, pivot = Offset(54f, 54f))
                }) {
                    withTransform({ translate(10f,3f); scale(.5f,.5f,pivot=Offset.Zero) }) {
                        drawPath(upper, color = signatureTeal.copy(alpha = visibility))
                        drawPath(lower, color = signaturePurple.copy(alpha = visibility))
                        drawPath(accentPath, color = signaturePurple.copy(alpha = visibility))
                    }
                }
            }
        }
    }
}
