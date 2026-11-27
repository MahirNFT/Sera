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
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

// Official Sera Signature Direction 03 artwork, normalized to the 108-unit splash canvas.
private const val SIGNATURE_S = "M72.5 8C55.5 10 33.5 17.5 20 27.5C8 36.5 11 47 24.5 52.5C31.5 55.5 40 57 49 58.5C54.5 54.5 57 50 53 45.5C50.5 42.5 45 40 38 37.5C45 33 54.5 30.5 63 27C72 23 77 15 78 9C78 7.5 75.5 7.5 72.5 8Z M49.5 41.5C63.5 43.5 77.5 50.5 81.5 59.5C86.5 71.5 73.5 82 55.5 90.5C44 96 29 99.5 15.5 102C13 102.5 12.5 100.5 14 96.5C18 84.5 27 76.5 38.5 71C49.5 66 60.5 61 61 54.5C62 50 58 45.5 49.5 41.5Z"
private const val SIGNATURE_ACCENT = "M86.5 8L93.5 8Q96 8 96 10.5L96 17.5Q96 20 93.5 20L86.5 20Q84 20 84 17.5L84 10.5Q84 8 86.5 8Z"
private val signatureTitanium = Color(0xFF414B60)
private val signatureSilverSlate = Color(0xFF8292AD)
private val signatureBackdrop = Color(0xFFF2F4F7)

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
    val logoPath = remember { PathParser().parsePathString(SIGNATURE_S).toPath() }
    val upperPath = remember { PathParser().parsePathString(SIGNATURE_S.substringBefore("Z ")+"Z").toPath() }
    val lowerPath = remember { PathParser().parsePathString(SIGNATURE_S.substringAfter("Z ")).toPath() }
    val accentPath = remember { PathParser().parsePathString(SIGNATURE_ACCENT).toPath() }

    LaunchedEffect(Unit) {
        val animationsEnabled = ValueAnimator.areAnimatorsEnabled()
        if (animationsEnabled) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 750, easing = LinearEasing)
            )
        } else {
            progress.snapTo(1f)
        }
        // Hold at the clean white endpoint if authentication still needs time.
        snapshotFlow { readyNow.value }.first { it }
        onWhiteNow.value()
        if (animationsEnabled) {
            overlayOpacity.animateTo(0f, tween(durationMillis = 150))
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
                drawRect(signatureBackdrop)

                // Scene 1: logo awakens; scene 2: almost-imperceptible rotation.
                val awaken = smoothSegment(frame, 0.02f, 0.22f)
                val breathe = smoothSegment(frame, 0.22f, 0.48f)
                val expansion = smoothSegment(frame, 0.50f, 0.92f)
                val logoScale = 0.92f + 0.08f * awaken + 0.045f * breathe +
                    3.35f * expansion
                val tilt = if (frame < 0.50f)
                    (1.2 * sin((frame / 0.50f).toDouble() * PI)).toFloat() else 0f
                val visibility = (0.86f + 0.14f * awaken).coerceIn(0f, 1f)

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
                    if (expansion > 0f) {
                        drawPath(
                            logoPath,
                            color = Color.White,
                            style = Stroke(
                                width = 520f * expansion.pow(2.15f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                    drawPath(upperPath, color = signatureTitanium.copy(alpha = visibility * (1f-expansion)))
                    drawPath(lowerPath, color = signatureSilverSlate.copy(alpha = visibility * (1f-expansion)))
                    if (expansion < 0.76f) {
                        drawPath(accentPath, color = signatureSilverSlate.copy(alpha = 1f - expansion / 0.76f))
                    }
                }
            }
        }
    }
}
