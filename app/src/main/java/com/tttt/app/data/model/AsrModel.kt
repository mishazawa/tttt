package com.tttt.app.data.model

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.tttt.app.transcription.SPEECH_SAMPLE_RATE

/**
 * The speech recognition model the app downloads, and how to load it.
 *
 * Everything model-specific lives here: to switch to another model, change the [spec]
 * (link, checksum, size, files) and [recognizerConfig].
 */
object AsrModel {
    private const val MODEL_FILE = "model.int8.onnx"
    private const val TOKENS_FILE = "tokens.txt"

    /** NVIDIA Multilingual FastConformer (CTC, int8) from the sherpa-onnx `asr-models` release. */
    val spec = ModelSpec(
        url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
            "sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8.tar.bz2",
        sha256 = "2116eebbfc923ee3332a244e8c933ccc1b7e6783070f7bf842d0b5fc64f6ae33",
        archiveBytes = 102_261_698,
        // The archive (98 MB) and the extracted model (127 MB) exist side by side for a moment.
        requiredFreeBytes = 250L * 1024 * 1024,
        files = listOf(MODEL_FILE, TOKENS_FILE),
    )

    /** Recognizer settings for the files that [ModelInstaller] put into [model]. */
    fun recognizerConfig(model: InstalledModel): OfflineRecognizerConfig = OfflineRecognizerConfig(
        featConfig = FeatureConfig(sampleRate = SPEECH_SAMPLE_RATE, featureDim = 80),
        modelConfig = OfflineModelConfig(
            nemo = OfflineNemoEncDecCtcModelConfig(model = model.file(MODEL_FILE).absolutePath),
            tokens = model.file(TOKENS_FILE).absolutePath,
            numThreads = 2,
        ),
    )
}

/**
 * What to download and what to keep from it.
 *
 * @property archiveBytes size of the `.tar.bz2`, for progress before the server reports it.
 * @property requiredFreeBytes free space to check for before downloading.
 * @property files names of the files to extract; the archive's folder structure is dropped.
 */
data class ModelSpec(
    val url: String,
    val sha256: String,
    val archiveBytes: Long,
    val requiredFreeBytes: Long,
    val files: List<String>,
)
