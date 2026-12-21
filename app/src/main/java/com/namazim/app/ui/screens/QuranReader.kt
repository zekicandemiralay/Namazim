package com.namazim.app.ui.screens

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namazim.app.app
import com.namazim.app.data.Quran
import com.namazim.app.data.QuranIndex
import com.namazim.app.data.VerseRef
import com.namazim.app.quran.Playing
import com.namazim.app.quran.QuranChoices
import com.namazim.app.quran.Recitation
import com.namazim.app.quran.SPEEDS
import com.namazim.app.quran.TURKISH_READING
import com.namazim.app.quran.Track
import com.namazim.app.quran.Voice
import com.namazim.app.quran.choose
import com.namazim.app.quran.listen
import com.namazim.app.quran.speedTitle
import com.namazim.app.quran.rememberPlayer
import com.namazim.app.quran.toggle
import com.namazim.app.ui.Page

/**
 * One surah, to read along while listening. [sura] null: wherever listening last was (the notification leads
 * here). [verse]: where to open it.
 */
@Composable
fun QuranReader(sura: Int?, verse: Int?, onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.app.quran
    val choices by prefs.flow.collectAsStateWithLifecycle()
    val index = remember { Quran.index(context) }
    val connection = rememberPlayer()
    val player = connection.controller
    val state = connection.state
    val track = state.track

    val start = remember {
        if (sura != null) VerseRef(sura, (verse ?: 1).coerceIn(1, index.sura(sura).verses)) else prefs.value.last ?: VerseRef(1, 1)
    }
    var shown by rememberSaveable { mutableIntStateOf(start.sura) }
    // The verse still to be scrolled to, and the verse the play button was asked to start at (0: none).
    var target by rememberSaveable { mutableIntStateOf(start.verse) }
    var chosen by rememberSaveable { mutableIntStateOf(if (sura != null && verse != null) start.verse else 0) }
    var picking by remember { mutableStateOf(false) }
    val info = index.sura(shown)
    val text = remember(shown) { Quran.sura(context, shown) }
    // Item 0 is the heading; verse n is item n.
    val list = rememberLazyListState()

    fun show(number: Int, at: Int = 1) {
        shown = number
        target = at
        chosen = 0
    }

    fun listenFrom(from: Int) {
        chosen = 0
        player?.listen(choices.reciter, text, shown, from)
    }

    LaunchedEffect(shown, target) {
        if (target > 0) {
            list.scrollToItem(if (target == 1) 0 else target)
            target = 0
        }
    }
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) chosen = 0 }
    }
    Following(track, shown, list) { show(it.sura, it.verse) }
    // The screen stays on while there is something to read along with.
    val view = LocalView.current
    DisposableEffect(view, state.active) {
        view.keepScreenOn = state.active
        onDispose { view.keepScreenOn = false }
    }

    if (picking) {
        VerseDialog(info.verses, onDismiss = { picking = false }) { picked ->
            picking = false
            target = picked
            if (state.active) listenFrom(picked) else chosen = picked
        }
    }

    val here = track?.sura == shown
    Page(
        "${info.name} Sûresi",
        onBack,
        actions = {
            fun size(change: Float) = prefs.update { it.copy(textScale = (it.textScale + change).coerceIn(0.7f, 1.9f)) }
            IconButton(onClick = { size(-0.15f) }) { Icon(Icons.Filled.TextDecrease, "Yazıyı küçült") }
            IconButton(onClick = { size(0.15f) }) { Icon(Icons.Filled.TextIncrease, "Yazıyı büyüt") }
            IconButton(onClick = { picking = true }) { Icon(Icons.Filled.FormatListNumbered, "Ayete git") }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            LanguageBar(
                choices,
                onVoice = { voice -> prefs.choose(context, player) { it.copy(voice = voice) } },
                onOther = { on ->
                    prefs.update { if (it.voice == Voice.ARABIC) it.copy(showMeaning = on) else it.copy(showArabic = on) }
                },
            )
            LazyColumn(
                Modifier.weight(1f),
                state = list,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "head$shown") {
                    Heading(
                        index,
                        shown,
                        choices,
                        basmalaPlaying = here && track?.basmala == true,
                        onListen = { listenFrom(1) },
                        onSura = ::show,
                    )
                }
                items(info.verses, key = { "$shown/${it + 1}" }) { i ->
                    val number = i + 1
                    // A merged meaning is read once, under its first verse: both light up.
                    val current = here && !track.basmala && (
                        track.verse == number ||
                            (track.reciter == TURKISH_READING && text.continues(number) && track.verse == number - 1)
                        )
                    Verse(
                        number = number,
                        arabic = text.arabic[i],
                        meaning = if (text.continues(number)) null else text.meaning[i],
                        sajda = VerseRef(shown, number) in index.sajda,
                        current = current,
                        choices = choices,
                        onClick = { if (current) player?.toggle() else listenFrom(number) },
                    )
                }
                item(key = "foot$shown") { Neighbours(index, shown, ::show) }
            }
            PlayerBar(
                index,
                state,
                speed = choices.speed.takeIf { choices.voice == Voice.ARABIC },
                onSpeed = { speed -> prefs.choose(context, player) { it.copy(speed = speed) } },
                onPrevious = { player?.seekToPreviousMediaItem() },
                onNext = { player?.seekToNextMediaItem() },
                onPlay = {
                    when {
                        state.active -> player?.pause()
                        chosen > 0 -> listenFrom(chosen)
                        here -> player?.toggle()
                        // Looking at another surah than the one lined up: play what is on the screen.
                        else -> listenFrom(list.firstVisibleItemIndex.coerceIn(1, info.verses))
                    }
                },
            )
        }
    }
}

/** Keeps the page with the voice: verse by verse, and on into the next surah. */
@Composable
private fun Following(track: Track?, shown: Int, list: LazyListState, turn: (Track) -> Unit) {
    var before by remember { mutableStateOf<Track?>(null) }
    LaunchedEffect(track?.id) {
        val now = track ?: return@LaunchedEffect
        val last = before
        before = now
        // Nothing to follow on arrival: the page was opened where it was asked to.
        if (last == null) return@LaunchedEffect
        if (now.sura == shown) {
            list.animateScrollToItem(if (now.basmala || now.verse == 1) 0 else now.verse)
        } else if (last.sura == shown && now.sura == shown + 1) {
            turn(now)
        }
    }
}

/** Which language is heard, and whether the other one is shown with it. */
@Composable
private fun LanguageBar(choices: QuranChoices, onVoice: (Voice) -> Unit, onOther: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        VoiceSelector(choices.voice, Modifier.weight(1f), onVoice)
        Spacer(Modifier.width(12.dp))
        FilterChip(
            selected = choices.showOther,
            onClick = { onOther(!choices.showOther) },
            label = { Text(if (choices.voice == Voice.ARABIC) "Meal" else "Arapça metin") },
            leadingIcon = if (choices.showOther) {
                { Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }
            } else {
                null
            },
        )
    }
}

@Composable
private fun Heading(
    index: QuranIndex,
    sura: Int,
    choices: QuranChoices,
    basmalaPlaying: Boolean,
    onListen: () -> Unit,
    onSura: (Int) -> Unit,
) {
    val context = LocalContext.current
    val info = index.sura(sura)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Neighbours(index, sura, onSura)
        Text(
            "${if (info.meccan) "Mekkî" else "Medenî"} · ${info.verses} ayet · ${index.juzOf(VerseRef(sura, 1))}. cüz",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onListen) {
            Icon(Icons.Filled.PlayArrow, null)
            Spacer(Modifier.width(8.dp))
            Text("Baştan dinle")
        }
        if (Recitation.hasOpening(sura)) {
            // The opening words are Fâtiha's first verse, taken from the same text.
            val opening = remember { Quran.sura(context, 1) }
            Spacer(Modifier.height(8.dp))
            Highlight(basmalaPlaying) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Arabic(opening.arabic[0], choices.textScale)
                    if (choices.voice == Voice.TURKISH || choices.showMeaning) {
                        Text(
                            opening.meaning[0],
                            fontSize = (14 * choices.textScale).sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** The surahs on either side of this one. */
@Composable
private fun Neighbours(index: QuranIndex, sura: Int, onSura: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Neighbour(index, sura - 1, "‹ ", "", onSura)
        Neighbour(index, sura + 1, "", " ›", onSura, end = true)
    }
}

@Composable
private fun RowScope.Neighbour(
    index: QuranIndex,
    sura: Int,
    before: String,
    after: String,
    onSura: (Int) -> Unit,
    end: Boolean = false,
) {
    Column(Modifier.weight(1f), horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        if (sura in 1..index.suras.size) {
            TextButton(onClick = { onSura(sura) }) { Text(before + index.sura(sura).name + after, maxLines = 1) }
        }
    }
}

@Composable
private fun Highlight(on: Boolean, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val color = if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val shape = RoundedCornerShape(16.dp)
    if (onClick != null) {
        Surface(onClick = onClick, color = color, shape = shape, modifier = Modifier.fillMaxWidth()) { content() }
    } else {
        Surface(color = color, shape = shape, modifier = Modifier.fillMaxWidth()) { content() }
    }
}

/** A verse: the language being read first and large, the other under it if it is wanted. */
@Composable
private fun Verse(
    number: Int,
    arabic: String,
    meaning: String?,
    sajda: Boolean,
    current: Boolean,
    choices: QuranChoices,
    onClick: () -> Unit,
) {
    val scale = choices.textScale
    val turkish = choices.voice == Voice.TURKISH
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    @Composable
    fun Meaning() {
        if (meaning != null) {
            Text(
                meaning,
                Modifier.fillMaxWidth(),
                fontSize = ((if (turkish) 18 else 15) * scale).sp,
                lineHeight = ((if (turkish) 27 else 22) * scale).sp,
                color = if (turkish) Color.Unspecified else muted,
            )
        } else {
            Text(
                "Meali yukarıdaki ayetle birlikte verilmiştir.",
                fontSize = (13 * scale).sp,
                fontStyle = FontStyle.Italic,
                color = muted,
            )
        }
    }

    Highlight(current, onClick) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                "$number. ayet" + if (sajda) " · Secde ayeti" else "",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
            )
            Spacer(Modifier.height(6.dp))
            if (turkish) {
                Meaning()
                if (choices.showArabic) {
                    Spacer(Modifier.height(8.dp))
                    Arabic(arabic, scale * 0.9f, muted)
                }
            } else {
                Arabic(arabic, scale * 1.1f)
                if (choices.showMeaning) {
                    Spacer(Modifier.height(8.dp))
                    Meaning()
                }
            }
        }
    }
}

/** Back a verse, play or pause, on a verse; and what is being heard. */
@Composable
private fun PlayerBar(
    index: QuranIndex,
    state: Playing,
    speed: Float?,
    onSpeed: (Float) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlay: () -> Unit,
) {
    val track = state.track
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when {
                    state.failed -> NO_AUDIO
                    track == null -> "Dinlemek için bir ayete dokunun"
                    else -> index.sura(track.sura).name + (if (track.basmala) " · Besmele" else " · ${track.verse}. ayet") +
                        " · " + track.reciter.name
                },
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious, enabled = state.hasPrevious) { Icon(Icons.Filled.SkipPrevious, "Önceki ayet") }
                Spacer(Modifier.width(16.dp))
                PlayButton(state, Modifier.size(56.dp), onPlay)
                Spacer(Modifier.width(16.dp))
                IconButton(onClick = onNext, enabled = state.hasNext) { Icon(Icons.Filled.SkipNext, "Sonraki ayet") }
            }
            if (speed != null) SpeedBar(speed, onSpeed)
        }
    }
}

/** How fast the Arabic recitation goes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedBar(speed: Float, onSpeed: (Float) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp)) {
        SPEEDS.forEachIndexed { i, option ->
            SegmentedButton(
                selected = option == speed,
                onClick = { onSpeed(option) },
                shape = SegmentedButtonDefaults.itemShape(i, SPEEDS.size),
                modifier = Modifier.semantics { contentDescription = "Hız ${speedTitle(option)}" },
            ) { Text(speedTitle(option)) }
        }
    }
}

/** Asks for a verse number of the surah on the screen. */
@Composable
private fun VerseDialog(verses: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var typed by remember { mutableStateOf("") }
    val verse = typed.toIntOrNull()?.takeIf { it in 1..verses }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ayete git") },
        text = {
            OutlinedTextField(
                value = typed,
                onValueChange = { new -> typed = new.filter { it.isDigit() }.take(3) },
                modifier = Modifier.focusRequester(focus),
                label = { Text("Ayet numarası (1–$verses)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { verse?.let(onPick) }),
            )
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = { TextButton(onClick = { verse?.let(onPick) }, enabled = verse != null) { Text("Git") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
