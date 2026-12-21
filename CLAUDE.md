# Namazım

Turkish-only prayer-times app for Android phones. Kotlin + Jetpack Compose, no server, no accounts.
All UI text is Turkish; code and comments are English.

## Layout (app/src/main/java/com/namazim/app)
- `core/` pure logic: Diyanet-method prayer times, vakit timeline, Hijri calendar, qibla
- `data/` settings, prayer tracking (SQLite), location, bundled content (`Quran` reads `assets/quran/`)
- `quran/` the listening section: `Recitation` (pure: which audio files, in what order), `PlaybackService`
  (media3: background playback, on-device cache), `PlayerConnection` (the screens' hold on it), `QuranPrefs`
  (its own file, not `Settings`: a settings change reschedules alarms and widgets)
- `weather/` Open-Meteo; `WeatherGlyphs` is the one drawn icon set (app, widgets and wallpaper) - no emoji for weather
- `notify/` alarm planning (`Planner` is pure), notifications, receivers, WorkManager refresh
- `wallpaper/` `Backdrop` (a photo + sky mask), `Scene` (hour + weather), `SceneRenderer` (paints sky, light
  and weather onto the photo; used by both wallpapers, the in-app pictures and previews), `Overlay` (the
  prayer-times panel painted on top: pure `Overlays.build` + `OverlayPainter`; **lock screen only** (owner's
  requirement: the home screen has widgets). The system enlarges a wallpaper by about a tenth, so keep clear of the
  edges, and check both lock layouts: small clock with notifications, large clock without)
- `share/` greeting cards (`CardPainter` paints the picture, `Share` hands it over), `Greetings` (pure)
- `widget/` the three home-screen widgets (RemoteViews)
- `ui/` Compose screens; `TreeArt` draws the day's tree (one step per prayer prayed) for Namazlarım and home

## Build and test
    ./gradlew :app:testDebugUnitTest :app:assembleDebug
    ./gradlew :app:assembleRelease      # signed when keystore/ exists or KEYSTORE_PATH is set

The checkout sits in a Proton Drive folder on the owner's PC: pass `-Pnamazim.buildRoot=<dir outside it>`
(and `--project-cache-dir`) so the sync client never touches build output, and look at `git status`
before committing (sync can leave conflict copies or restore old files).

## Rules
- Users are mostly middle-aged and older: large text and buttons, words next to icons. The tree never loses
  anything for a missed prayer (owner's choice); it simply does not grow until the kaza is prayed.
- A greeting card must carry the photo's credit (artist, licence, "changed"): the photo licences require it. Its
  religious text comes whole from the library and is never cut to fit.
- Religious texts are never written or edited by hand. `tools/content.py` copies them from published
  sources; every item keeps its reference. Widget excerpts must be literal substrings (tested).
- To add a hadith outside Nevevî, add a line to `tools/hadis_secim.tsv` (book, number, sabah/gece/cuma or
  nothing, first words, last words; tab-separated, words copied from the source) and run the tool. Read the
  whole source entry first: a printed commentary can quote sayings that are not that book's. No verses of
  prostration (secde ayeti) among the ayets.
- Prayer times must stay within one minute of Diyanet's tables (`PrayerCalcTest`).
- The background is ONE constant, good-looking photo at a time. Weather and time of day are painted onto
  it; never swap photos to show conditions (owner's requirement). Which photo it is: by default the app moves on
  to the next one each day (`BackdropMode.AUTO`, `Content.pickBackdrop`: every photo once per cycle, neighbouring
  days far apart), or the owner's own pick stays (`FIXED`, "Hep aynı resim"). Owner asked for the daily change
  as the default on 2026-12-21. Anything that shows "the" picture must go through `Content.backdropOn`.
  The photos are mosques and holy places, most of them in Turkey (owner's wish).
- Pictures: only freely licensed Wikimedia Commons photos. Each is described by hand in `tools/scenes.json`
  (sky-mask rules, water, night lights) and built by `tools/scenes.py`, which refuses other licences. After
  changing a picture or the renderer, look at the contact sheets from the debug-only `.debug.PreviewActivity`.
- The Arabic text is the King Fahd Complex's Hafs text (via quran-api), not Tanzil's; credit it as such.
  That copy puts a stray space between an open tanween and its letter; `tools/content.py` closes it (tested).
- The Turkish recording reads the Diyanet Vakfı meal, so the listening section shows that one (tanzil `tr.vakfi`),
  not the Diyanet İşleri meal of the ayets and duas. Ten pairs of verses share one meaning, which the recording
  reads whole in both files: only the first is played (tested).
- Ezan voices (`notify/Ezan.kt`, built by `tools/ezan.py` into `res/raw/ezan_*.ogg`) are bundled, because a
  notification channel plays a local file: only recordings with a free licence (CC0, CC BY, CC BY-SA, public
  domain), credited in About. Famous müezzins' recordings (the Islamic Network's AlAdhan ones: Alafasy, Özcan,
  Zahrani) are copyrighted and their terms give no permission, so they stay out unless the owner gets it in
  writing. The owner asked for the voice choice on 2026-12-21, reversing the first-session "no ezan audio".
  I cannot hear audio here: the owner must listen to each voice on a phone.
- Short greeting wishes (`Greetings.kt`) are everyday Turkish phrases written by hand; they must never quote or
  imitate a verse, hadith or Arabic dua (tested: no Arabic letters). Verses and hadiths on cards still come
  only from the library.
- Audio is streamed from the Islamic Network's CDN and cached on the phone, never bundled. Their terms allow
  personal and educational use; rights stay with the reciters and translators. No verse file carries the basmala
  of its surah, so Fâtiha 1 is played first (not for surahs 1 and 9).
- No Turkish case endings after clock times in UI strings ("15:22'te"): they depend on how the number is read.
- Date and number formatting uses `Locale("tr","TR")`; keys and identifiers use `Locale.ROOT`.
- First run (`Onboarding`): welcome, place, notifications, ezan voice (default: the phone's notification sound), and
  background (default: the live wallpaper for home and lock screen; Android makes the owner confirm it in its own
  screen, so the choice is saved before and the picker is opened after). Owner's request, 2026-12-22.
- `keystore/` is git-ignored and must never be committed or printed. Losing it means installed copies
  can't be updated.
- `docs/privacy.html` is the published privacy policy (GitHub Pages, from `main`). Change it, the
  "Gizlilik" text in `AboutScreen` and the first-run text in `Onboarding` whenever what the app stores or
  sends changes.

## Releasing
Owner's standing instruction: every new fix or addition gets committed, pushed and released, without asking first.
Build and test it before that.

Tag `vX.Y.Z` and push; `.github/workflows/build.yml` tests, signs and publishes (needs the
`KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` repository secrets).

## Licences that limit use
Tanzil's translations, Open-Meteo's free tier and the Qur'an recordings are for non-commercial use: the app must
stay free and without ads, or those must be replaced first.
