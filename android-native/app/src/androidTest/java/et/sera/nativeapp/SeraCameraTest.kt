package et.sera.nativeapp

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class SeraCameraTest{
    @get:Rule val compose=createComposeRule()
    @Test fun captureReviewThenExplicitlyAddToChat(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName,Manifest.permission.CAMERA)
        var result by mutableStateOf<List<NativeChatSelection>>(emptyList())
        var open by mutableStateOf(true)
        compose.setContent{MaterialTheme{if(open)SeraCameraScreen("Test recipient",{open=false},{result=it;open=false})}}
        compose.waitUntil(20000){compose.onAllNodes(hasContentDescription("Take photo") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Take photo").performClick()
        compose.waitUntil(20000){compose.onAllNodesWithText("Add to chat").fetchSemanticsNodes().isNotEmpty()}
        compose.runOnIdle{assertTrue(result.isEmpty())}
        compose.onNodeWithText("Add to chat").performClick()
        compose.waitUntil(10000){result.isNotEmpty()}
        compose.runOnIdle{assertEquals(1,result.size);assertEquals("image/jpeg",result.first().mime);assertTrue(result.first().bytes.size in 1..SERA_CAMERA_LIMIT)}
    }
    @Test fun photoNormalizationRotationAndPdfExport(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("camera-test",".jpg",context.cacheDir)
        val original=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888)
        try{
            file.outputStream().use{assertTrue(original.compress(Bitmap.CompressFormat.JPEG,90,it))}
            val photo=seraCameraPhoto(file)
            val rotated=seraCameraRotate(photo)
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(rotated.bytes,0,rotated.bytes.size,bounds)
            assertEquals(480,bounds.outWidth);assertEquals(640,bounds.outHeight)
            val pdf=seraCameraDocument(listOf(photo,rotated))
            assertEquals("application/pdf",pdf.mime);assertEquals("%PDF-",String(pdf.bytes,0,5));assertTrue(pdf.bytes.size<=SERA_CAMERA_LIMIT)
        }finally{file.delete();original.recycle()}
    }
    @Test fun realVideoCaptureAndTrimRemainPrivate(){
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        instrumentation.uiAutomation.grantRuntimePermission(context.packageName,Manifest.permission.CAMERA)
        var result by mutableStateOf<List<NativeChatSelection>>(emptyList())
        var open by mutableStateOf(true)
        compose.setContent{MaterialTheme{if(open)SeraCameraScreen("Test recipient",{open=false},{result=it;open=false})}}
        compose.onNodeWithText("VIDEO").performClick()
        compose.waitUntil(25000){compose.onAllNodes(hasContentDescription("Record video") and isEnabled()).fetchSemanticsNodes().isNotEmpty()}
        compose.onNodeWithContentDescription("Record video").performClick()
        compose.waitUntil(20000){compose.onAllNodesWithContentDescription("Stop recording").fetchSemanticsNodes().isNotEmpty()}
        // Allow real camera frames and a valid MP4 duration.
        android.os.SystemClock.sleep(3500)
        compose.onNodeWithContentDescription("Stop recording").performClick()
        compose.waitUntil(25000){compose.onAllNodesWithText("Add to chat").fetchSemanticsNodes().isNotEmpty()}
        compose.runOnIdle{assertTrue(result.isEmpty())}
        compose.onNodeWithText("Add to chat").performClick()
        compose.waitUntil(10000){result.isNotEmpty()}
        compose.runOnIdle{assertEquals(1,result.size);assertEquals("video/mp4",result.first().mime)}
        val video=result.first()
        val duration=seraCameraVideoDuration(context,video)
        assertTrue(duration>=500)
        val edited=seraCameraTrim(context,video,0,duration,true)
        assertTrue(edited.bytes.size in 1..SERA_CAMERA_LIMIT)
        assertTrue(seraCameraVideoDuration(context,edited)>0)
    }
    @Test fun textAndPerspectiveEditsProduceValidImages(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("document-test",".jpg",context.cacheDir)
        val bitmap=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888)
        try{
            bitmap.eraseColor(android.graphics.Color.WHITE)
            file.outputStream().use{assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,90,it))}
            val original=seraCameraPhoto(file)
            val text=seraCameraText(original,"Sera document",true)
            assertFalse(original.bytes.contentEquals(text.bytes))
            val corrected=seraCameraDeskew(original,floatArrayOf(.1f,.1f,.9f,.15f,.85f,.9f,.15f,.85f))
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(corrected.bytes,0,corrected.bytes.size,bounds)
            assertTrue(bounds.outWidth in 32..639)
            assertTrue(bounds.outHeight in 32..479)
            assertTrue(corrected.bytes.size in 1..SERA_CAMERA_LIMIT)
            assertThrows(IllegalArgumentException::class.java){seraCameraDeskew(original,FloatArray(8){.5f})}
        }finally{file.delete();bitmap.recycle()}
    }

    @Test fun encryptedCameraDraftIsScopedAndDoesNotEnterOutbox(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val user=java.util.UUID.randomUUID().toString();val other=java.util.UUID.randomUUID().toString();val thread=java.util.UUID.randomUUID().toString()
        val store=SeraCameraDraftStore(context)
        val media=NativeChatSelection("draft.jpg","image/jpeg",byteArrayOf(-1,-40,-1,1))
        try{
            store.save(user,thread,SeraCaptureDraft("PHOTO",listOf(media)))
            val loaded=SeraCameraDraftStore(context).load(user,thread)
            assertNotNull(loaded);assertArrayEquals(media.bytes,loaded!!.items.first().bytes)
            assertNull(store.load(other,thread));assertNull(NativeChatOutbox(context).load(user,thread))
            store.clear(user,thread);assertNull(store.load(user,thread))
        }finally{store.clear(user,thread)}
    }

    @Test fun cameraLabelsAndMarkup(){
        assertEquals("PHOTO",seraCameraLabel("en","PHOTO"))
        assertEquals("ፎቶ",seraCameraLabel("am","PHOTO"))
        assertEquals("SUURAA",seraCameraLabel("om","PHOTO"))
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("markup",".jpg",context.cacheDir)
        val bitmap=Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)
        try{bitmap.eraseColor(android.graphics.Color.WHITE);file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.JPEG,90,it)}
            val original=seraCameraPhoto(file)
            val marked=seraCameraDraw(original,listOf(SeraCameraStroke(listOf(androidx.compose.ui.geometry.Offset(.1f,.1f),androidx.compose.ui.geometry.Offset(.9f,.9f)),android.graphics.Color.RED,.02f)))
            assertFalse(original.bytes.contentEquals(marked.bytes))
        }finally{file.delete();bitmap.recycle()}
    }

    @Test fun edgeSuggestionRequiresHighContrastPaper(){
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("paper",".jpg",context.cacheDir)
        val bitmap=Bitmap.createBitmap(480,480,Bitmap.Config.ARGB_8888)
        try{
            bitmap.eraseColor(android.graphics.Color.DKGRAY)
            android.graphics.Canvas(bitmap).drawRect(80f,70f,400f,410f,android.graphics.Paint().apply{color=android.graphics.Color.WHITE})
            file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.JPEG,95,it)}
            val page=seraCameraPhoto(file)
            val corners=seraCameraSuggestEdges(page)
            assertNotNull(corners);assertTrue(corners!![0] in .10f.. .25f);assertTrue(corners[4] in .75f.. .95f)
            bitmap.eraseColor(android.graphics.Color.WHITE);file.outputStream().use{bitmap.compress(Bitmap.CompressFormat.JPEG,95,it)}
            assertNull(seraCameraSuggestEdges(seraCameraPhoto(file)))
        }finally{file.delete();bitmap.recycle()}
    }

}
