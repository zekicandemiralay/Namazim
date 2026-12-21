package com.namazim.app

import com.namazim.app.core.Namaz
import com.namazim.app.core.PrayerCalc
import com.namazim.app.core.Ramazan
import com.namazim.app.core.Timeline
import com.namazim.app.core.Vakit
import com.namazim.app.core.VakitEvent
import com.namazim.app.data.BackdropMode
import com.namazim.app.data.Content
import com.namazim.app.data.NotifyMode
import com.namazim.app.data.Occasion
import com.namazim.app.data.PrayerStatus
import com.namazim.app.data.Settings
import com.namazim.app.data.Tracker
import com.namazim.app.data.backdropModeFrom
import com.namazim.app.notify.AlarmType
import com.namazim.app.notify.Planner
import com.namazim.app.ui.Format
import com.namazim.app.wallpaper.Backdrop
import com.namazim.app.wallpaper.Fall
import com.namazim.app.wallpaper.Overlays
import com.namazim.app.wallpaper.Scene
import com.namazim.app.wallpaper.TimeSlot
import com.namazim.app.wallpaper.panelShows
import com.namazim.app.weather.Conditions
import com.namazim.app.weather.Forecast
import com.namazim.app.weather.Glyph
import com.namazim.app.weather.Hour
import com.namazim.app.weather.Sky
import com.namazim.app.weather.WeatherCodes
import com.namazim.app.weather.WeatherGlyphs
import com.namazim.app.widget.occasionAt
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val ISTANBUL = ZoneId.of("Europe/Istanbul")
private val DAY = LocalDate.of(2026, 12, 4)

private fun timeline() = Timeline({ PrayerCalc.compute(it, 41.0138, 28.9497) }, ISTANBUL)

private fun at(hour: Int, minute: Int = 0, date: LocalDate = DAY): Long =
    LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)).atZone(ISTANBUL).toInstant().toEpochMilli()

class PlannerTest {
    private fun plan(settings: Settings = Settings(), now: Long = at(0, 30), done: Set<Pair<LocalDate, Namaz>> = emptySet()) =
        Planner.plan(now, timeline(), settings) { d, n -> (d to n) in done }

    @Test
    fun everyAlarmIsInTheNextTwoDaysAndKeysAreUnique() {
        val now = at(0, 30)
        val alarms = plan(now = now)
        assertTrue(alarms.all { it.at > now && it.at <= now + 48 * 3_600_000L })
        assertEquals(alarms.size, alarms.map { it.key }.toSet().size)
        // Six vakits a day for two days.
        assertEquals(12, alarms.count { it.type == AlarmType.VAKIT })
    }

    @Test
    fun remindersComeBeforeTheEndAndAreDroppedOncePrayed() {
        val timeline = timeline()
        val reminder = plan().first { it.type == AlarmType.REMIND && it.name == "OGLE" && it.date == DAY }
        assertEquals(timeline.day(DAY)[Vakit.IKINDI] - 30 * 60_000L, reminder.at)

        val after = plan(done = setOf(DAY to Namaz.OGLE))
        assertFalse(after.any { it.type == AlarmType.REMIND && it.name == "OGLE" && it.date == DAY })
        assertTrue(after.any { it.type == AlarmType.REMIND && it.name == "OGLE" && it.date == DAY.plusDays(1) })
    }

    @Test
    fun yatsiIsRemindedBeforeMidnightByDefault() {
        val timeline = timeline()
        val reminder = plan(now = at(12)).first { it.type == AlarmType.REMIND && it.name == "YATSI" && it.date == DAY }
        val window = timeline.window(DAY, Namaz.YATSI)
        assertTrue(reminder.at > window.start)
        assertTrue("before imsak by hours", window.end - reminder.at > 4 * 3_600_000L)
    }

    @Test
    fun turnedOffThingsAreNotPlanned() {
        val settings = Settings(remindMinutes = 0, holyDays = false)
        val alarms = plan(settings)
        assertFalse(alarms.any { it.type == AlarmType.REMIND || it.type == AlarmType.HOLY })

        val one = plan(Settings(remindOff = setOf(Namaz.SABAH)))
        assertFalse(one.any { it.type == AlarmType.REMIND && it.name == "SABAH" })
    }

    @Test
    fun silentVakitsDoNotWakeThePhoneButSabahWithDuaDoes() {
        val off = Settings(notify = Vakit.entries.associateWith { NotifyMode.OFF })
        val alarms = plan(off).filter { it.type == AlarmType.VAKIT }
        assertTrue(alarms.filter { it.name == "IMSAK" }.all { it.wakes })
        assertTrue(alarms.filter { it.name != "IMSAK" }.none { it.wakes })
        assertTrue(plan(off.copy(morningDua = false)).filter { it.type == AlarmType.VAKIT }.none { it.wakes })
    }

    @Test
    fun sahurIsRemindedOnlyInRamazanAndOnlyWhenAsked() {
        val ramazan = LocalDate.of(2027, 2, 10)
        val now = at(0, 30, ramazan)
        assertFalse(plan(now = now).any { it.type == AlarmType.SAHUR })

        val on = Settings(sahurMinutes = 45)
        val sahur = plan(on, now).filter { it.type == AlarmType.SAHUR }
        assertEquals(listOf(ramazan, ramazan.plusDays(1)), sahur.map { it.date })
        assertEquals(timeline().day(ramazan)[Vakit.IMSAK] - 45 * 60_000L, sahur.first().at)
        assertTrue(sahur.all { it.wakes })
        // December is not Ramazan.
        assertFalse(plan(on).any { it.type == AlarmType.SAHUR })
    }

    @Test
    fun theEveningWordComesAfterYatsiWhileSomethingIsUnmarked() {
        val timeline = timeline()
        val evening = plan().first { it.type == AlarmType.EVENING && it.date == DAY }
        assertEquals(timeline.day(DAY)[Vakit.YATSI] + 45 * 60_000L, evening.at)

        val allMarked = Namaz.entries.map { DAY to it }.toSet()
        assertFalse(plan(done = allMarked).any { it.type == AlarmType.EVENING && it.date == DAY })
        assertTrue(plan(done = allMarked).any { it.type == AlarmType.EVENING && it.date == DAY.plusDays(1) })
        assertFalse(plan(Settings(eveningReminder = false)).any { it.type == AlarmType.EVENING })
    }

    @Test
    fun aReligiousDayGetsOneNotificationAtTen() {
        val alarms = plan(now = at(0, 30, LocalDate.of(2026, 12, 9)))
        val holy = alarms.filter { it.type == AlarmType.HOLY }
        // Üç ayların başlangıcı and Regaib both fall on 10 December 2026.
        assertEquals(setOf("Üç Ayların Başlangıcı", "Regaib Kandili"), holy.map { it.name }.toSet())
        assertTrue(holy.all { it.at == at(10, 0, LocalDate.of(2026, 12, 10)) })
    }
}

class RamazanTest {
    // Ramazan 1448: 8 February to 8 March 2027.
    private val first = LocalDate.of(2027, 2, 8)
    private val last = LocalDate.of(2027, 3, 8)

    private fun fast(date: LocalDate, hour: Int) = Ramazan.fastAt(timeline(), at(hour, 0, date))

    @Test
    fun theCountdownRunsToImsakAtNightAndToIftarByDay() {
        val times = timeline().day(first)
        val night = fast(first, 3)!!
        assertFalse(night.fasting)
        assertEquals(times[Vakit.IMSAK], night.target)
        val noon = fast(first, 12)!!
        assertTrue(noon.fasting)
        assertEquals(times[Vakit.AKSAM], noon.target)
        assertEquals(1, noon.day)
    }

    @Test
    fun afterIftarTheNextDaysFastComes() {
        // The evening before the month: the first sahur is ahead. At noon that day, nothing yet.
        assertEquals(1, fast(first.minusDays(1), 22)!!.day)
        assertNull(fast(first.minusDays(1), 12))
        val evening = fast(first, 22)!!
        assertEquals(2, evening.day)
        assertEquals(timeline().day(first.plusDays(1))[Vakit.IMSAK], evening.target)
        // After the last iftar it is over.
        assertEquals(29, fast(last, 12)!!.day)
        assertNull(fast(last, 22))
        assertNull(fast(last.plusDays(1), 3))
    }

    @Test
    fun inRamazanTheCountdownToAksamIsCalledIftar() {
        assertEquals("İftara", Format.toward(VakitEvent(first, Vakit.AKSAM, 0)))
        assertEquals("Akşam'a", Format.toward(VakitEvent(DAY, Vakit.AKSAM, 0)))
        assertEquals("İmsak'a", Format.toward(VakitEvent(first, Vakit.IMSAK, 0)))
    }
}

class SceneTest {
    private val assets = File("src/main/assets")

    private val backdrops: List<Backdrop> by lazy {
        val array = JSONArray(File(assets, "scenes.json").readText())
        (0 until array.length()).map { Backdrop.parse(array.getJSONObject(it)) }
    }

    @Test
    fun theHourDecidesTheSlot() {
        val timeline = timeline()
        assertEquals(TimeSlot.GECE, Scene.slotAt(at(2), timeline))
        assertEquals(TimeSlot.SEHER, Scene.slotAt(at(7), timeline))
        assertEquals(TimeSlot.GUNDUZ, Scene.slotAt(at(12), timeline))
        assertEquals(TimeSlot.AKSAM, Scene.slotAt(at(17), timeline))
        assertEquals(TimeSlot.GECE, Scene.slotAt(at(22), timeline))
    }

    @Test
    fun everyWeatherCodeGivesTheRightSky() {
        assertEquals(Sky.ACIK, WeatherCodes.sky(1))
        assertEquals(Sky.BULUTLU, WeatherCodes.sky(3))
        assertEquals(Sky.SIS, WeatherCodes.sky(45))
        assertEquals(Sky.YAGMUR, WeatherCodes.sky(63))
        assertEquals(Sky.YAGMUR, WeatherCodes.sky(95))
        assertEquals(Sky.KAR, WeatherCodes.sky(75))
        assertTrue(WeatherCodes.isStorm(99))
    }

    @Test
    fun theWeatherDecidesHowMuchOfTheSkyIsCovered() {
        fun cloud(code: Int?, measured: Int? = null) = Scene.of(TimeSlot.GUNDUZ, code, measured).cloud
        assertTrue(cloud(0) < cloud(1) && cloud(1) < cloud(2) && cloud(2) < cloud(3))
        // Unknown weather is drawn as a clear sky.
        assertEquals(Scene.of(TimeSlot.GUNDUZ, 0), Scene.of(TimeSlot.GUNDUZ, null))
        // The measured cover counts only as far as the weather code allows: "clear" has no clouds at all.
        assertEquals(0f, cloud(0, 90))
        assertTrue(cloud(1, 100) < 0.3f)
        assertTrue(cloud(2, 40) < cloud(2, 60))
        // Overcast, rain, snow and storm leave no gap.
        listOf(3, 61, 65, 73, 82, 95, 99).forEach { assertEquals(it.toString(), 1f, cloud(it, 20)) }
        assertTrue(Scene.of(TimeSlot.GECE, 95).storm)
        assertTrue(Scene.of(TimeSlot.GECE, 65).intensity > Scene.of(TimeSlot.GECE, 61).intensity)
    }

    @Test
    fun theCodeDecidesWhatFalls() {
        fun fall(code: Int) = Scene.of(TimeSlot.GUNDUZ, code).fall
        listOf(0, 1, 2, 3, 45, 48).forEach { assertEquals(it.toString(), Fall.NONE, fall(it)) }
        assertEquals(Fall.DRIZZLE, fall(53))
        assertEquals(Fall.RAIN, fall(63))
        assertEquals(Fall.SLEET, fall(67))
        assertEquals(Fall.SNOW, fall(75))
        assertEquals(Fall.GRAINS, fall(77))
        assertEquals(Fall.HAIL, fall(96))
    }

    @Test
    fun windAndHeatShowOnlyWhenTheyAreThere() {
        fun scene(slot: TimeSlot, code: Int, wind: Double, temperature: Double) =
            Scene.of(slot, code, windSpeed = wind, temperature = temperature)
        assertFalse(scene(TimeSlot.GUNDUZ, 0, 12.0, 20.0).windy)
        assertTrue(scene(TimeSlot.GUNDUZ, 0, 35.0, 20.0).windy)
        assertTrue(scene(TimeSlot.GUNDUZ, 0, 0.0, 35.0).hot)
        assertFalse(scene(TimeSlot.GECE, 0, 0.0, 35.0).hot)
        assertFalse(scene(TimeSlot.GUNDUZ, 63, 0.0, 35.0).hot)
        assertFalse(scene(TimeSlot.GUNDUZ, 0, 0.0, 35.0).at(TimeSlot.GECE).hot)
        // A breath of wind more or less does not count as new weather.
        assertEquals(scene(TimeSlot.GUNDUZ, 0, 11.0, 20.0), scene(TimeSlot.GUNDUZ, 0, 13.0, 21.0))
    }

    @Test
    fun frostAndDustFollowTheMeasurements() {
        fun scene(code: Int, temperature: Double, dust: Double) =
            Scene.of(TimeSlot.GUNDUZ, code, temperature = temperature, dust = dust)
        assertTrue(scene(0, -3.0, 0.0).frost)
        assertFalse(scene(0, 4.0, 0.0).frost)
        // Falling snow is its own picture.
        assertFalse(scene(73, -3.0, 0.0).frost)
        assertTrue(scene(1, 20.0, 220.0).dust)
        assertFalse(scene(1, 20.0, 60.0).dust)
        assertFalse(scene(63, 20.0, 220.0).dust)
    }

    @Test
    fun theSamplesShowEveryKindOfSky() {
        val scenes = Scene.SAMPLES.map { Scene.of(TimeSlot.GUNDUZ, it) }
        assertEquals(Sky.entries.toSet(), scenes.map { it.sky }.toSet())
        assertEquals(Fall.entries.toSet() - Fall.GRAINS, scenes.map { it.fall }.toSet())
        assertTrue(scenes.any { it.windy } && scenes.any { it.hot } && scenes.any { it.storm })
        assertTrue(scenes.any { it.frost } && scenes.any { it.dust })
        assertEquals(scenes.size, scenes.map { it.weatherTitle }.toSet().size)
        assertEquals(scenes.size, Scene.SAMPLES.map { it.label }.toSet().size)
    }

    @Test
    fun everyPictureHasItsFilesAndCredit() {
        assertEquals(Settings().backdrop, backdrops.first().id)
        assertEquals(backdrops.size, backdrops.map { it.id }.toSet().size)
        backdrops.forEach { picture ->
            assertTrue(picture.id, File(assets, picture.photoPath).length() > 10_000)
            assertTrue(picture.id, File(assets, picture.maskPath).length() > 1_000)
            assertTrue(picture.id, picture.artist.isNotBlank() && picture.license.isNotBlank() && picture.source.startsWith("https://"))
            assertTrue(picture.id, picture.horizon in 0.2f..1f && picture.focusY in 0f..1f)
        }
    }

    private fun dayPicture(epochDay: Long, mode: BackdropMode = BackdropMode.AUTO, chosen: String = "") =
        Content.pickBackdrop(backdrops, chosen, mode, epochDay).id

    @Test
    fun theDailyPictureShowsEveryPictureOnceBeforeAnyComesBack() {
        val size = backdrops.size
        assertTrue("a good many to turn through", size >= 12)
        for (start in listOf(0L, 20_800L, 21_001L)) {
            val cycle = (0 until size).map { dayPicture(start + it) }
            assertEquals(backdrops.map { it.id }.toSet(), cycle.toSet())
            assertEquals(cycle, (0 until size).map { dayPicture(start + size + it) })
        }
    }

    @Test
    fun neighbouringDaysShowDifferentPictures() {
        for (day in 20_800L until 20_800L + 3 * backdrops.size) assertNotEquals(dayPicture(day), dayPicture(day + 1))
    }

    @Test
    fun aChosenPictureStaysWhateverTheDay() {
        val chosen = backdrops.last().id
        for (day in 20_800L..20_830L) assertEquals(chosen, dayPicture(day, BackdropMode.FIXED, chosen))
        assertEquals(backdrops.first().id, dayPicture(20_800L, BackdropMode.FIXED, "no-such-picture"))
    }

    @Test
    fun theDailyChangeIsTheDefaultAndAnEarlierChoiceStays() {
        assertEquals(BackdropMode.AUTO, Settings().backdropMode)
        assertEquals(BackdropMode.AUTO, backdropModeFrom(null, null))
        // Kept the starting picture: moves to the daily change. Picked another by hand: keeps it.
        assertEquals(BackdropMode.AUTO, backdropModeFrom(null, Settings().backdrop))
        assertEquals(BackdropMode.FIXED, backdropModeFrom(null, "putra"))
        // Once the mode is stored, it decides.
        assertEquals(BackdropMode.FIXED, backdropModeFrom("FIXED", Settings().backdrop))
        assertEquals(BackdropMode.AUTO, backdropModeFrom("AUTO", "putra"))
        assertEquals(BackdropMode.AUTO, backdropModeFrom("nonsense", null))
    }
}

class ContentTest {
    private fun array(name: String): List<JSONObject> {
        val a = JSONArray(File("src/main/assets", name).readText())
        return (0 until a.length()).map { a.getJSONObject(it) }
    }

    @Test
    fun everyAyetHasTextArabicAndReference() {
        val ayets = array("ayet.json")
        assertTrue("a year of them", ayets.size >= 365)
        assertEquals(ayets.size, ayets.map { it.getString("ref") }.toSet().size)
        ayets.forEach {
            assertTrue(it.getString("ref").matches(Regex(".+ Sûresi, \\d+:\\d+(-\\d+)?")))
            assertTrue(it.getString("tr").isNotBlank() && it.getString("ar").isNotBlank())
        }
        assertTrue("enough short ones for the widget", ayets.count { it.getString("tr").length <= 230 } >= 365)
    }

    @Test
    fun arabicWordsAreNotSplitBySpaces() {
        // The source file separates an open tanween from the letter that carries it.
        val split = Regex("[\u08F0\u08F1] [\u0627\u0649]")
        (array("ayet.json") + array("dua.json")).forEach {
            assertFalse(it.getString("ref"), split.containsMatchIn(it.getString("ar")))
        }
    }

    @Test
    fun noVerseOfProstrationIsShown() {
        val sajda = "7:206 13:15 16:50 17:109 19:58 22:18 25:60 27:26 32:15 38:24 41:38 53:62 84:21 96:19".split(" ")
        array("ayet.json").forEach { ayet ->
            val (sura, verses) = ayet.getString("ref").substringAfterLast(" ").split(":")
            val bounds = verses.split("-").map(String::toInt)
            (bounds.first()..bounds.last()).forEach { assertFalse(ayet.getString("ref"), "$sura:$it" in sajda) }
        }
    }

    @Test
    fun hadisExcerptsAreLiteralPartsOfTheirText() {
        val hadis = array("hadis.json")
        assertTrue(hadis.count { it.getString("short").length <= 230 } >= 250)
        assertEquals(hadis.size, hadis.map { it.getString("ref") }.toSet().size)
        hadis.forEach {
            val ref = it.getString("ref")
            assertTrue(ref, it.getString("short").isNotBlank() && it.getString("text").contains(it.getString("short")))
            // Every one says where it is from: Nevevî names the collections, the others are cited by number.
            if (ref.startsWith("Nevevî")) assertTrue(ref, it.getString("source").isNotBlank())
            else assertTrue(ref, ref.matches(Regex("(Buhârî|Tirmizî|Ebû Dâvûd|İbn Mâce), no\\. \\d+")))
            // The printed book's commentary is not part of a report.
            assertFalse(ref, it.getString("text").contains("Fethu") || it.getString("text").contains("Diğer tahric"))
        }
    }

    @Test
    fun everyOccasionHasAyetsAndHadisThatFitAWidget() {
        listOf("ayet.json" to "tr", "hadis.json" to "short").forEach { (file, field) ->
            val items = array(file)
            val tags = items.map { it.optString("when") }.toSet()
            assertEquals(file, setOf("", "sabah", "gece", "cuma"), tags)
            items.filter { it.optString("when").isNotEmpty() }.forEach { assertTrue(file, it.getString(field).length <= 230) }
        }
    }

    @Test
    fun duasAreComplete() {
        val duas = array("dua.json")
        assertEquals(duas.size, duas.map { it.getString("id") }.toSet().size)
        duas.forEach { d ->
            listOf("title", "ref", "ar", "okunus", "tr").forEach { assertTrue("${d.getString("id")} $it", d.getString(it).isNotBlank()) }
        }
    }

    @Test
    fun allProvincesAreThere() = assertEquals(81, array("iller.json").size)
}

class ReadingPickTest {
    /** 100 everyday items and three for the morning (100, 101, 102). */
    private val items = (0 until 103).toList()
    private val occasionOf = { i: Int -> if (i >= 100) Occasion.MORNING else null }
    private fun pick(day: Long, occasion: Occasion? = null, offset: Int = 0) = Content.pick(items, occasionOf, day, occasion, offset)

    @Test
    fun everyItemIsShownOnceBeforeAnyComesBack() {
        val shown = (20_000L until 20_100L).map { pick(it) }
        assertEquals((0 until 100).toSet(), shown.toSet())
        assertEquals(shown.first(), pick(20_100L))
        listOf(1, 2, 7, 245, 404, 423).forEach { size ->
            assertEquals("size $size", size, (0 until size).map { it.toLong() * Content.stride(size) % size }.toSet().size)
        }
    }

    @Test
    fun occasionItemsTakeEveryOtherMorningAndNextWalksOn() {
        assertEquals(listOf(100, 101, 102, 100), listOf(0L, 2L, 4L, 6L).map { pick(it, Occasion.MORNING) })
        assertTrue(pick(1L, Occasion.MORNING) < 100)
        // Nothing made for the night: the item of the day.
        assertEquals(pick(4L), pick(4L, Occasion.NIGHT))
        // "Next" leaves the occasion and goes on to other items.
        val walked = (1..5).map { pick(4L, Occasion.MORNING, it) }
        assertEquals(5, walked.toSet().size)
        assertTrue(walked.all { it < 100 })
    }

    @Test
    fun fridayItemsChangeFromWeekToWeek() {
        val friday = { day: Long -> Content.pick(items, { if (it >= 100) Occasion.FRIDAY else null }, day, Occasion.FRIDAY, 0) }
        val first = LocalDate.of(2026, 12, 4).toEpochDay()
        assertEquals(3, (0L..2L).map { friday(first + it * 7) }.toSet().size)
    }

    @Test
    fun theOccasionFollowsTheVakitAndFriday() {
        assertEquals(Occasion.MORNING, occasionAt(Vakit.IMSAK, DayOfWeek.MONDAY))
        assertEquals(Occasion.MORNING, occasionAt(Vakit.GUNES, DayOfWeek.FRIDAY))
        assertNull(occasionAt(Vakit.OGLE, DayOfWeek.MONDAY))
        assertEquals(Occasion.FRIDAY, occasionAt(Vakit.IKINDI, DayOfWeek.FRIDAY))
        assertEquals(Occasion.NIGHT, occasionAt(Vakit.YATSI, DayOfWeek.FRIDAY))
    }
}

class TrackerRulesTest {
    @Test
    fun onlyMissedPrayersTouchTheKazaBalance() {
        assertEquals(1, Tracker.kazaDelta(null, PrayerStatus.MISSED))
        assertEquals(-1, Tracker.kazaDelta(PrayerStatus.MISSED, null))
        assertEquals(-1, Tracker.kazaDelta(PrayerStatus.MISSED, PrayerStatus.DONE))
        assertEquals(0, Tracker.kazaDelta(null, PrayerStatus.DONE))
        assertEquals(0, Tracker.kazaDelta(PrayerStatus.MISSED, PrayerStatus.MISSED))
    }

    @Test
    fun theStreakCountsFullDaysAndForgivesAnUnfinishedToday() {
        val full = setOf(DAY.minusDays(1), DAY.minusDays(2), DAY.minusDays(3))
        assertEquals(3, Tracker.streakOf(DAY) { if (it in full) 5 else 0 })
        assertEquals(4, Tracker.streakOf(DAY) { if (it in full || it == DAY) 5 else 0 })
        assertEquals(0, Tracker.streakOf(DAY) { if (it == DAY.minusDays(2)) 5 else 4 })
    }
}

class ForecastTest {
    private fun sample(): Forecast {
        val start = at(12) / 1000
        val midnight = at(0) / 1000
        val json = """
            {"utc_offset_seconds":10800,
             "current":{"time":$start,"temperature_2m":11.4,"apparent_temperature":9.8,"relative_humidity_2m":71,
               "is_day":1,"precipitation":0.4,"weather_code":61,"cloud_cover":90,"pressure_msl":1016.2,
               "wind_speed_10m":14.0,"wind_direction_10m":210,"wind_gusts_10m":30.1,"visibility":24000},
             "hourly":{"time":[$start,${start + 3600},${start + 7200}],"temperature_2m":[11.0,12.0,null],
               "precipitation_probability":[60,20,0],"weather_code":[61,3,0],"is_day":[1,1,1],
               "uv_index":[1.2,1.0,0.5],"wind_speed_10m":[12,13,14]},
             "daily":{"time":[$midnight],"weather_code":[61],"temperature_2m_max":[13.0],"temperature_2m_min":[7.5],
               "sunrise":[${midnight + 29000}],"sunset":[${midnight + 63000}],"uv_index_max":[2.1],
               "precipitation_sum":[3.2],"precipitation_probability_max":[80],"wind_speed_10m_max":[22.0]}}
        """
        val air = JSONObject("""{"current":{"european_aqi":35,"pm10":18.0,"pm2_5":9.0}}""")
        return Forecast.parse(JSONObject(json), air, 41.01, 28.95, at(12))
    }

    @Test
    fun readsOpenMeteo() {
        val f = sample()
        assertEquals(61, f.current.code)
        assertEquals(2, f.hours.size) // the hour without a temperature is dropped
        assertEquals(DAY, f.days.single().date)
        assertEquals("Makul", f.air!!.title)
    }

    @Test
    fun anOldAnswerFallsBackToTheHourlyForecast() {
        val f = sample()
        assertEquals(61, f.codeAt(at(12, 20)))
        assertEquals(3, f.codeAt(at(13, 30)))
        assertNull(f.codeAt(at(20)))
    }

    @Test
    fun eachTimeFallsInItsForecastHour() {
        val f = sample()
        assertEquals(11.0, f.hourAt(at(12, 59))!!.temperature, 0.0)
        assertEquals(12.0, f.hourAt(at(13, 0))!!.temperature, 0.0)
        assertNull(f.hourAt(at(11, 59))) // before the forecast starts
        assertNull(f.hourAt(at(15))) // after it ends (the last hour has no temperature and was dropped)
    }
}

class OverlayTest {
    private fun forecast(): Forecast {
        val hours = (0..23).map { h ->
            Hour(time = at(h), temperature = h.toDouble(), rainChance = 0, code = if (h < 12) 0 else 3, isDay = h in 7..17, uvIndex = 0.0, windSpeed = 0.0)
        }
        val current = Conditions(
            time = at(14), temperature = 5.4, feelsLike = 3.0, humidity = 60, code = 61, isDay = true, precipitation = 0.2,
            cloudCover = 90, pressure = 1015.0, windSpeed = 10.0, windDirection = 180, windGusts = 20.0, visibility = null,
        )
        return Forecast(41.0, 29.0, at(14), 10800, current, hours, emptyList(), null)
    }

    private fun hourOf(vakit: Vakit) = Instant.ofEpochMilli(timeline().day(DAY)[vakit]).atZone(ISTANBUL).hour

    @Test
    fun theNextEzanSkipsTheSunrise() {
        // Before sunrise the next vakit is Güneş, but nobody calls to prayer then: the next ezan is Öğle.
        assertEquals("Öğle", Overlays.build(timeline(), null, at(6, 45)).nextName)
        assertEquals("Öğle", Overlays.build(timeline(), null, at(8, 0)).nextName)
        assertEquals("Öğle", Overlays.build(timeline(), null, at(11, 0)).nextName)
        assertEquals("İkindi", Overlays.build(timeline(), null, at(13, 59)).nextName)
        // After Yatsı the next ezan is tomorrow's İmsak.
        assertEquals("İmsak", Overlays.build(timeline(), null, at(23, 0)).nextName)
    }

    @Test
    fun theRowHasTheSixVakitsAndMarksTheCurrentOne() {
        val overlay = Overlays.build(timeline(), null, at(15, 45))
        assertEquals(Vakit.entries.map { it.title }, overlay.cells.map { it.name })
        assertEquals(listOf("İkindi"), overlay.cells.filter { it.active }.map { it.name })
    }

    @Test
    fun theNextEzanCarriesTheWeatherOfItsOwnHour() {
        val overlay = Overlays.build(timeline(), forecast(), at(14, 10))
        assertEquals("İkindi", overlay.nextName)
        assertEquals("${hourOf(Vakit.IKINDI)}°", overlay.nextTemperature)
        assertEquals(3, overlay.nextCode)
        // Tomorrow's İmsak lies past the end of this sample: nothing rather than today's weather.
        assertNull(Overlays.build(timeline(), forecast(), at(23, 0)).nextTemperature)
    }

    @Test
    fun onceYatsiIsInTheRowLooksAheadAndAgreesWithTheNextEzan() {
        val timeline = timeline()
        // Yesterday 00:00 to the end of tomorrow; the temperature counts the hours, so each day's differ.
        val hours = (-24 until 48).map { h ->
            Hour(time = at(0) + h * 3_600_000L, temperature = h.toDouble(), rainChance = 0, code = 0, isDay = false, uvIndex = 0.0, windSpeed = 0.0)
        }
        val forecast = forecast().copy(hours = hours)
        fun shown(now: Long, vakit: Vakit) = Overlays.build(timeline, forecast, now).cells.first { it.name == vakit.title }.temperature
        fun on(date: java.time.LocalDate, vakit: Vakit) = "${Math.floorDiv(timeline.day(date)[vakit] - at(0), 3_600_000L)}°"

        // In the evening, after Yatsı: tomorrow's İmsak, the same as beside the next ezan; Yatsı stays tonight's.
        assertEquals(on(DAY.plusDays(1), Vakit.IMSAK), shown(at(23, 0), Vakit.IMSAK))
        assertEquals(Overlays.build(timeline, forecast, at(23, 0)).nextTemperature, shown(at(23, 0), Vakit.IMSAK))
        assertEquals(on(DAY, Vakit.YATSI), shown(at(23, 0), Vakit.YATSI))
        // After midnight the row is still yesterday's: it looks ahead to today, and Yatsı keeps yesterday evening's.
        assertEquals(on(DAY, Vakit.OGLE), shown(at(1, 0), Vakit.OGLE))
        assertEquals(on(DAY.minusDays(1), Vakit.YATSI), shown(at(1, 0), Vakit.YATSI))
        // By day: today's own times, also those already past.
        assertEquals(on(DAY, Vakit.IMSAK), shown(at(14, 10), Vakit.IMSAK))
    }

    @Test
    fun noForecastMeansNoWeatherAnywhere() {
        val overlay = Overlays.build(timeline(), null, at(10))
        assertNull(overlay.nextCode)
        assertNull(overlay.nextTemperature)
        assertNull(overlay.weatherCode)
        assertNull(overlay.weatherTemperature)
        assertTrue(overlay.cells.all { it.code == null && it.temperature == null })
    }

    @Test
    fun theHeaderShowsNowAndEachCellShowsItsOwnHour() {
        val overlay = Overlays.build(timeline(), forecast(), at(14, 10))
        assertEquals(61, overlay.weatherCode)
        assertEquals("5°", overlay.weatherTemperature)
        val imsak = overlay.cells.first { it.name == "İmsak" }
        assertEquals("${hourOf(Vakit.IMSAK)}°", imsak.temperature)
        assertEquals(0, imsak.code) // clear in the morning hours of the sample
        val yatsi = overlay.cells.first { it.name == "Yatsı" }
        assertEquals(3, yatsi.code)
    }

    @Test
    fun anUnchangedMomentGivesAnEqualOverlay() {
        // The wallpaper is repainted only when the overlay differs: equal input must compare equal.
        assertEquals(Overlays.build(timeline(), forecast(), at(14, 10)), Overlays.build(timeline(), forecast(), at(14, 11)))
        assertFalse(Overlays.build(timeline(), forecast(), at(14, 10)) == Overlays.build(timeline(), forecast(), at(15, 40)))
    }

    @Test
    fun theLiveWallpaperShowsThePanelOnTheLockScreenOnly() {
        // One picture for both screens: only while the phone is locked.
        assertTrue(panelShows(servesHome = true, servesLock = true, locked = true))
        assertFalse(panelShows(servesHome = true, servesLock = true, locked = false))
        // A picture of its own for each screen.
        assertTrue(panelShows(servesHome = false, servesLock = true, locked = false))
        assertFalse(panelShows(servesHome = true, servesLock = false, locked = true))
    }
}

class WeatherGlyphTest {
    @Test
    fun clearSkyIsASunByDayAndAMoonByNight() {
        assertEquals(Glyph.SUN, WeatherGlyphs.of(0, true))
        assertEquals(Glyph.SUN, WeatherGlyphs.of(1, true))
        assertEquals(Glyph.MOON, WeatherGlyphs.of(0, false))
        assertEquals(Glyph.MOON, WeatherGlyphs.of(1, false))
    }

    @Test
    fun partlyCloudyShowsTheSunOrMoonBehindACloud() {
        assertEquals(Glyph.PARTLY_DAY, WeatherGlyphs.of(2, true))
        assertEquals(Glyph.PARTLY_NIGHT, WeatherGlyphs.of(2, false))
        assertEquals(Glyph.CLOUD, WeatherGlyphs.of(3, true))
    }

    @Test
    fun precipitationHasItsOwnPicture() {
        assertEquals(Glyph.DRIZZLE, WeatherGlyphs.of(51, true))
        assertEquals(Glyph.RAIN, WeatherGlyphs.of(65, true))
        assertEquals(Glyph.SLEET, WeatherGlyphs.of(66, true))
        assertEquals(Glyph.SNOW, WeatherGlyphs.of(73, false))
        assertEquals(Glyph.STORM, WeatherGlyphs.of(95, true))
        assertEquals(Glyph.FOG, WeatherGlyphs.of(45, true))
    }

    @Test
    fun everyKnownCodeAndAnUnknownOneHaveAPicture() {
        val known = listOf(0, 1, 2, 3, 45, 48, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 71, 73, 75, 77, 80, 81, 82, 85, 86, 95, 96, 99)
        known.forEach { code ->
            assertTrue("code $code", WeatherGlyphs.of(code, true) in Glyph.entries)
            assertTrue("code $code at night", WeatherGlyphs.of(code, false) in Glyph.entries)
        }
        assertEquals(Glyph.CLOUD, WeatherGlyphs.of(1234, true))
    }
}

class FormatTest {
    @Test
    fun countdownAndSpan() {
        assertEquals("01:02:03", Format.countdown(3_723_000))
        assertEquals("00:00:00", Format.countdown(-5))
        assertEquals("2 sa 5 dk", Format.span(125 * 60_000L))
        assertEquals("30 dk", Format.span(30 * 60_000L))
    }

    @Test
    fun turkishDates() {
        assertEquals("4 Aralık 2026, Cuma", Format.longDate(DAY))
    }
}
