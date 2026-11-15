package et.sera.nativeapp

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable internal fun SeraCallVideoView(track:VideoTrack,engine:SeraNativeRtc,mirror:Boolean,modifier:Modifier=Modifier){
    key(track,engine){
        AndroidView(factory={context->
            SurfaceViewRenderer(context).also{engine.attachVideoRenderer(it,track,mirror)}
        },modifier=modifier,onReset=null,onRelease={view->engine.detachVideoRenderer(view)},update={})
    }
}
