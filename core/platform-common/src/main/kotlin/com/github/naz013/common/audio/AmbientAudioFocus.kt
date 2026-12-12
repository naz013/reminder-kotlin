package com.github.naz013.common.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.github.naz013.logging.Logger

internal enum class AudioFocusEvent {
  Gained,
  LostTransient,
  Lost,
}

internal interface AmbientAudioFocus {
  /** Returns false when focus is denied; [onEvent] reports later changes until [abandon]. */
  fun request(onEvent: (AudioFocusEvent) -> Unit): Boolean

  fun abandon()
}

internal class AndroidAmbientAudioFocus(
  private val context: Context,
) : AmbientAudioFocus {

  private val audioManager = context.getSystemService(AudioManager::class.java)
  private var focusRequest: AudioFocusRequest? = null
  private var noisyReceiver: BroadcastReceiver? = null

  override fun request(onEvent: (AudioFocusEvent) -> Unit): Boolean {
    abandon()
    // Ducking is left to the system, so "can duck" losses need no handling.
    val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
      .setAudioAttributes(ambientAudioAttributes())
      .setOnAudioFocusChangeListener(
        { change ->
          when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> onEvent(AudioFocusEvent.Gained)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> onEvent(AudioFocusEvent.LostTransient)
            AudioManager.AUDIOFOCUS_LOSS -> onEvent(AudioFocusEvent.Lost)
          }
        },
        Handler(Looper.getMainLooper()),
      )
      .build()
    if (audioManager.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
      Logger.i(TAG, "Audio focus denied")
      return false
    }
    focusRequest = request
    // Unplugged headphones must not dump the noise on the speaker.
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        onEvent(AudioFocusEvent.Lost)
      }
    }
    context.registerReceiver(receiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    noisyReceiver = receiver
    return true
  }

  override fun abandon() {
    focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    focusRequest = null
    noisyReceiver?.let { context.unregisterReceiver(it) }
    noisyReceiver = null
  }

  private companion object {
    private const val TAG = "AmbientAudioFocus"
  }
}
