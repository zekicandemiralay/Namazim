package com.namazim.app.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File

/** Hands a card or a text to whichever app the person picks. */
object Share {
    fun text(context: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(send, "Gönder"))
    }

    /** Writes the card to the cache and offers it. Call off the main thread. */
    fun picture(context: Context, card: Bitmap): Boolean = runCatching {
        val folder = File(context.cacheDir, "share").apply { mkdirs() }
        // Only the newest card is kept.
        val file = File(folder, "namazim-kart.jpg")
        file.outputStream().use { card.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/jpeg")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri("Namazım", uri)
        context.startActivity(Intent.createChooser(send, "Gönder").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
