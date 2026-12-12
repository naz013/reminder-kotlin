package com.github.naz013.common.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal interface AmbientSoundPlayer {
  /** Loops [sound] until [stop], replacing whatever is playing. */
  fun play(sound: AmbientSound)

  fun stop()
}

internal class AudioTrackAmbientSoundPlayer(
  dispatcherProvider: DispatcherProvider,
) : AmbientSoundPlayer {

  private val scope = CoroutineScope(SupervisorJob() + dispatcherProvider.default())
  private val lock = Any()
  private var job: Job? = null
  private var track: AudioTrack? = null
  private var cachedLoop: Pair<AmbientSound, ShortArray>? = null

  override fun play(sound: AmbientSound) {
    synchronized(lock) {
      release()
      job = scope.launch {
        val samples = loopOf(sound)
        synchronized(lock) {
          ensureActive()
          start(samples)
        }
      }
    }
  }

  override fun stop() {
    synchronized(lock) { release() }
  }

  private fun loopOf(sound: AmbientSound): ShortArray {
    cachedLoop?.takeIf { it.first == sound }?.let { return it.second }
    val samples = NoiseGenerator.loop(sound, SAMPLE_RATE * LOOP_SECONDS, SAMPLE_RATE / 2)
    cachedLoop = sound to samples
    return samples
  }

  private fun start(samples: ShortArray) {
    runCatching {
      val audioTrack = AudioTrack.Builder()
        .setAudioAttributes(ambientAudioAttributes())
        .setAudioFormat(
          AudioFormat.Builder()
            .setSampleRate(SAMPLE_RATE)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build(),
        )
        .setTransferMode(AudioTrack.MODE_STATIC)
        .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
        .build()
      track = audioTrack
      audioTrack.write(samples, 0, samples.size)
      audioTrack.setLoopPoints(0, samples.size, LOOP_FOREVER)
      audioTrack.play()
    }.onFailure {
      Logger.w(TAG, "Failed to play ambient sound: ${it.message}")
      releaseTrack()
    }
  }

  private fun release() {
    job?.cancel()
    job = null
    releaseTrack()
  }

  private fun releaseTrack() {
    track?.let { audioTrack ->
      // pause() throws on a track that never initialized, which must not skip release().
      runCatching { audioTrack.pause() }
        .onFailure { Logger.w(TAG, "Failed to pause ambient sound: ${it.message}") }
      runCatching { audioTrack.release() }
        .onFailure { Logger.w(TAG, "Failed to release ambient sound: ${it.message}") }
    }
    track = null
  }

  private companion object {
    private const val TAG = "AmbientSoundPlayer"
    private const val SAMPLE_RATE = 44_100
    private const val LOOP_SECONDS = 10
    private const val LOOP_FOREVER = -1
  }
}

internal fun ambientAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
  .setUsage(AudioAttributes.USAGE_MEDIA)
  .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
  .build()
