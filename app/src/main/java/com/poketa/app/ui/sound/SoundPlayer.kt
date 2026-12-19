package com.poketa.app.ui.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.poketa.app.R

object SoundPlayer {
    private var pool: SoundPool? = null
    private val soundIds = HashMap<Int, Int>()

    fun init(context: Context) {
        if (pool != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val created = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attributes).build()
        pool = created
        listOf(
            R.raw.poketa_tap,
            R.raw.poketa_success,
            R.raw.poketa_error,
            R.raw.poketa_coin
        ).forEach { resId ->
            soundIds[resId] = created.load(context.applicationContext, resId, 1)
        }
    }

    fun play(context: Context, resId: Int, volume: Float) {
        if (pool == null) init(context)
        val soundId = soundIds[resId] ?: return
        val vol = volume.coerceIn(0f, 1f)
        runCatching { pool?.play(soundId, vol, vol, 1, 0, 1f) }
    }
}
