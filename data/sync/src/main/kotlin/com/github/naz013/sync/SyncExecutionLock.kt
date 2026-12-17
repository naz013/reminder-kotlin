package com.github.naz013.sync

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Serializes cloud sync operations across concurrent background workers so they do not
 * pile up duplicate Drive/GMS calls and serialization buffers in memory at the same time.
 */
internal class SyncExecutionLock(
  private val mutex: Mutex = Mutex()
) {
  suspend inline fun <T> withLock(action: () -> T): T = mutex.withLock(action = action)
}
