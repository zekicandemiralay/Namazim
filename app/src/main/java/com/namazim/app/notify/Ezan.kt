package com.namazim.app.notify

import androidx.annotation.RawRes
import com.namazim.app.R
import com.namazim.app.core.Vakit

/** One recording of the ezan, bundled with the app as a raw resource of the same name as [key]. */
data class Recording(val key: String, @RawRes val raw: Int)

/**
 * A voice the ezan can be heard in when a vakit's notification is set to "Sesli". Every recording is freely
 * licensed and credited in the About screen; `tools/ezan.py` makes the files from the sources named here, and
 * refuses any other licence. Famous müezzins' recordings are copyrighted and are not in the app.
 */
data class EzanVoice(
    val id: String,
    val name: String,
    /** Who made the recording, and under which licence. */
    val credit: String,
    val licence: String,
    val source: String,
    val normal: Recording,
    /** The Fajr ezan adds "es-salâtü hayrun minen-nevm"; only some voices have a recording of it. */
    val sabah: Recording? = null,
) {
    val hasSabah: Boolean get() = sabah != null

    /** What to play when [vakit] begins: the Fajr recording at imsak if there is one. */
    fun recordingFor(vakit: Vakit): Recording = if (vakit == Vakit.IMSAK) sabah ?: normal else normal

    val recordings: List<Recording> get() = listOfNotNull(normal, sabah)
}

val EZAN_VOICES = listOf(
    EzanVoice(
        "khalaf", "Ahmed Khalaf", "Ahmed Khalaf", "CC BY 4.0",
        "https://github.com/nandxorandor/Athan",
        Recording("ezan_khalaf", R.raw.ezan_khalaf),
        Recording("ezan_khalaf_sabah", R.raw.ezan_khalaf_sabah),
    ),
    EzanVoice(
        "medine", "Mescid-i Nebevî, Medine", "ejaz215 (freesound.org)", "CC BY 3.0",
        "https://commons.wikimedia.org/wiki/File:33937_ejaz215_call-to-prayer-from-the-prophet-s-mo.ogg",
        Recording("ezan_medine", R.raw.ezan_medine),
    ),
    EzanVoice(
        "aaqib", "Aaqib Azeez", "Atcovi (Wikimedia Commons)", "CC0",
        "https://commons.wikimedia.org/wiki/File:The_Adhan_-_Muslim_Call_to_Prayer_-_Aaqib_Azeez.mp3",
        Recording("ezan_aaqib", R.raw.ezan_aaqib),
    ),
    EzanVoice(
        "adam", "Adam-synagda", "Adam-synagda (Wikimedia Commons)", "CC0",
        "https://commons.wikimedia.org/wiki/File:Beautiful_adhan.ogg",
        Recording("ezan_adam", R.raw.ezan_adam),
    ),
)

/** The chosen voice; the empty id (or an unknown one) is the phone's own notification sound. */
fun ezanVoiceOf(id: String): EzanVoice? = EZAN_VOICES.firstOrNull { it.id == id }
