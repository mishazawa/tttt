package com.tttt.app

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import com.tttt.app.data.model.AsrModel
import com.tttt.app.data.model.InstalledModel
import com.tttt.app.data.model.ModelManager
import com.tttt.app.data.model.WorkManagerModelManager
import com.tttt.app.data.note.NoteDatabase
import com.tttt.app.data.note.NoteRepository
import com.tttt.app.data.settings.AppSettings
import com.tttt.app.recording.AndroidMicrophone
import com.tttt.app.recording.M4aRecordingStorage
import com.tttt.app.recording.Recorder
import com.tttt.app.recording.RecorderState
import com.tttt.app.recording.RecordingOutcome
import com.tttt.app.recording.RecordingService
import com.tttt.app.transcription.BackgroundTranscription
import com.tttt.app.transcription.BackgroundTranscriptionWorker
import com.tttt.app.transcription.DevicePressureGate
import com.tttt.app.transcription.M4aPcmSource
import com.tttt.app.transcription.PhraseDetector
import com.tttt.app.transcription.SherpaTranscriber
import com.tttt.app.transcription.SileroPhraseDetector
import com.tttt.app.transcription.Transcriber
import com.tttt.app.transcription.TranscriptionWorker
import com.tttt.app.transcription.transcribeRecordingFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

/** Creates the app's long-lived objects by hand: the app is too small for a DI framework. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database by lazy { NoteDatabase.create(appContext) }

    val noteRepository by lazy {
        NoteRepository(database.noteDao(), recordingsDirectory = File(appContext.filesDir, "recordings"))
    }

    val settings by lazy { AppSettings(appContext.settingsDataStore) }

    /** The model is large and can be downloaded again, so it stays out of backups. */
    val installedModel = InstalledModel(File(appContext.noBackupFilesDir, "asr-model"))

    val modelManager: ModelManager by lazy {
        WorkManagerModelManager(appContext, AsrModel.spec, installedModel)
    }

    /** Loads the model. Only call it when the model state is ready, and off the main thread. */
    fun createTranscriber(): Transcriber = SherpaTranscriber(AsrModel.recognizerConfig(installedModel))

    fun createPhraseDetector(): PhraseDetector = SileroPhraseDetector(appContext.assets)

    /** Work that outlives screens, such as finishing a recording's transcript. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The one model in memory, shared by everything that transcribes. */
    val transcriptionWorker by lazy {
        TranscriptionWorker(
            createTranscriber = ::createTranscriber,
            gate = DevicePressureGate(appContext),
            dispatcher = Dispatchers.Default,
        )
    }

    val recorder by lazy {
        Recorder(
            scope = appScope,
            noteRepository = noteRepository,
            modelManager = modelManager,
            microphone = AndroidMicrophone(appContext),
            storage = M4aRecordingStorage(),
            createPhraseDetector = ::createPhraseDetector,
            transcription = transcriptionWorker,
            keepAlive = { RecordingService.start(appContext) },
            ioDispatcher = Dispatchers.IO,
            cpuDispatcher = Dispatchers.Default,
        )
    }

    /** Transcribes notes that waited for the model, and notes the owner asks to transcribe again. */
    val backgroundTranscription by lazy {
        BackgroundTranscription(
            noteRepository = noteRepository,
            modelState = modelManager.state,
            isRecordingComplete = { note -> File(note.audioPath).exists() },
            transcribeRecording = { note ->
                transcribeRecordingFile(
                    openSource = { M4aPcmSource(File(note.audioPath)) },
                    createPhraseDetector = ::createPhraseDetector,
                    worker = transcriptionWorker,
                    ioDispatcher = Dispatchers.IO,
                )
            },
            schedule = { request -> BackgroundTranscriptionWorker.enqueue(appContext, request) },
        )
    }

    /** Finishes the recordings cut off by the app being killed; started by [startBackgroundWork]. */
    val recovery: Job by lazy { recorder.recoverInterruptedRecordings() }

    /** Call once when the app starts. */
    fun startBackgroundWork() {
        recovery.start()
        val recordingSaved = recorder.state
            .filter { it is RecorderState.Ended && it.outcome is RecordingOutcome.Saved }
            .map { }
        appScope.launch { backgroundTranscription.transcribeWaitingNotesWhenModelReady(recordingSaved) }
    }
}

private val Context.settingsDataStore by preferencesDataStore(name = "settings")
