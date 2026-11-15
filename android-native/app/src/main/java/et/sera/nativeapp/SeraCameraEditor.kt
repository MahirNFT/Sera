package et.sera.nativeapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.hypot

/** Small, bounded JPEG transformations; edits never overwrite the original selection. */
private fun cameraEditBitmap(file:NativeChatSelection,edit:(Bitmap)->Bitmap):NativeChatSelection{
    require(file.mime=="image/jpeg")
    val original=BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size)?:error("Unreadable image")
    var output:Bitmap?=null
    try{
        val result=edit(original);output=result
        val stream=ByteArrayOutputStream();var q=90
        do{stream.reset();check(result.compress(Bitmap.CompressFormat.JPEG,q,stream));q-=10}while(stream.size()>SERA_CAMERA_LIMIT&&q>=40)
        require(stream.size() in 1..SERA_CAMERA_LIMIT){"Edited image is too large"}
        return file.copy(bytes=stream.toByteArray())
    }finally{output?.takeIf{it!==original}?.recycle();original.recycle()}
}
internal fun seraCameraDraw(file:NativeChatSelection,strokes:List<SeraCameraStroke>):NativeChatSelection{
    require(strokes.size in 1..30&&strokes.all{it.points.size in 2..600&&it.width in .005f.. .04f&&it.points.all{p->p.x in 0f..1f&&p.y in 0f..1f}})
    return cameraEditBitmap(file){original->
        val result=original.copy(Bitmap.Config.ARGB_8888,true)
        val canvas=Canvas(result)
        strokes.forEach{stroke->
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=stroke.color;strokeWidth=stroke.width*minOf(result.width,result.height);strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND;style=Paint.Style.STROKE}
            val path=android.graphics.Path();stroke.points.forEachIndexed{i,p->if(i==0)path.moveTo(p.x*result.width,p.y*result.height)else path.lineTo(p.x*result.width,p.y*result.height)}
            canvas.drawPath(path,paint)
        };result
    }
}
internal fun seraCameraText(file:NativeChatSelection,text:String,top:Boolean):NativeChatSelection{
    require(text.isNotBlank()&&text.length<=80)
    return cameraEditBitmap(file){original->
        val result=original.copy(Bitmap.Config.ARGB_8888,true)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.WHITE;textSize=(result.width/22f).coerceAtLeast(14f);typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL);setShadowLayer(3f,1f,2f,android.graphics.Color.BLACK)}
        val maxWidth=result.width*.88f
        if(paint.measureText(text)>maxWidth)paint.textSize*=maxWidth/paint.measureText(text)
        Canvas(result).drawText(text,result.width*.06f,if(top)result.height*.10f else result.height*.91f,paint)
        result
    }
}
/** Conservative high-contrast paper bounds. Suggestions require a bright interior
 * and darker surrounding edges; uncertain photos retain the manual four-corner tool. */
internal fun seraCameraSuggestEdges(file:NativeChatSelection):FloatArray?{
    val original=BitmapFactory.decodeByteArray(file.bytes,0,file.bytes.size,BitmapFactory.Options().apply{inSampleSize=4})?:return null
    val scaled=Bitmap.createScaledBitmap(original,96,96,true)
    try{
        val pixels=IntArray(96*96);scaled.getPixels(pixels,0,96,0,0,96,96)
        fun luma(p:Int)=((p shr 16 and 255)*30+(p shr 8 and 255)*59+(p and 255)*11)/100
        val gray=pixels.map(::luma);val bright=gray.count{it>=195}
        if(bright<96*96*.18||bright>96*96*.88)return null
        val rows=(0 until 96).filter{y->(0 until 96).count{x->gray[y*96+x]>=195}>=38}
        val cols=(0 until 96).filter{x->(0 until 96).count{y->gray[y*96+x]>=195}>=38}
        if(rows.size<35||cols.size<35)return null
        val t=rows.first();val b=rows.last();val l=cols.first();val r=cols.last()
        if(t<2||l<2||b>93||r>93||b-t<35||r-l<35)return null
        val inner=(t..b).sumOf{y->(l..r).count{x->gray[y*96+x]>=195}}
        if(inner.toFloat()/((b-t+1)*(r-l+1))<.65f)return null
        val outer=(0 until 96).sumOf{y->(0 until 96).count{x->(x<l||x>r||y<t||y>b)&&gray[y*96+x]>=195}}
        if(outer.toFloat()/(96*96-(b-t+1)*(r-l+1))>.25f)return null
        return floatArrayOf(l/96f,t/96f,(r+1)/96f,t/96f,(r+1)/96f,(b+1)/96f,l/96f,(b+1)/96f)
    }finally{if(scaled!==original)scaled.recycle();original.recycle()}
}
internal fun seraCameraDeskew(file:NativeChatSelection,corners:FloatArray):NativeChatSelection{
    require(corners.size==8&&corners.all{it in 0f..1f})
    // Ordered clockwise: TL, TR, BR, BL. Reject collapsed or self-intersecting quads.
    val cross=(0..3).map{i->val j=(i+1)%4;val k=(i+2)%4;(corners[j*2]-corners[i*2])*(corners[k*2+1]-corners[j*2+1])-(corners[j*2+1]-corners[i*2+1])*(corners[k*2]-corners[j*2])}
    require(cross.all{it>.015f}){"Keep all four document corners in order"}
    return cameraEditBitmap(file){original->
        val src=FloatArray(8){i->corners[i]*if(i%2==0)original.width else original.height}
        fun distance(a:Int,b:Int)=hypot((src[a*2]-src[b*2]).toDouble(),(src[a*2+1]-src[b*2+1]).toDouble())
        val w=maxOf(distance(0,1),distance(3,2)).toInt().coerceIn(32,2000)
        val h=maxOf(distance(0,3),distance(1,2)).toInt().coerceIn(32,2000)
        val dst=floatArrayOf(0f,0f,w.toFloat(),0f,w.toFloat(),h.toFloat(),0f,h.toFloat())
        val transform=Matrix();check(transform.setPolyToPoly(src,0,dst,0,4)){"Could not correct document"}
        Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also{output->Canvas(output).apply{drawColor(android.graphics.Color.WHITE);drawBitmap(original,transform,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))}}
    }
}
internal fun seraCameraVideoDuration(context:Context,file:NativeChatSelection):Long{
    val temp=File.createTempFile("duration-",".mp4",context.cacheDir)
    val r=MediaMetadataRetriever()
    try{temp.writeBytes(file.bytes);r.setDataSource(temp.path);return r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf{it>0}?:error("Video duration unavailable")}
    finally{runCatching{r.release()};temp.delete()}
}
/** Lossless MP4 remux. Start snaps to next video sync frame so the result is independently decodable. */
internal fun seraCameraTrim(context:Context,file:NativeChatSelection,startMs:Long,endMs:Long,mute:Boolean):NativeChatSelection{
    require(file.mime=="video/mp4"&&startMs>=0&&endMs-startMs>=500)
    val source=File.createTempFile("clip-in-",".mp4",context.cacheDir)
    val destination=File.createTempFile("clip-out-",".mp4",context.cacheDir)
    val extractor=MediaExtractor();var muxer:MediaMuxer?=null;var started=false
    try{
        source.writeBytes(file.bytes);extractor.setDataSource(source.path)
        val video=(0 until extractor.trackCount).firstOrNull{extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true}?:error("No video track")
        extractor.selectTrack(video);extractor.seekTo(startMs*1000,MediaExtractor.SEEK_TO_NEXT_SYNC)
        val actual=extractor.sampleTime
        require(actual>=0&&actual<endMs*1000){"No keyframe in selected range. Choose a longer clip."}
        extractor.unselectTrack(video)
        val out=MediaMuxer(destination.path,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);muxer=out
        val map=linkedMapOf<Int,Int>()
        for(i in 0 until extractor.trackCount){
            val format=extractor.getTrackFormat(i);val mime=format.getString(MediaFormat.KEY_MIME).orEmpty()
            if(i==video||(!mute&&mime.startsWith("audio/"))){map[i]=out.addTrack(format);extractor.selectTrack(i)}
        }
        val format=extractor.getTrackFormat(video)
        if(format.containsKey(MediaFormat.KEY_ROTATION)){val rotation=format.getInteger(MediaFormat.KEY_ROTATION);if(rotation in listOf(0,90,180,270))out.setOrientationHint(rotation)}
        out.start();started=true;extractor.seekTo(actual,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val buffer=ByteBuffer.allocateDirect(SERA_CAMERA_LIMIT);val info=MediaCodec.BufferInfo()
        var videoSamples=0
        while(extractor.sampleTrackIndex>=0){
            val track=extractor.sampleTrackIndex;val time=extractor.sampleTime
            if(time>=endMs*1000)break
            if(time>=actual&&track in map){
                buffer.clear();val count=extractor.readSampleData(buffer,0)
                if(count<0)break
                val flags=if(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC !=0)MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                info.set(0,count,time-actual,flags);out.writeSampleData(map.getValue(track),buffer,info)
                if(track==video)videoSamples++
            }
            if(!extractor.advance())break
        }
        require(videoSamples>0){"Empty clip"}
        out.stop();started=false;out.release();muxer=null
        require(destination.length() in 1..SERA_CAMERA_LIMIT.toLong()){"Edited video exceeds 5 MB"}
        val retriever=MediaMetadataRetriever()
        val duration=try{retriever.setDataSource(destination.path);retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull()?:error("Could not validate clip")}finally{retriever.release()}
        require(duration>0)
        return file.copy(bytes=destination.readBytes(),durationMs=duration)
    }finally{if(started)runCatching{muxer?.stop()};runCatching{muxer?.release()};extractor.release();source.delete();destination.delete()}
}
