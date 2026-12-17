package com.github.naz013.logging

import android.util.Log
import org.slf4j.LoggerFactory
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionHandler
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal interface LogcatWriter {
  fun info(tag: String, message: String)
  fun debug(tag: String, message: String)
  fun error(tag: String, message: String, throwable: Throwable? = null)
  fun warning(tag: String, message: String, throwable: Throwable? = null)
  fun verbose(tag: String, message: String)
}

internal class AndroidLogcatWriter : LogcatWriter {
  override fun info(tag: String, message: String) {
    Log.i(tag, message)
  }

  override fun debug(tag: String, message: String) {
    Log.d(tag, message)
  }

  override fun error(tag: String, message: String, throwable: Throwable?) {
    if (throwable != null) {
      Log.e(tag, message, throwable)
    } else {
      Log.e(tag, message)
    }
  }

  override fun warning(tag: String, message: String, throwable: Throwable?) {
    if (throwable != null) {
      Log.w(tag, message, throwable)
    } else {
      Log.w(tag, message)
    }
  }

  override fun verbose(tag: String, message: String) {
    Log.v(tag, message)
  }
}

internal class LoggerProviderImpl(
  private val executor: Executor = createDefaultExecutor(),
  private val loggerFactory: () -> org.slf4j.Logger = { LoggerFactory.getLogger(FILE_LOGGER_NAME) },
  private val logcatWriter: LogcatWriter = AndroidLogcatWriter(),
) : LoggerProvider {

  // Accessed exclusively on the single-threaded executor.
  private var slf4jLogger: org.slf4j.Logger? = null
  private var initAttempted: Boolean = false

  init {
    // Warm up Logback off the main thread; AndroidContextUtil.setupProperties performs disk I/O.
    enqueue {
      val _ = getOrInitLogger()
    }
  }

  override fun info(tag: String, message: String) {
    logcatWriter.info(tag, message)
    enqueue { getOrInitLogger()?.info("$tag: $message") }
  }

  override fun debug(tag: String, message: String) {
    logcatWriter.debug(tag, message)
    enqueue { getOrInitLogger()?.debug("$tag: $message") }
  }

  override fun error(tag: String, message: String) {
    logcatWriter.error(tag, message)
    enqueue { getOrInitLogger()?.error("$tag: $message") }
  }

  override fun error(tag: String, message: String, throwable: Throwable) {
    logcatWriter.error(tag, message, throwable)
    enqueue { getOrInitLogger()?.error("$tag: $message", throwable) }
  }

  override fun warning(tag: String, message: String) {
    logcatWriter.warning(tag, message)
    enqueue { getOrInitLogger()?.warn("$tag: $message") }
  }

  override fun warning(tag: String, message: String, throwable: Throwable) {
    logcatWriter.warning(tag, message, throwable)
    enqueue { getOrInitLogger()?.warn("$tag: $message", throwable) }
  }

  override fun verbose(tag: String, message: String) {
    logcatWriter.verbose(tag, message)
    enqueue { getOrInitLogger()?.trace("$tag: $message") }
  }

  private fun enqueue(action: () -> Unit) {
    val _ = runCatching { executor.execute(action) }
  }

  private fun getOrInitLogger(): org.slf4j.Logger? {
    if (!initAttempted) {
      initAttempted = true
      slf4jLogger = runCatching { loggerFactory() }
        .onFailure { error ->
          logcatWriter.error(FILE_LOGGER_NAME, "Failed to initialize SLF4J logger", error)
        }
        .getOrNull()
    }
    return slf4jLogger
  }

  companion object {
    private const val FILE_LOGGER_NAME = "FileLogger"
    internal const val MAX_PENDING_LOGS = 512

    internal fun createDefaultExecutor(
      maxQueueSize: Int = MAX_PENDING_LOGS,
    ): ThreadPoolExecutor {
      val threadFactory = ThreadFactory { runnable ->
        Thread(runnable, "FileLogger-IO").apply {
          isDaemon = true
        }
      }
      val dropOldestHandler = RejectedExecutionHandler { runnable, pool ->
        if (!pool.isShutdown) {
          pool.queue.poll()
          pool.queue.offer(runnable)
        }
      }
      return ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(maxQueueSize),
        threadFactory,
        dropOldestHandler,
      )
    }
  }
}
