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
}
