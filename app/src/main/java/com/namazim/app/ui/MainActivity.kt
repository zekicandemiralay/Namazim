package com.namazim.app.ui

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.namazim.app.app
import com.namazim.app.core.Qibla
import com.namazim.app.data.Locations
import com.namazim.app.data.TextSize
import com.namazim.app.notify.RefreshWorker
import com.namazim.app.notify.Scheduler
import com.namazim.app.ui.screens.AboutScreen
import com.namazim.app.ui.screens.CalendarScreen
import com.namazim.app.ui.screens.DuaScreen
import com.namazim.app.ui.screens.HomeScreen
import com.namazim.app.ui.screens.MenuScreen
import com.namazim.app.ui.screens.MosqueScreen
import com.namazim.app.ui.screens.Onboarding
import com.namazim.app.ui.screens.PlaceScreen
import com.namazim.app.ui.screens.QiblaScreen
import com.namazim.app.ui.screens.QuranReader
import com.namazim.app.ui.screens.QuranScreen
import com.namazim.app.ui.screens.ReadingScreen
import com.namazim.app.ui.screens.SettingsScreen
import com.namazim.app.ui.screens.ShareScreen
import com.namazim.app.ui.screens.TrackScreen
import com.namazim.app.ui.screens.WallpaperScreen
import com.namazim.app.ui.screens.WeatherScreen
import com.namazim.app.ui.screens.ZikirScreen
import com.namazim.app.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lets the zikir counter use the volume buttons while it is on screen. */
object VolumeKeys {
    var onPress: (() -> Unit)? = null
}

private data class Tab(val route: String, val title: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("vakitler", "Vakitler", Icons.Filled.Schedule),
    Tab("takip", "Namazlarım", Icons.Filled.Park),
    Tab("kuran", "Kur'an", Icons.AutoMirrored.Filled.MenuBook),
    Tab("zikir", "Zikir", Icons.Filled.RadioButtonChecked),
    Tab("menu", "Menü", Icons.Filled.Menu),
)

/** Five names have to fit side by side: the bottom bar grows with the text size only this far. */
private const val BAR_SCALE = 1.1f

class MainActivity : ComponentActivity() {
    /** The page a notification or widget asked for. */
    private val requested = mutableStateOf<String?>(null)

    /** The text size this activity was built with. */
    private var textSize = TextSize.NORMAL

    // The size is set on the activity itself, so that dialogs and menus get it too.
    override fun attachBaseContext(newBase: Context) {
        textSize = newBase.app.settings.value.textSize
        val scale = textSize.fontScale(newBase.resources.configuration.fontScale)
        super.attachBaseContext(newBase.createConfigurationContext(Configuration().apply { fontScale = scale }))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) requested.value = intent?.getStringExtra(EXTRA_PAGE)
        setContent {
            val settings by app.settings.flow.collectAsStateWithLifecycle()
            LaunchedEffect(settings.textSize) { if (settings.textSize != textSize) recreate() }
            NamazimTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Root(requested.value) { requested.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requested.value = intent.getStringExtra(EXTRA_PAGE)
    }

    override fun onResume() {
        super.onResume()
        RefreshWorker.runNow(this)
        followDevice()
    }

    /** When the place comes from the phone, move with it. */
    private fun followDevice() {
        val settings = app.settings
        val place = settings.value.place
        if (!place.fromDevice || !Locations.hasPermission(this)) return
        lifecycleScope.launch {
            val found = Locations.current(applicationContext) ?: return@launch
            val moved = Qibla.distanceKm(place.latitude, place.longitude, found.latitude, found.longitude)
            // Only a real move: small GPS jitter must not reshuffle the times.
            if (moved > 3 && settings.value.place == place) {
                settings.update { it.copy(place = found) }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handler = VolumeKeys.onPress
        val volume = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (handler != null && volume) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) handler()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val EXTRA_PAGE = "page"
    }
}

@Composable
private fun Root(requested: String?, onHandled: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val settings by app.settings.flow.collectAsStateWithLifecycle()
    val tracked by app.tracker.version.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf("vakitler") }
    val stack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { mutableStateListOf<String>().apply { addAll(it) } })) {
        mutableStateListOf<String>()
    }

    fun open(route: String) {
        if (TABS.any { it.route == route }) {
            stack.clear()
            tab = route
        } else if (stack.lastOrNull() != route) {
            stack.add(route)
        }
    }

    fun back() {
        stack.removeLastOrNull()
    }

    // The surah list keeps its place while a surah is open.
    val kept = rememberSaveableStateHolder()

    // Anything changed in the settings reaches alarms, widgets and wallpaper at once.
    val first = remember { settings }
    LaunchedEffect(settings) {
        if (settings !== first) {
            delay(400)
            withContext(Dispatchers.IO) {
                Scheduler.schedule(context)
                Widgets.updateAll(context)
            }
            RefreshWorker.runNow(context)
        }
    }
    LaunchedEffect(tracked) {
        if (tracked > 0) {
            withContext(Dispatchers.IO) {
                Scheduler.schedule(context)
                Widgets.updateAll(context)
            }
        }
    }

    if (!settings.onboarded) {
        Onboarding()
        return
    }

    LaunchedEffect(requested) {
        if (requested != null) {
            stack.clear()
            open(requested)
            onHandled()
        }
    }

    BackHandler(enabled = stack.isNotEmpty() || tab != "vakitler") {
        if (stack.isNotEmpty()) back() else tab = "vakitler"
    }

    val page = stack.lastOrNull()
    if (page != null) {
        // A reading page is "ayet" or "hadis", optionally with the item to start at: "hadis:12".
        when (page.substringBefore(':')) {
            "arkaplan" -> WallpaperScreen(::back)
            "kible" -> QiblaScreen(::back)
            "camiler" -> MosqueScreen(::back)
            "takvim" -> CalendarScreen(::back)
            "dua" -> DuaScreen(::back)
            "hava" -> WeatherScreen(::back, ::open)
            "kart" -> key(page) { ShareScreen(page.substringAfter(':', ""), ::back) }
            // "sure:2" or "sure:2:255"; a bare "sure" is wherever listening last was.
            "sure" -> key(page) {
                val parts = page.split(':').map { it.toIntOrNull() }
                QuranReader(parts.getOrNull(1)?.takeIf { it in 1..114 }, parts.getOrNull(2), ::back)
            }
            "ayet" -> key(page) { ReadingScreen(0, page.substringAfter(':', "").toIntOrNull(), ::back, ::open) }
            "hadis" -> key(page) { ReadingScreen(1, page.substringAfter(':', "").toIntOrNull(), ::back, ::open) }
            "ayarlar" -> SettingsScreen(::back, ::open)
            "konum" -> PlaceScreen(::back)
            "hakkinda" -> AboutScreen(::back)
            else -> LaunchedEffect(page) { back() }
        }
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, minOf(density.fontScale, BAR_SCALE))) {
                NavigationBar {
                    TABS.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item.route,
                            onClick = { tab = item.route },
                            icon = { Icon(item.icon, null, Modifier.size(28.dp)) },
                            // The longest name may reach a little past its fifth of the bar, evenly on both sides.
                            label = { Text(item.title, Modifier.wrapContentWidth(unbounded = true), maxLines = 1, softWrap = false) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
            when (tab) {
                "takip" -> TrackScreen()
                "kuran" -> kept.SaveableStateProvider("kuran") { QuranScreen(::open) }
                "zikir" -> ZikirScreen()
                "menu" -> MenuScreen(::open)
                else -> HomeScreen(::open)
            }
        }
    }
}
