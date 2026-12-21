package com.namazim.app

import com.namazim.app.core.Vakit
import com.namazim.app.notify.EZAN_VOICES
import com.namazim.app.notify.ezanVoiceOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EzanTest {
    @Test
    fun everyRecordingIsAFileAndEveryFileIsUsed() {
        val used = EZAN_VOICES.flatMap { it.recordings }.map { it.key }
        assertEquals(used.size, used.toSet().size)
        val files = File("src/main/res/raw").listFiles().orEmpty().map { it.nameWithoutExtension }
        assertEquals(used.toSet(), files.filter { it.startsWith("ezan_") }.toSet())
        // A channel is told from the phone's other channels by its name.
        assertTrue(used.all { it.startsWith("ezan_") })
    }

    @Test
    fun onlyFreeLicencesAreCredited() {
        assertEquals(EZAN_VOICES.size, EZAN_VOICES.map { it.id }.toSet().size)
        assertEquals(EZAN_VOICES.size, EZAN_VOICES.map { it.name }.toSet().size)
        val free = Regex("CC0|CC BY(-SA)? [0-9.]+")
        for (voice in EZAN_VOICES) {
            assertTrue(voice.id, free.matches(voice.licence))
            assertTrue(voice.id, voice.credit.isNotBlank() && voice.source.startsWith("https://"))
        }
    }

    @Test
    fun theFajrRecordingPlaysAtImsakOnly() {
        val khalaf = ezanVoiceOf("khalaf")!!
        assertEquals(khalaf.sabah, khalaf.recordingFor(Vakit.IMSAK))
        for (vakit in listOf(Vakit.OGLE, Vakit.IKINDI, Vakit.AKSAM, Vakit.YATSI)) assertEquals(khalaf.normal, khalaf.recordingFor(vakit))
        // A voice with no Fajr recording is heard at imsak too.
        val medine = ezanVoiceOf("medine")!!
        assertEquals(medine.normal, medine.recordingFor(Vakit.IMSAK))
    }

    @Test
    fun noChoiceMeansThePhonesOwnSound() {
        assertNull(ezanVoiceOf(""))
        assertNull(ezanVoiceOf("gone"))
    }
}
