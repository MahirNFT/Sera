package et.sera.nativeapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Native, scalable rendering of the approved deep-teal / violet security artwork. */
internal val seraUnlockWhite = Color(0xFFF6FBFF)
internal val seraUnlockMuted = Color(0xFFB4D1DA)
internal val seraUnlockTeal = Color(0xFF1DD5D1)
internal val seraUnlockViolet = Color(0xFF9343F5)

@Composable
internal fun SeraUnlockBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize().testTag("sera_unlock_backdrop")) {
        drawRect(brush = Brush.linearGradient(
            colors = listOf(Color(0xFF052736), Color(0xFF062D3C), Color(0xFF071C35)),
            start = Offset.Zero, end = Offset(size.width * 0.86f, size.height)
        ))
        // Radial washes, not bitmap artwork: scale to small and large Android screens.
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x70473DDD), Color(0x283A29A6), Color.Transparent),
                center = Offset(-size.width * 0.07f, size.height * 0.02f),
                radius = size.width * 1.18f
            ),
            radius = size.width * 1.18f,
            center = Offset(-size.width * 0.07f, size.height * 0.02f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x8245D5CF), Color(0x3335A8B7), Color.Transparent),
                center = Offset(size.width * 1.10f, size.height * 0.34f),
                radius = size.width * 1.06f
            ),
            center = Offset(size.width * 1.10f, size.height * 0.34f),
            radius = size.width * 1.06f
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0x702E23AD), Color(0x2528579D), Color.Transparent),
                center = Offset(size.width * 0.93f, size.height * 1.05f),
                radius = size.width * 0.88f
            ),
            center = Offset(size.width * 0.93f, size.height * 1.05f),
            radius = size.width * 0.88f
        )
        val topWave = Path().apply {
            moveTo(0f, 0f)
            lineTo(size.width * 0.48f, 0f)
            cubicTo(size.width * 0.33f, size.height * 0.065f,
                size.width * 0.22f, size.height * 0.095f,
                0f, size.height * 0.16f)
            close()
        }
        drawPath(topWave, color = seraUnlockViolet.copy(alpha = 0.19f))
        val bottomWave = Path().apply {
            moveTo(size.width * 0.56f, size.height)
            cubicTo(size.width * 0.78f, size.height * 0.94f,
                size.width * 0.93f, size.height * 0.87f,
                size.width, size.height * 0.78f)
            lineTo(size.width, size.height)
            close()
        }
        drawPath(bottomWave, brush = Brush.linearGradient(listOf(
            seraUnlockViolet.copy(alpha = 0.12f),
            seraUnlockViolet.copy(alpha = 0.55f)
        ), start = Offset(size.width * 0.56f, size.height),
            end = Offset(size.width, size.height * 0.8f)))
    }
}

/**
 * Visual prompt affordance only. Unlock still happens exclusively through
 * Android's biometric/credential dialog, never this Compose icon.
 */
@Composable
internal fun SeraUnlockOrb(method: String, onClick: () -> Unit) {
    val biometric = method == SeraUnlockPolicy.BIOMETRIC
    val actionDescription = stringResource(
        if (biometric) R.string.sera_unlock_biometric else R.string.sera_unlock_device
    )
    Box(
        Modifier.size(158.dp)
            .testTag("sera_unlock_primary")
            .semantics { contentDescription = actionDescription }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null, role = Role.Button, onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0x565C50F5), Color(0x1F10C4D6), Color.Transparent)),
                radius = size.minDimension * 0.49f
            )
            drawCircle(
                brush = Brush.sweepGradient(listOf(seraUnlockTeal, Color(0xFF73CFE9),
                    seraUnlockViolet, seraUnlockViolet.copy(alpha = 0.64f), seraUnlockTeal)),
                radius = size.minDimension * 0.41f,
                style = Stroke(width = 5.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF0B4F68), Color(0xFF112A50))),
                radius = size.minDimension * 0.37f
            )
            drawCircle(
                color = seraUnlockWhite.copy(alpha = 0.13f),
                radius = size.minDimension * 0.48f,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
        Icon(
            imageVector = if (biometric) Icons.Outlined.Fingerprint else Icons.Outlined.Lock,
            contentDescription = null,
            tint = seraUnlockWhite,
            modifier = Modifier.size(59.dp)
        )
    }
}
