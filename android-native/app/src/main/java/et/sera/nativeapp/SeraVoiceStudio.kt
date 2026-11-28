package et.sera.nativeapp

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.util.Locale

private const val STUDIO_LIMIT = 2000

/** Device-only first release: no uploads, external speech fallback or bundled model. */
@Composable
internal fun SeraVoiceStudio(modifier: Modifier = Modifier, onBack: () -> Unit, onInsert: ((String) -> Unit)? = null, maxCharacters: Int = STUDIO_LIMIT) {
    val limit = maxCharacters.coerceIn(0, STUDIO_LIMIT)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val options = listOf("en" to "English", "am" to "አማርኛ", "om" to "Afaan Oromoo")
    var language by remember { mutableStateOf(options.firstOrNull { it.first == context.resources.configuration.locales[0].language }?.first ?: "en") }
    var draft by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf(false) }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var status by remember { mutableStateOf<Int?>(null) }
    val deviceRecognition = remember {
        Build.VERSION.SDK_INT >= 31 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
    }
    fun stopRecognition() {
        val previous = recognizer
        recognizer = null
        recording = false
        previous?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
    }
    fun beginRecognition() {
        if (Build.VERSION.SDK_INT < 31 || !deviceRecognition || recording) return
        tts?.stop()
        stopRecognition()
        status = null
        try {
            val engine = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer = engine
            engine.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (recognizer !== engine) return
                    status = R.string.sera_studio_recognition_failed
                    stopRecognition()
                }
                override fun onResults(results: Bundle?) {
                    if (recognizer !== engine) return
                    val result = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (result.isNotBlank()) draft = listOf(draft.trim(), result).filter { it.isNotBlank() }.joinToString(" ").take(limit)
                    else status = R.string.sera_studio_recognition_failed
                    stopRecognition()
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            recording = true
            engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
        } catch (_: Exception) {
            stopRecognition()
            status = R.string.sera_studio_recognition_failed
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) beginRecognition() else status = R.string.sera_studio_permission
    }
    DisposableEffect(context) {
        var disposed = false
        val handler = Handler(Looper.getMainLooper())
        val engine = TextToSpeech(context.applicationContext) { code ->
            handler.post { if (!disposed) { ready = code == TextToSpeech.SUCCESS; if (!ready) status = R.string.sera_studio_unavailable } }
        }
        tts = engine
        onDispose {
            disposed = true
            engine.stop()
            engine.shutdown()
            stopRecognition()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        tts?.stop()
        stopRecognition()
    }
    val locale = Locale.forLanguageTag(language)
    val offlineVoice = if (ready) runCatching {
        tts?.voices?.filter { !it.isNetworkConnectionRequired && it.locale.language == locale.language && !it.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }
            ?.maxByOrNull { it.quality }
    }.getOrNull() else null

    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SeraFluidPageHeading(stringResource(R.string.sera_studio_title), onBack)
        Text(stringResource(R.string.sera_studio_intro), style=MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            options.forEach { (code, label) ->
                FilterChip(selected=language==code, onClick={ tts?.stop(); stopRecognition(); language=code; status=null }, label={Text(label)})
            }
        }
        OutlinedTextField(value=draft,onValueChange={draft=it.take(limit)},modifier=Modifier.fillMaxWidth().testTag("sera_studio_text"),label={Text(stringResource(R.string.sera_studio_text))},minLines=5,maxLines=8)
        Text("${draft.length} / $limit",style=MaterialTheme.typography.labelSmall)
        Button(
            onClick={
                val engine=tts
                val voice=offlineVoice
                if(engine==null || voice==null || engine.setVoice(voice)!=TextToSpeech.SUCCESS ||
                    engine.speak(draft,TextToSpeech.QUEUE_FLUSH,null,"sera_studio_preview")!=TextToSpeech.SUCCESS) status=R.string.sera_studio_unavailable
                else status=null
            },
            enabled=draft.isNotBlank() && offlineVoice!=null && !recording,
            modifier=Modifier.fillMaxWidth().testTag("sera_studio_preview")
        ){Text(stringResource(R.string.sera_studio_preview))}
        if(offlineVoice==null) Text(stringResource(R.string.sera_studio_unavailable),style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={tts?.stop(); stopRecognition()},modifier=Modifier.fillMaxWidth()){Text(stringResource(R.string.sera_studio_stop))}
        OutlinedButton(onClick={
            if(recording) recognizer?.stopListening()
            else if(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) beginRecognition()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        }, enabled=deviceRecognition, modifier=Modifier.fillMaxWidth().testTag("sera_studio_dictate")) {
            Text(stringResource(if(recording) R.string.sera_studio_finish else R.string.sera_studio_dictate))
        }
        if(!deviceRecognition) Text(stringResource(R.string.sera_studio_no_recognition),style=MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            TextButton(enabled=draft.isNotBlank(),onClick={clipboard.setText(AnnotatedString(draft));status=R.string.sera_studio_copied}){Text(stringResource(R.string.sera_studio_copy))}
            TextButton(onClick={tts?.stop();stopRecognition();draft="";status=null}){Text(stringResource(R.string.sera_studio_clear))}
        }
        if(onInsert!=null) Button(onClick={tts?.stop(); stopRecognition(); onInsert(draft.trim())},
            enabled=draft.isNotBlank() && !recording && draft.trim().length<=limit,
            modifier=Modifier.fillMaxWidth().testTag("sera_studio_insert")){
            Text(stringResource(R.string.sera_studio_insert))
        }
        status?.let{Text(stringResource(it),color=MaterialTheme.colorScheme.primary)}
    }
}

/** User reviews every transcript; only an explicit insertion returns text to the caller. */
@Composable
internal fun SeraVoiceDraftDialog(maxCharacters: Int, onDismiss: () -> Unit, onInsert: (String) -> Unit) {
    Dialog(onDismissRequest=onDismiss, properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surface){
            SeraVoiceStudio(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                onBack=onDismiss,onInsert=onInsert,maxCharacters=maxCharacters)
        }
    }
}
