package et.sera.nativeapp

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable internal fun SeraCameraCorners(file:NativeChatSelection,onDismiss:()->Unit,onApply:(FloatArray)->Unit){
    val language=androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    fun tr(s:String)=seraCameraLabel(language,s)
    var bitmap by remember(file){mutableStateOf<android.graphics.Bitmap?>(null)}
    var suggested by remember(file){mutableStateOf<FloatArray?>(null)}
    var points by remember(file){mutableStateOf(listOf(Offset(.06f,.06f),Offset(.94f,.06f),Offset(.94f,.94f),Offset(.06f,.94f)))}
    LaunchedEffect(file){bitmap=withContext(Dispatchers.Default){BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size,BitmapFactory.Options().apply{inSampleSize=2})}}
    LaunchedEffect(file){suggested=withContext(Dispatchers.Default){runCatching{seraCameraSuggestEdges(file)}.getOrNull()}}
    DisposableEffect(file){onDispose{bitmap?.recycle()}}
    AlertDialog(onDismissRequest=onDismiss,title={Text(tr("Correct document edges"))},text={
        Column{Text(tr("Drag the four teal corners to match the page."))
            if(suggested!=null)TextButton(onClick={suggested?.let{v->points=(0..3).map{i->Offset(v[2*i],v[2*i+1])}}}){Text(tr("Suggest edges"))}
            val image=bitmap
            if(image!=null)Box(Modifier.fillMaxWidth().aspectRatio(image.width.toFloat()/image.height).heightIn(max=360.dp)){
                Image(image.asImageBitmap(),tr("Document"),Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                val latest by rememberUpdatedState(points)
                Canvas(Modifier.fillMaxSize().pointerInput(file){
                    var index=-1
                    detectDragGestures(onDragStart={p->index=latest.indices.minByOrNull{i->(Offset(latest[i].x*size.width,latest[i].y*size.height)-p).getDistance()}?:-1},onDragEnd={index=-1},onDragCancel={index=-1}){change,delta->
                        if(index>=0){change.consume();val old=latest[index];val next=Offset((old.x+delta.x/size.width).coerceIn(0f,1f),(old.y+delta.y/size.height).coerceIn(0f,1f));points=latest.mapIndexed{i,v->if(i==index)next else v}}
                    }
                }){val positions=points.map{Offset(it.x*size.width,it.y*size.height)};val path=Path().apply{moveTo(positions[0].x,positions[0].y);positions.drop(1).forEach{lineTo(it.x,it.y)};close()};drawPath(path,Color(0xFF43D6C8).copy(alpha=.16f));positions.forEachIndexed{i,p->drawLine(Color(0xFF43D6C8),p,positions[(i+1)%4],strokeWidth=3.dp.toPx());drawCircle(Color.White,10.dp.toPx(),p);drawCircle(Color(0xFF087E83),7.dp.toPx(),p)}}
            }else CircularProgressIndicator()
        }
    },confirmButton={TextButton(enabled=bitmap!=null,onClick={onApply(points.flatMap{listOf(it.x,it.y)}.toFloatArray())}){Text(tr("Correct"))}},dismissButton={TextButton(onClick=onDismiss){Text(tr("Cancel"))}})
}
