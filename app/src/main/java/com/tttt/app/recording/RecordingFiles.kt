package com.tttt.app.recording

import java.io.File

/**
 * The files of one recording, next to each other in the recordings directory.
 *
 * While recording, the raw audio is appended to [pcm]: every piece reaches the file at once,
 * so it survives the app being killed. In parallel the audio is encoded into [partialAudio],
 * which only becomes a valid m4a when the encoder is finished; then it is renamed to [audio].
 * So an [audio] file that exists is always complete.
 *
 * [pcm] is kept until the transcript is saved, so a recording whose transcription was cut off
 * can be transcribed again from it.
 */
class RecordingFiles(val audio: File) {
    val pcm = File(audio.parentFile, "${audio.nameWithoutExtension}.pcm")
    val partialAudio = File(audio.parentFile, "${audio.name}.part")

    /** Deletes everything but [audio]. */
    fun deleteWorkFiles() {
        pcm.delete()
        partialAudio.delete()
    }
}
