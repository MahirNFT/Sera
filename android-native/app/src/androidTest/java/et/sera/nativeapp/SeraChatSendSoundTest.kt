package et.sera.nativeapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SeraChatSendSoundTest {
    @Test fun softSendToneHasNoHardTickAndStaysAtLowVolume() {
        val samples = SeraChatSendSound.samples()
        assertEquals(22050 * 170 / 1000, samples.size)
        assertEquals(0, samples.first().toInt())
        val peak = samples.maxOf { abs(it.toInt()) }
        assertTrue("A distinct but quiet send chime", peak in 500..6000)
        assertTrue("Click-free release to silence", abs(samples.last().toInt()) < 25)
        val front = samples.take(samples.size / 3).map { abs(it.toInt()) }.average()
        val tail = samples.takeLast(samples.size / 3).map { abs(it.toInt()) }.average()
        assertTrue("Soft decay, not a sharp system tick", front > tail * 2)
    }
}
