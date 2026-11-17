package et.sera.nativeapp

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Original, gentle message-send chime. No system DTMF/beep or delivery tick.
 * Played only after server acknowledgement, never on receipt transitions.
 * Respects the chat sound switch, Android silent mode, and Do Not Disturb.
 */
internal object SeraChatSendSound {
    private const val RATE = 22050
    private const val DURATION_MS = 170
    private var lastChimeAt = 0L

    /** Soft, rounded rising two-part sine tone, with click-free attack/release. */
    internal fun samples(rate: Int = RATE): ShortArray {
        require(rate in 16000..48000)
        val count = rate * DURATION_MS / 1000
        return ShortArray(count) { n ->
            val t = n.toDouble() / rate
            val duration = DURATION_MS / 1000.0
            val attack = (t / 0.018).coerceIn(0.0, 1.0)
            val release = ((duration - t) / 0.042).coerceIn(0.0, 1.0)
            val envelope = attack * release * exp(-t * 11.5)
            val phase = 2 * PI * (460.0 * t + 180.0 * t * t)
            val note = (sin(phase) + 0.20 * sin(phase * 1.5)) / 1.20
            (Short.MAX_VALUE * 0.16 * envelope * note).toInt().toShort()
        }
    }

    fun play(context: Context) {
        val audio = context.getSystemService(AudioManager::class.java) ?: return
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL ||
            audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0) return
        val notifications = context.getSystemService(NotificationManager::class.java)
        when (notifications?.currentInterruptionFilter) {
            NotificationManager.INTERRUPTION_FILTER_NONE,
            NotificationManager.INTERRUPTION_FILTER_ALARMS,
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> return
        }
        // Safeguard against duplicated ack callbacks during retries/reconciliation.
        synchronized(this) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastChimeAt < 260L) return
            lastChimeAt = now
        }

        val data = samples()
        val pcm = ByteArray(data.size * 2)
        for (i in data.indices) {
            pcm[2 * i] = (data[i].toInt() and 0xFF).toByte()
            pcm[2 * i + 1] = ((data[i].toInt() ushr 8) and 0xFF).toByte()
        }
        var track: AudioTrack? = null
        try {
            val player = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build())
                .setAudioFormat(AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size)
                .build()
            track = player
            if (player.state != AudioTrack.STATE_INITIALIZED ||
                player.write(pcm, 0, pcm.size) != pcm.size) {
                player.release()
                return
            }
            player.setVolume(0.65f)
            player.play()
            val finishedTrack = player
            Handler(Looper.getMainLooper()).postDelayed({
                runCatching { finishedTrack.stop() }
                runCatching { finishedTrack.release() }
            }, DURATION_MS + 220L)
        } catch (_: Exception) {
            runCatching { track?.release() }
        }
    }
}
