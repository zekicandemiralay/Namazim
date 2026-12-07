# Namazım

Turkish-only prayer-times app for Android phones. Kotlin + Jetpack Compose, no server, no accounts.
All UI text is Turkish; code and comments are English.

## Layout (app/src/main/java/com/namazim/app)
- `core/` pure logic: Diyanet-method prayer times, vakit timeline, Hijri calendar, qibla
- `data/` settings, prayer tracking (SQLite), location, bundled content
- `weather/` Open-Meteo; `WeatherGlyphs` is the one drawn icon set (app, widgets and wallpaper) - no emoji for weather
- `notify/` alarm planning (`Planner` is pure), notifications, receivers, WorkManager refresh
- `wallpaper/` `Backdrop` (a photo + sky mask), `Scene` (hour + weather), `SceneRenderer` (paints sky, light
  and weather onto the photo; used by both wallpapers, the in-app pictures and previews), `Overlay` (the
  prayer-times panel painted on top: pure `Overlays.build` + `OverlayPainter`; **lock screen only** (owner's
  requirement: the home screen has widgets). The system enlarges a wallpaper by about a tenth, so keep clear of the
  edges, and check both lock layouts: small clock with notifications, large clock without)
- `widget/` the three home-screen widgets (RemoteViews)
- `ui/` Compose screens

## Build and test
    ./gradlew :app:testDebugUnitTest :app:assembleDebug
    ./gradlew :app:assembleRelease      # signed when keystore/ exists or KEYSTORE_PATH is set

The checkout sits in a Proton Drive folder on the owner's PC: pass `-Pnamazim.buildRoot=<dir outside it>`
(and `--project-cache-dir`) so the sync client never touches build output, and look at `git status`
before committing (sync can leave conflict copies or restore old files).

## Rules
- Religious texts are never written or edited by hand. `tools/content.py` copies them from published
  sources; every item keeps its reference. Widget excerpts must be literal substrings (tested).
- To add a hadith outside Nevevî, add a line to `tools/hadis_secim.tsv` (book, number, sabah/gece/cuma or
  nothing, first words, last words; tab-separated, words copied from the source) and run the tool. Read the
  whole source entry first: a printed commentary can quote sayings that are not that book's. No verses of
  prostration (secde ayeti) among the ayets.
- Prayer times must stay within one minute of Diyanet's tables (`PrayerCalcTest`).
- The background is ONE constant, good-looking photo per choice. Weather and time of day are painted onto
  it; never swap photos to show conditions (owner's requirement).
- Pictures: only freely licensed Wikimedia Commons photos. Each is described by hand in `tools/scenes.json`
  (sky-mask rules, water, night lights) and built by `tools/scenes.py`, which refuses other licences. After
  changing a picture or the renderer, look at the contact sheets from the debug-only `.debug.PreviewActivity`.
- The Arabic text is the King Fahd Complex's Hafs text (via quran-api), not Tanzil's; credit it as such.
  That copy puts a stray space between an open tanween and its letter; `tools/content.py` closes it (tested).
- No Turkish case endings after clock times in UI strings ("15:22'te"): they depend on how the number is read.
- Date and number formatting uses `Locale("tr","TR")`; keys and identifiers use `Locale.ROOT`.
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
Tanzil's translations and Open-Meteo's free tier are for non-commercial use: the app must stay free
and without ads, or those two must be replaced first.
