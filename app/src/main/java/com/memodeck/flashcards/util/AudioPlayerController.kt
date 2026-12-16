package com.memodeck.flashcards.util

import android.media.MediaPlayer
import java.io.File

class AudioPlayerController {
    private var mediaPlayer: MediaPlayer? = null

    fun play(file: File, onCompletion: () -> Unit = {}) {
        stop()
        if (!file.exists()) return
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stop()
                    onCompletion()
                }
                prepare()
                start()
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            stop()
            onCompletion()
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }
}
