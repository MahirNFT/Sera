package et.sera.nativeapp

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SeraCameraStroke(val points:List<Offset>,val color:Int,val width:Float)

/** All coordinates are normalized to the exact image bounds, not screen pixels. */
@Composable internal fun SeraCameraMarkup(file:NativeChatSelection,onDismiss:()->Unit,onApply:(List<SeraCameraStroke>)->Unit){
    val language=LocalConfiguration.current.locales[0].language
    fun tr(s:String)=seraCameraLabel(language,s)
    var bitmap by remember(file){mutableStateOf<android.graphics.Bitmap?>(null)}
    var strokes by remember(file){mutableStateOf<List<SeraCameraStroke>>(emptyList())}
    var active by remember{mutableStateOf<List<Offset>>(emptyList())}
    var color by remember{mutableStateOf(Color(0xFF43D6C8))}
    var width by remember{mutableFloatStateOf(.012f)}
    val currentColor by rememberUpdatedState(color)
    val currentWidth by rememberUpdatedState(width)
    val currentStrokes by rememberUpdatedState(strokes)
    LaunchedEffect(file){bitmap=withContext(Dispatchers.Default){BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size,BitmapFactory.Options().apply{inSampleSize=2})}}
    DisposableEffect(file){onDispose{bitmap?.recycle()}}
    AlertDialog(onDismissRequest=onDismiss,title={Text(tr("Draw on photo"))},text={
        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
            val image=bitmap
            if(image!=null)Box(Modifier.fillMaxWidth().aspectRatio(image.width.toFloat()/image.height).heightIn(max=320.dp)){
                Image(image.asImageBitmap(),tr("Captured photo"),Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
                Canvas(Modifier.fillMaxSize().pointerInput(file){
                    fun normalize(p:Offset)=Offset((p.x/size.width).coerceIn(0f,1f),(p.y/size.height).coerceIn(0f,1f))
                    var points=mutableListOf<Offset>();var ink=Color.White;var thickness=.012f
                    detectDragGestures(onDragStart={p->points=mutableListOf(normalize(p));ink=currentColor;thickness=currentWidth;active=points.toList()},onDragEnd={
                        if(points.size>1&&currentStrokes.size<30)strokes=currentStrokes+SeraCameraStroke(points.toList(),ink.toArgb(),thickness)
                        active=emptyList()
                    },onDragCancel={active=emptyList()}){change,_->
                        change.consume();if(points.size<600){points.add(normalize(change.position));active=points.toList()}
                    }
                }){
                    fun drawStroke(points:List<Offset>,ink:Color,thickness:Float){points.zipWithNext().forEach{(a,b)->drawLine(ink,Offset(a.x*size.width,a.y*size.height),Offset(b.x*size.width,b.y*size.height),strokeWidth=thickness*minOf(size.width,size.height),cap=androidx.compose.ui.graphics.StrokeCap.Round)}}
                    strokes.forEach{drawStroke(it.points,Color(it.color),it.width)};drawStroke(active,color,width)
                }
            }else CircularProgressIndicator()
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                listOf(Color(0xFF43D6C8),Color.White,Color.Black,Color(0xFFF44F63),Color(0xFFFFD34A)).forEachIndexed{i,ink->
                    TextButton(onClick={color=ink},contentPadding=PaddingValues(3.dp)){Box(Modifier.size(if(color==ink)27.dp else 21.dp).background(ink,CircleShape))}
                }
            }
            Text(tr("Brush size"));Slider(value=width,onValueChange={width=it},valueRange=.005f.. .04f)
            Row{TextButton(enabled=strokes.isNotEmpty(),onClick={strokes=strokes.dropLast(1)}){Text(tr("Undo"))};TextButton(onClick={strokes=emptyList()}){Text(tr("Clear"))}}
        }
    },confirmButton={TextButton(enabled=strokes.isNotEmpty(),onClick={onApply(strokes)}){Text(tr("Apply"))}},dismissButton={TextButton(onClick=onDismiss){Text(tr("Cancel"))}})
}
