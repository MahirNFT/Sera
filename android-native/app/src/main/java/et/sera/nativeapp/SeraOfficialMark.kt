package et.sera.nativeapp

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The full-color signature is never tinted by the active theme. */
@Composable internal fun SeraOfficialMark(size:Dp=28.dp,modifier:Modifier=Modifier,description:String?=null){
    Image(painter=painterResource(R.drawable.sera_signature_mark),contentDescription=description,modifier=modifier.size(size))
}
