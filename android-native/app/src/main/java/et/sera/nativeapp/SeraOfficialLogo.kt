package et.sera.nativeapp
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale

/** Full-color official mark; never tint. Neutral backing preserves contrast. */
@Composable internal fun SeraOfficialLogo(modifier:Modifier=Modifier, size:Dp=30.dp){
    Box(modifier.size(size).background(Color.White,RoundedCornerShape(6.dp)).padding(1.dp),contentAlignment=Alignment.Center){
        Image(painterResource(R.drawable.sera_signature_mark),contentDescription="Sera",modifier=Modifier.size(size-2.dp),contentScale=ContentScale.Fit)
    }
}
