package et.sera.nativeapp

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.cos

/** A small, offline, theme-aware moving wallpaper. No network, media decoder or touch handlers. */
@Composable internal fun SeraMessagingParticles(canvas:Color,modifier:Modifier=Modifier){
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle){mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(lifecycle){
        val observer=LifecycleEventObserver{_,_->resumed=lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        lifecycle.addObserver(observer)
        onDispose{lifecycle.removeObserver(observer)}
    }
    val policy=LocalSeraAdaptive.current
    val animate=resumed&&!policy.reduceMotion&&!policy.constrained&&ValueAnimator.areAnimatorsEnabled()
    val phase=if(animate){
        rememberInfiniteTransition(label="Sera fluid particles").animateFloat(
            initialValue=0f,targetValue=1f,
            animationSpec=infiniteRepeatable(tween(24000,easing=LinearEasing),RepeatMode.Restart),
            label="Particle drift")
    }else rememberUpdatedState(0f)
    val dark=canvas.luminance()<.5f
    val tint=if(dark)Color(0xFF8AD7CA)else Color(0xFF087E83)
    Canvas(modifier.testTag(if(animate)"sera_messaging_particles_animated" else "sera_messaging_particles_static")){
        val t=phase.value*2*PI
        // Closed periodic trajectories: no jump when the animation repeats.
        val count=if(policy.tier==SeraDeviceTier.PERFORMANCE)24 else 16
        for(i in 0 until count){
            val seed=i*2.399963229728653
            val baseX=((i*0.61803398875+.12)%1.0).toFloat()
            val baseY=((i*0.38196601125+.09)%1.0).toFloat()
            val x=(baseX+.035f*sin(t+seed).toFloat()).coerceIn(.025f,.975f)*size.width
            val y=(baseY+.045f*cos(t+seed).toFloat()).coerceIn(.025f,.975f)*size.height
            val radius=(1.5f+(i%4)*.75f).dp.toPx()
            val pulse=(.72+.28*sin(t+seed)).toFloat()
            val alpha=(if(dark).10f else .055f)*pulse
            drawCircle(tint.copy(alpha=alpha*.38f),radius*3f,Offset(x,y))
            drawCircle(tint.copy(alpha=alpha),radius,Offset(x,y))
        }
    }
}
