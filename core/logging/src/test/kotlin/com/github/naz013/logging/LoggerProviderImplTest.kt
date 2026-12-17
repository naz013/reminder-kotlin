package com.github.naz013.logging

import io.mockk.mockk
import io.mockk.verify
import io.mockk.verifyOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

class LoggerProviderImplTest {

  private val slf4jLogger: org.slf4j.Logger = mockk(relaxed = true)
  private val logcatWriter: LogcatWriter = mockk(relaxed = true)

  @Test
  fun `does not initialize slf4j logger on caller thread during construction`() {
    val callerThread = Thread.currentThread()
    val initThread = AtomicReference<Thread>()
    val initDone = CountDownLatch(1)
    val executor = LoggerProviderImpl.createDefaultExecutor()

    try {
      val _ = LoggerProviderImpl(
        executor = executor,
        loggerFactory = {
          initThread.set(Thread.currentThread())
          initDone.countDown()
          slf4jLogger
        },
        logcatWriter = logcatWriter,
      )

      assertTrue("Expected background initialization to complete", initDone.await(5, TimeUnit.SECONDS))
      assertNotEquals(callerThread, initThread.get())
      assertEquals("FileLogger-IO", initThread.get().name)
    } finally {
      executor.shutdownNow()
    }
  }

  @Test
  fun `flushes early logs in order after slow initialization completes without blocking caller`() {
    val initStarted = CountDownLatch(1)
    val allowInitToFinish = CountDownLatch(1)
    val flushed = CountDownLatch(1)
    val executor = LoggerProviderImpl.createDefaultExecutor()

    try {
      val provider = LoggerProviderImpl(
        executor = executor,
        loggerFactory = {
          initStarted.countDown()
          allowInitToFinish.await(5, TimeUnit.SECONDS)
          slf4jLogger
        },
        logcatWriter = logcatWriter,
      )

      assertTrue(initStarted.await(5, TimeUnit.SECONDS))

      provider.info("Startup", "first")
      provider.warning("Startup", "second")
      provider.error("Startup", "third")

      verify(exactly = 1) { logcatWriter.info("Startup", "first") }
      verify(exactly = 1) { logcatWriter.warning("Startup", "second", null) }
      verify(exactly = 1) { logcatWriter.error("Startup", "third", null) }
      verify(exactly = 0) { slf4jLogger.info(any()) }

      allowInitToFinish.countDown()
      executor.execute { flushed.countDown() }
      assertTrue(flushed.await(5, TimeUnit.SECONDS))

      verifyOrder {
        slf4jLogger.info("Startup: first")
        slf4jLogger.warn("Startup: second")
        slf4jLogger.error("Startup: third")
      }
    } finally {
      allowInitToFinish.countDown()
      executor.shutdownNow()
    }
  }

  @Test
  fun `delegates all log levels to logcat and slf4j logger and initializes factory once`() {
    val factoryCalls = AtomicInteger(0)
    val directExecutor = Executor { runnable -> runnable.run() }
    val errorThrowable = IllegalStateException("boom")
    val warningThrowable = IllegalArgumentException("warn")

    val provider = LoggerProviderImpl(
      executor = directExecutor,
      loggerFactory = {
        factoryCalls.incrementAndGet()
        slf4jLogger
      },
      logcatWriter = logcatWriter,
    )

    provider.info("Tag", "info msg")
    provider.debug("Tag", "debug msg")
    provider.error("Tag", "error msg")
    provider.error("Tag", "error with throwable", errorThrowable)
    provider.warning("Tag", "warn msg")
    provider.warning("Tag", "warn with throwable", warningThrowable)
    provider.verbose("Tag", "verbose msg")

    assertEquals(1, factoryCalls.get())
    verify(exactly = 1) { slf4jLogger.info("Tag: info msg") }
    verify(exactly = 1) { slf4jLogger.debug("Tag: debug msg") }
    verify(exactly = 1) { slf4jLogger.error("Tag: error msg") }
    verify(exactly = 1) { slf4jLogger.error("Tag: error with throwable", errorThrowable) }
    verify(exactly = 1) { slf4jLogger.warn("Tag: warn msg") }
    verify(exactly = 1) { slf4jLogger.warn("Tag: warn with throwable", warningThrowable) }
    verify(exactly = 1) { slf4jLogger.trace("Tag: verbose msg") }
    verify(exactly = 1) { logcatWriter.info("Tag", "info msg") }
    verify(exactly = 1) { logcatWriter.debug("Tag", "debug msg") }
    verify(exactly = 1) { logcatWriter.error("Tag", "error msg", null) }
    verify(exactly = 1) { logcatWriter.error("Tag", "error with throwable", errorThrowable) }
    verify(exactly = 1) { logcatWriter.warning("Tag", "warn msg", null) }
    verify(exactly = 1) { logcatWriter.warning("Tag", "warn with throwable", warningThrowable) }
    verify(exactly = 1) { logcatWriter.verbose("Tag", "verbose msg") }
  }

  @Test
  fun `handles slf4j initialization failure gracefully without crashing subsequent logs`() {
    val factoryCalls = AtomicInteger(0)
    val failure = RuntimeException("storage unavailable")
    val directExecutor = Executor { runnable -> runnable.run() }

    val provider = LoggerProviderImpl(
      executor = directExecutor,
      loggerFactory = {
        factoryCalls.incrementAndGet()
        throw failure
      },
      logcatWriter = logcatWriter,
    )

    provider.info("Tag", "after failure")
    provider.error("Tag", "still works")

    assertEquals(1, factoryCalls.get())
    verify(exactly = 1) { logcatWriter.error("FileLogger", "Failed to initialize SLF4J logger", failure) }
    verify(exactly = 1) { logcatWriter.info("Tag", "after failure") }
    verify(exactly = 1) { logcatWriter.error("Tag", "still works", null) }
  }

  @Test
  fun `drops oldest logs safely without blocking when bounded queue overflows`() {
    val initStarted = CountDownLatch(1)
    val allowInitToFinish = CountDownLatch(1)
    val flushed = CountDownLatch(1)
    val executor = LoggerProviderImpl.createDefaultExecutor(maxQueueSize = 4)

    try {
      val provider = LoggerProviderImpl(
        executor = executor,
        loggerFactory = {
          initStarted.countDown()
          allowInitToFinish.await(5, TimeUnit.SECONDS)
          slf4jLogger
        },
        logcatWriter = logcatWriter,
      )

      assertTrue(initStarted.await(5, TimeUnit.SECONDS))

      repeat(10) { index ->
        provider.info("Burst", "msg-$index")
      }

      assertFalse(executor.isShutdown)

      allowInitToFinish.countDown()
      executor.execute { flushed.countDown() }
      assertTrue(flushed.await(5, TimeUnit.SECONDS))

      verify(exactly = 0) { slf4jLogger.info("Burst: msg-0") }
      verify(exactly = 1) { slf4jLogger.info("Burst: msg-9") }
    } finally {
      allowInitToFinish.countDown()
      executor.shutdownNow()
    }
  }
}
