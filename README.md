# Namazım

Android için ücretsiz, reklamsız, hesapsız namaz vakti uygulaması. Tamamen Türkçe.

## Neler var

- **Vakitler:** Diyanet yöntemiyle telefonda hesaplanır (internet gerekmez); sıradaki vakte ve ezana geri sayım.
- **Bildirimler:** her vakit için sesli / sessiz / kapalı; vakit çıkmadan önce hatırlatma (namaz işaretlenmediyse);
  sabah vaktinde günün duası; kandil ve bayram bildirimi. “Sesli” vakitlerde telefonun sesi yerine ezan çalabilir:
  dinleyip seçeceğiniz dört özgür lisanslı kayıt (internet gerekmez).
- **Namazlarım:** her gün bir tohum, kılınan her namazla büyür; beş vakitte meyve veren bir ağaç olur. Ayın
  günleri bir bahçede durur. Büyük “Kıldım” düğmeleri, kazasını kıldım / kılmadım, kaza namazı borcu; işaretlenmemiş
  namaz kaldıysa yatsıdan sonra sessiz bir hatırlatma.
- **Tebrik kartı:** cuma, kandil, bayram, sabah, akşam, gece, geçmiş olsun, başsağlığı gibi başlıklar; altına ayet,
  hadis ya da yalnızca kısa bir dilek (her başlık için üç beş seçenek) konur; cami fotoğrafı üzerinde resim olarak
  WhatsApp vb. ile gönderilir.
- **Büyük yazı:** yazılar büyüktür; ayarlardan daha da büyütülebilir.
- **Widget'lar:** sıradaki vakit; günün vakitleri (dokunarak işaretleme); ayet ve hadis.
- **Arka plan:** her gün sıradaki cami ya da kutsal mekân fotoğrafı gelir (isterseniz tek bir fotoğrafı seçip hep aynı
  bırakırsınız); gökyüzü, ışık ve hava o anki saate ve tahmine göre üzerine
  çizilir: güneşli ve yıldızlı açık hava, az ve parçalı bulut, kapalı gökyüzü, çisenti, yağmur, fırtına, dolu, donan
  yağmur, kar, sis, rüzgâr, sıcak, ayaz ve toz. On dört resim (çoğu Türkiye'den); durağan ya da canlı duvar kağıdı.
- **Hava durumu:** saatlik ve 10 günlük, hava kalitesi; her vaktin yanında o vakitteki hava ve sıcaklık.
- **Kilit ekranında vakit bilgisi:** sıradaki ezan, hava durumu ve günün vakitleri duvar kağıdının üzerinde, yalnızca
  kilit ekranında; ana ekran widget'lara kalır (üst, orta ya da alt; kapatılabilir).
- **Kur'an Dinle:** Kur'an'ın tamamı, Arapça ve Türkçe. Arapça tilavet (on beş okuma: Mişari Afasi, Husarî, Abdulbâsit, Sudeys, Minşâvî, Muaykılî ve diğerleri; 1×, 1,25×, 1,5× ya da 2× hızda, ses tonu değişmeden) ya da Türkçe meal sesi; diğer
  dildeki metin yanında görünür (kapatılabilir). Sure, cüz ya da ayet seçilir, kalınan yerden devam edilir; ekran
  kapalıyken de çalar, sıradaki sureye geçer. Ses internetten gelir, dinlenenler telefonda saklanır.
- **Zikirmatik**, namaz tesbihatı, **kıble pusulası**, hicri takvim, dini günler, Ramazan imsakiyesi,
  Kur'an'dan dualar; 400'den fazla ayet ve 270 kadar hadis (Nevevî'nin Kırk Hadis'i, Buhârî, Tirmizî, Ebû Dâvûd,
  İbn Mâce): her gün yenisi, sabah, akşam ve cuma için uygun olanlar.
- **Ramazan:** iftara ve sahurun bitmesine geri sayım, ramazanın kaçıncı günü; istenirse imsaktan 30, 45, 60 ya da
  90 dakika önce sahur hatırlatması (bildirimdir, çalar saat yerine geçmez).

Gizlilik: hesap, reklam ve analitik yok. Neyin telefondan dışarı çıktığı [gizlilik politikasında](https://zekicandemiralay.github.io/Namazim/privacy.html)
yazılıdır ([docs/privacy.html](docs/privacy.html)).

## Kurulum

APK dosyasını telefona indirip açın. Android ilk seferde “bilinmeyen uygulama yükleme” izni ister.

İlk açılışta konum (ya da il) seçin, bildirimlere izin verin, ezan sesini seçin (varsayılan: telefonun bildirim sesi) ve
arka planı seçin (varsayılan: ana ve kilit ekranı için canlı duvar kağıdı; sistem son onayı ister). Bazı telefonlar (Xiaomi, Huawei, Samsung vb.)
arka plandaki uygulamaları kısıtlar: bildirimler gecikiyorsa **Ayarlar → Pil kısıtlaması** adımını uygulayın.

## Geliştirme

Kotlin + Jetpack Compose. Gereken: JDK 17+ ve Android SDK 36.

    ./gradlew :app:testDebugUnitTest :app:assembleDebug

Ayrıntılar: [CLAUDE.md](CLAUDE.md).

İçerik araçları:

    python tools/content.py <indirilen-metinler>   # ayet, hadis, dua dosyaları
    python tools/scenes.py <önbellek-klasörü>      # arka plan resimleri ve gökyüzü maskeleri (ffmpeg gerekir)
    python tools/iller.py                          # 81 ilin koordinatları

Resimleri farklı saat ve havalarda yan yana görmek için (yalnızca debug sürümünde):

    adb shell am start -n com.namazim.app/.debug.PreviewActivity
    adb pull /sdcard/Android/data/com.namazim.app/files/previews

## Yayınlama

İmza anahtarı `keystore/` klasöründedir ve git'e girmez. **Bir kopyasını güvenli bir yerde saklayın:** kaybolursa
yüklü uygulamalar güncellenemez. GitHub'da sürüm çıkarmak için depo ayarlarında `KEYSTORE_BASE64`
(`keystore/namazim.jks` dosyasının base64 hâli) ve `KEYSTORE_PASSWORD` gizli değerlerini tanımlayın, sonra
`v1.0.0` biçiminde bir etiket gönderin.

## Kaynaklar ve lisanslar

| İçerik | Kaynak |
|---|---|
| Okunuş ve meal (Diyanet İşleri) | [tanzil.net](https://tanzil.net) — meal ticari olmayan kullanım içindir |
| Kur'an Dinle bölümünün meali (Diyanet Vakfı) | [tanzil.net](https://tanzil.net/trans/tr.vakfi) — ticari olmayan kullanım |
| Kur'an sesleri | [Islamic Network](https://alquran.cloud/cdn) sunucusundan akıtılır, uygulamaya gömülü değildir. [Koşulları](https://alquran.cloud/terms-and-conditions) kişisel ve eğitim amaçlı kullanıma izin verir; kayıtların hakları okuyanların ve çevirenlerindir. Türkçe meali okuyanın adı kaynakta yok |
| Ezan sesleri | Uygulamaya gömülüdür; yalnızca özgür lisanslı kayıtlar: Ahmed Khalaf (CC BY 4.0), ejaz215 (CC BY 3.0), Atcovi ve Adam-synagda (CC0). Ünlü müezzinlerin kayıtları telif hakkı altındadır, uygulamada yoktur. [tools/ezan.py](tools/ezan.py) kaynakları indirir ve dönüştürür |
| Arapça metin (Hafs) | Kral Fehd Mushaf Basım Kompleksi metni, [fawazahmed0/quran-api](https://github.com/fawazahmed0/quran-api) üzerinden |
| Hadisler (Nevevî, Buhârî, Tirmizî, Ebû Dâvûd, İbn Mâce) | [fawazahmed0/hadith-api](https://github.com/fawazahmed0/hadith-api) — kaynak, Nevevî dışında çevirmenin adını vermiyor ve yazım hataları var; metinler değiştirilmeden gösterilir |
| Hava durumu | [Open-Meteo](https://open-meteo.com) (CC BY 4.0, ücretsiz katman ticari olmayan kullanım) |
| Resimler | Wikimedia Commons fotoğrafları, değiştirilmiş (kırpma, gökyüzü maskesi, renk ve ışık). Sahibi ve lisansı uygulamada “Hakkında” sayfasında ve [scenes.json](app/src/main/assets/scenes.json) içinde; değiştirilmiş resimler kendi lisanslarıyla paylaşılır |
