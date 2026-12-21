package com.namazim.app.quran

import android.content.Context
import android.content.SharedPreferences
import com.namazim.app.data.VerseRef
import com.namazim.app.data.enumOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The speeds on offer for the Arabic recitation; the pitch stays as it is. */
val SPEEDS = listOf(1f, 1.25f, 1.5f, 2f)

/** "1×", "1,25×": how a speed is written on the buttons. */
fun speedTitle(speed: Float): String =
    (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString().replace('.', ',')) + "×"

data class QuranChoices(
    val voice: Voice = Voice.ARABIC,
    /** The Arabic reciter. */
    val reciterId: String = RECITERS.first().id,
    /** The meaning beside the Arabic while listening in Arabic. */
    val showMeaning: Boolean = true,
    /** The Arabic beside the meaning while listening in Turkish. */
    val showArabic: Boolean = true,
    val textScale: Float = 1f,
    /** How fast the Arabic recitation is played; the Turkish reading always goes at its own pace. */
    val speed: Float = 1f,
    /** Where listening last was. */
    val last: VerseRef? = null,
) {
    /** The recording that goes with the chosen language. */
    val reciter: Reciter get() = if (voice == Voice.TURKISH) TURKISH_READING else reciterOf(reciterId)

    /** The speed the player is set to for the chosen language. */
    val playSpeed: Float get() = if (voice == Voice.ARABIC) speed else 1f

    /** Whether the language that is not read aloud is on the screen. */
    val showOther: Boolean get() = if (voice == Voice.TURKISH) showArabic else showMeaning
}

/**
 * The listening section's own memory. Apart from [com.namazim.app.data.Settings] on purpose: a change there
 * reschedules alarms and widgets, and the place in the Qur'an moves every few seconds.
 */
class QuranPrefs(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("quran", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<QuranChoices> = state.asStateFlow()
    val value: QuranChoices get() = state.value

    @Synchronized
    fun update(change: (QuranChoices) -> QuranChoices) {
        val next = change(state.value)
        if (next == state.value) return
        prefs.edit()
            .putString("voice", next.voice.name)
            .putString("reciter", next.reciterId)
            .putBoolean("showMeaning", next.showMeaning)
            .putBoolean("showArabic", next.showArabic)
            .putFloat("textScale", next.textScale)
            .putFloat("speed", next.speed)
            .putInt("sura", next.last?.sura ?: 0)
            .putInt("verse", next.last?.verse ?: 0)
            .apply()
        state.value = next
    }

    private fun read(): QuranChoices {
        val d = QuranChoices()
        val sura = prefs.getInt("sura", 0)
        val verse = prefs.getInt("verse", 0)
        return QuranChoices(
            voice = enumOrNull<Voice>(prefs.getString("voice", null)) ?: d.voice,
            reciterId = prefs.getString("reciter", null) ?: d.reciterId,
            showMeaning = prefs.getBoolean("showMeaning", d.showMeaning),
            showArabic = prefs.getBoolean("showArabic", d.showArabic),
            textScale = prefs.getFloat("textScale", d.textScale),
            speed = prefs.getFloat("speed", d.speed).takeIf { it in SPEEDS } ?: d.speed,
            last = if (sura in 1..114 && verse >= 1) VerseRef(sura, verse) else null,
        )
    }
}
