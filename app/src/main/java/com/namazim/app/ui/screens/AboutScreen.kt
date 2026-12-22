package com.namazim.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.namazim.app.BuildConfig
import com.namazim.app.data.Content
import com.namazim.app.notify.EZAN_VOICES
import com.namazim.app.ui.Line
import com.namazim.app.ui.ScrollPage
import com.namazim.app.ui.Section

/** docs/privacy.html, served by GitHub Pages; the Play listing needs the same address. */
private const val PRIVACY_URL = "https://zekicandemiralay.github.io/Namazim/privacy.html"

private fun browse(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        .onFailure { Toast.makeText(context, url, Toast.LENGTH_LONG).show() }
}

@Composable
private fun Paragraph(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val backdrops = remember { Content.backdrops(context) }

    ScrollPage("Hakkında", onBack) {
        Section("Namazım ${BuildConfig.VERSION_NAME}") {
            Paragraph("Ücretsiz ve reklamsız. Hesap yok, izleme yok.")
        }
        Section("Gizlilik") {
            Paragraph(
                "Namaz kayıtlarınız, zikirleriniz ve ayarlarınız yalnızca telefonunuzda saklanır " +
                    "(telefonunuzun yedeklemesi açıksa yedeğe de girebilir).",
            )
            Paragraph(
                "İnternete yalnızca şunlar için bağlanılır: hava durumu ve şehir araması (Open-Meteo; konum yaklaşık " +
                    "1 km hassasiyetle gönderilir), yakındaki cami araması (OpenStreetMap; konumunuz tam olarak " +
                    "gönderilir, yalnızca cami listesini açtığınızda) ve Kur'an dinlerken ses dosyaları (Islamic Network; hangi " +
                    "ayetin istendiği gider, konum gitmez). Yer adını bulmak için Android'in adres servisi kullanılır.",
            )
            Paragraph(
                "Yol tarifi, \"Ara\" ve \"Gönder\" düğmeleri sizi Google Haritalar, telefon ya da seçtiğiniz " +
                    "uygulamaya götürür; orada o uygulamaların gizlilik kuralları geçerlidir.",
            )
            Line("Gizlilik politikası", "Tamamını tarayıcıda okumak için dokunun", onClick = {
                browse(context, PRIVACY_URL)
            })
        }
        Section("Kaynaklar") {
            Line(
                "Namaz vakitleri",
                "Diyanet İşleri Başkanlığı yöntemiyle telefonda hesaplanır; yayımlanan vakitlerden 1 dakika " +
                    "farklı olabilir. Ayarlardan dakika düzeltmesi yapabilirsiniz.",
            )
            Line("Kur'an Arapça metni", "Kral Fehd Mushaf Basım Kompleksi, Hafs hattı · fawazahmed0/quran-api", onClick = {
                browse(context, "https://github.com/fawazahmed0/quran-api")
            })
            Line("Ayet ve duaların meali, okunuş", "Diyanet İşleri meali · Tanzil.net (ticari olmayan kullanım)", onClick = {
                browse(context, "https://tanzil.net/trans/")
            })
            Line("Kur'an Dinle bölümünün meali", "Diyanet Vakfı meali · Tanzil.net (ticari olmayan kullanım)", onClick = {
                browse(context, "https://tanzil.net/trans/")
            })
            Line(
                "Kur'an sesleri",
                "Islamic Network (alquran.cloud). Arapça okuyanlar adlarıyla seçilir; Türkçe meali okuyanın adını " +
                    "kaynak vermiyor. Kayıtların hakları sahiplerindedir.",
                onClick = { browse(context, "https://alquran.cloud/terms-and-conditions") },
            )
            Line("Hadisler", "Nevevî (Kırk Hadis), Buhârî, Tirmizî, Ebû Dâvûd, İbn Mâce · fawazahmed0/hadith-api", onClick = {
                browse(context, "https://github.com/fawazahmed0/hadith-api")
            })
            Line("Hicri takvim", "Diyanet'in yayımladığı tarihler; sonrası için Ümmü'l-Kurâ takvimi (tahmini)")
            Line("Hava durumu", "Open-Meteo.com (CC BY 4.0)", onClick = { browse(context, "https://open-meteo.com/") })
            Line("Yakındaki camiler", "© OpenStreetMap katkıda bulunanları (ODbL) · Overpass API", onClick = {
                browse(context, "https://www.openstreetmap.org/copyright")
            })
        }
        Section("Ezan kayıtları") {
            Paragraph(
                "Ezan sesleri özgür lisanslı kayıtlardır; uygulamanın içindedir, internet gerekmez. Kayıtlar " +
                    "kısaltılmış ve ses seviyeleri eşitlenmiştir. Kaynak için dokunun.",
            )
            EZAN_VOICES.forEach { voice ->
                Line(voice.name, "${voice.credit} · ${voice.licence}", onClick = { browse(context, voice.source) })
            }
        }
        Section("Resimler (Wikimedia Commons)") {
            Paragraph(
                "Fotoğraflar değiştirilmiştir: kırpılmış, gökyüzü yeniden çizilmiş, saate ve havaya göre " +
                    "renklendirilip ışıklandırılmıştır. Değiştirilmiş görüntüler fotoğrafın kendi lisansıyla " +
                    "paylaşılır. Kaynak için dokunun.",
            )
            backdrops.forEach { picture ->
                Line(picture.title, "${picture.artist} · ${picture.license}", onClick = { browse(context, picture.source) })
            }
        }
    }
}
