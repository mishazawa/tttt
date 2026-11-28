// PROTOTYPE, throwaway. Fake in-memory state for the voice-notes screen prototype (issue #11).
// Nothing here records audio or runs a model: timers and phrases are simulated.
package com.tttt.app.prototype

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.random.Random
import java.time.format.DateTimeFormatter

enum class Status(val label: String) {
    WaitingModel("ждёт модель"),
    Transcribing("расшифровывается"),
    Done("готово"),
    Error("ошибка"),
}

sealed interface ModelState {
    data object Missing : ModelState
    data class Downloading(val progress: Float) : ModelState
    data object Ready : ModelState
}

class FakeNote(
    val id: Long,
    val createdAt: LocalDateTime,
    val durationSec: Int,
    text: String,
    status: Status,
) {
    var text by mutableStateOf(text)
    var status by mutableStateOf(status)
}

class Recording {
    var elapsedSec by mutableIntStateOf(0)

    /** Fake microphone level, 0..1, updated ~12 times a second. */
    var level by mutableFloatStateOf(0f)

    /** Every level since the recording started, oldest first. */
    val levels = mutableStateListOf<Float>()

    /** True while the fake speaker is in a pause between phrases. */
    var inPause by mutableStateOf(false)
    val phrases = mutableStateListOf<String>()
    var pending by mutableIntStateOf(0)
}

private val samplePhrases = listOf(
    "Короче, треба завтра подзвонити в банк насчёт картки.",
    "Не забыть купить молоко і хліб, ну і кофе.",
    "Ідея для апки: зробити так, шоб текст появлявся сразу.",
    "Meeting з Сашею перенесли на пʼятницю, в три часа.",
    "Ну і ще глянути, шо там по деплою, бо вчора щось падало.",
    "Записать себе: в суботу забрати посилку на новій пошті.",
)

class PrototypeController(private val scope: CoroutineScope) {
    var firstRun by mutableStateOf(true)
    var model by mutableStateOf<ModelState>(ModelState.Missing)
    val notes = mutableStateListOf<FakeNote>()
    var recording by mutableStateOf<Recording?>(null)
        private set

    private var recordingJob: Job? = null
    private var nextId = 1L
    private var phraseIndex = 0

    init {
        seed()
    }

    private fun nextPhrase(): String = samplePhrases[phraseIndex++ % samplePhrases.size]

    private fun seed() {
        val now = LocalDateTime.now()
        notes += FakeNote(nextId++, now.minusMinutes(20), 74, "", Status.WaitingModel)
        notes += FakeNote(nextId++, now.minusHours(3), 212, List(4) { nextPhrase() }.joinToString(" "), Status.Done)
        notes += FakeNote(nextId++, now.minusDays(1), 38, "", Status.Error)
        notes += FakeNote(nextId++, now.minusDays(2), 15, nextPhrase(), Status.Done)
        notes += FakeNote(nextId++, now.minusDays(5), 296, List(6) { nextPhrase() }.joinToString(" "), Status.Done)
    }

    fun reset() {
        recordingJob?.cancel()
        recording = null
        notes.clear()
        phraseIndex = 0
        model = ModelState.Missing
        firstRun = true
        seed()
    }

    fun skipModel() {
        firstRun = false
    }

    fun downloadModel() {
        firstRun = false
        if (model !is ModelState.Missing) return
        scope.launch {
            for (step in 0..25) {
                model = ModelState.Downloading(step / 25f)
                delay(250)
            }
            model = ModelState.Ready
            val waiting = notes.filter { it.status == Status.WaitingModel }
            waiting.forEach { it.status = Status.Transcribing }
            delay(2000)
            waiting.forEach {
                it.text = List(2) { nextPhrase() }.joinToString(" ")
                it.status = Status.Done
            }
        }
    }

    fun startRecording() {
        val session = Recording()
        recording = session
        recordingJob = scope.launch {
            launch {
                // 3 s of "speech", 1 s of pause, repeated.
                var tick = 0
                while (true) {
                    delay(80)
                    tick++
                    val inPause = (tick * 80) % 4000 >= 3000
                    session.inPause = inPause
                    val target = if (inPause) Random.nextFloat() * 0.05f else 0.25f + Random.nextFloat() * 0.75f
                    session.level = session.level * 0.4f + target * 0.6f
                    session.levels += session.level
                }
            }
            while (true) {
                delay(1000)
                session.elapsedSec++
                if (model == ModelState.Ready && session.elapsedSec % 4 == 0) {
                    session.pending++
                    launch {
                        delay(1300)
                        session.pending--
                        session.phrases += nextPhrase()
                    }
                }
            }
        }
    }

    /** Returns the new note, or null when the recording was shorter than a second and got discarded. */
    fun stopRecording(): FakeNote? {
        val session = recording ?: return null
        recordingJob?.cancel()
        recording = null
        if (session.elapsedSec < 1) return null
        val modelReady = model == ModelState.Ready
        val note = FakeNote(
            id = nextId++,
            createdAt = LocalDateTime.now(),
            durationSec = session.elapsedSec,
            text = session.phrases.joinToString(" "),
            status = if (modelReady) Status.Transcribing else Status.WaitingModel,
        )
        notes.add(0, note)
        if (modelReady) {
            // Simulates finishing the queue and the last phrase after "stop".
            scope.launch {
                delay(2000)
                note.text = (note.text + " " + nextPhrase()).trim()
                note.status = Status.Done
            }
        }
        return note
    }

    /** Returns the index the note had, so it can be restored with [restore]. */
    fun delete(note: FakeNote): Int {
        val index = notes.indexOf(note)
        notes.remove(note)
        return index
    }

    fun restore(note: FakeNote, index: Int) {
        notes.add(index.coerceIn(0, notes.size), note)
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm")

fun FakeNote.dateLabel(): String = createdAt.format(dateFormat)

fun formatDuration(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

fun FakeNote.preview(): String = when {
    text.isNotBlank() -> text
    status == Status.WaitingModel -> "Текст появится, когда скачается модель"
    status == Status.Error -> "Не удалось расшифровать"
    status == Status.Transcribing -> "Расшифровывается…"
    else -> "(тишина, текста нет)"
}
