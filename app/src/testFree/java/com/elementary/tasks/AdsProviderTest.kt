package com.elementary.tasks

import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.elementary.tasks.ads.AdBanner
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.platform.SystemInfo
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AdsProviderTest : BaseTest() {
  private val appContext = mockk<Context>(relaxed = true)
  private val context = mockk<Context>(relaxed = true)
  private val systemInfo = mockk<SystemInfo>(relaxed = true)

  @Before
  override fun setUp() {
    super.setUp()
    AdsProvider.resetForTest()
    every { context.applicationContext } returns appContext
    every { systemInfo.googlePlayServicesAvailable } returns true
  }

  @After
  override fun tearDown() {
    AdsProvider.resetForTest()
    super.tearDown()
  }

  private fun testDispatchers(
    io: TestDispatcher,
    main: TestDispatcher = io,
  ): DispatcherProvider =
    mockk {
      every { default() } returns io
      every { io() } returns io
      every { main() } returns main
    }

  @Test
  fun `init dispatches sdk initialization off the caller thread using application context`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      var capturedContext: Context? = null
      var initInvocations = 0
      AdsProvider.sdkInitializer = { ctx, onComplete ->
        initInvocations++
        capturedContext = ctx
        onComplete()
      }

      // Act
      AdsProvider.init(context, systemInfo, testDispatchers(ioDispatcher))

      // Assert — nothing ran synchronously on the caller thread
      assertEquals(0, initInvocations)

      // Act — advance IO dispatcher
      testScheduler.advanceUntilIdle()

      // Assert
      assertEquals(1, initInvocations)
      assertEquals(appContext, capturedContext)
      assertTrue(AdsProvider.hasAds())
      assertTrue(AdsProvider.awaitInitialized())
    }

  @Test
  fun `init is idempotent when called multiple times`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      var initInvocations = 0
      AdsProvider.sdkInitializer = { _, onComplete ->
        initInvocations++
        onComplete()
      }
      val dispatchers = testDispatchers(ioDispatcher)

      // Act
      AdsProvider.init(context, systemInfo, dispatchers)
      AdsProvider.init(context, systemInfo, dispatchers)
      testScheduler.advanceUntilIdle()

      // Assert
      assertEquals(1, initInvocations)
    }

  @Test
  fun `init marks ads unavailable when google play services are missing`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      every { systemInfo.googlePlayServicesAvailable } returns false
      var initInvocations = 0
      AdsProvider.sdkInitializer = { _, onComplete ->
        initInvocations++
        onComplete()
      }

      // Act
      AdsProvider.init(context, systemInfo, testDispatchers(ioDispatcher))
      testScheduler.advanceUntilIdle()

      // Assert
      assertEquals(0, initInvocations)
      assertFalse(AdsProvider.hasAds())
      assertFalse(AdsProvider.awaitInitialized())
      // Constructing a new AdsProvider must not clear the unavailable state
      AdsProvider().also { assertFalse(AdsProvider.hasAds()) }
    }

  @Test
  fun `init marks ads unavailable when sdk initializer throws`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      AdsProvider.sdkInitializer = { _, _ -> throw IllegalStateException("WebView missing") }

      // Act
      AdsProvider.init(context, systemInfo, testDispatchers(ioDispatcher))
      testScheduler.advanceUntilIdle()

      // Assert
      assertFalse(AdsProvider.hasAds())
      assertFalse(AdsProvider.awaitInitialized())
    }

  @Test
  fun `showBanner defers loading until initialization completes`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      val mainDispatcher = StandardTestDispatcher(testScheduler)
      var completeSdkInit: (() -> Unit)? = null
      AdsProvider.sdkInitializer = { _, onComplete -> completeSdkInit = onComplete }

      var bannerLoadedId: String? = null
      AdsProvider.bannerFactory = { _, bannerId, _ -> bannerLoadedId = bannerId }

      val viewGroup = mockk<ViewGroup>(relaxed = true)
      val provider = AdsProvider()

      // Act — start init (still pending) and request a banner
      AdsProvider.init(context, systemInfo, testDispatchers(ioDispatcher, mainDispatcher))
      testScheduler.runCurrent()
      provider.showBanner(viewGroup, AdBanner.ReminderPreview)
      testScheduler.runCurrent()

      // Assert — banner not created before SDK init callback fires
      assertEquals(null, bannerLoadedId)

      // Act — SDK init completes
      completeSdkInit?.invoke()
      testScheduler.advanceUntilIdle()

      // Assert — deferred banner loads now
      assertEquals("ca-app-pub-5133908997831400/5532170457", bannerLoadedId)
    }

  @Test
  fun `showBanner invokes failListener when pending initialization fails`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      val mainDispatcher = StandardTestDispatcher(testScheduler)
      every { systemInfo.googlePlayServicesAvailable } returns false

      var bannerCalls = 0
      AdsProvider.bannerFactory = { _, _, _ -> bannerCalls++ }
      var failCalls = 0
      val viewGroup = mockk<ViewGroup>(relaxed = true)
      val provider = AdsProvider()

      // Act
      AdsProvider.init(context, systemInfo, testDispatchers(ioDispatcher, mainDispatcher))
      provider.showBanner(viewGroup, AdBanner.NotePreview) { failCalls++ }
      testScheduler.advanceUntilIdle()

      // Assert
      assertEquals(0, bannerCalls)
      assertEquals(1, failCalls)
    }

  @Test
  fun `showBanner cancels deferred load when view detaches before initialization completes`() =
    runTest {
      // Arrange
      val ioDispatcher = StandardTestDispatcher(testScheduler)
      val mainDispatcher = StandardTestDispatcher(testScheduler)
      var completeSdkInit: (() -> Unit)? = null
      AdsProvider.sdkInitializer = { _, onComplete -> completeSdkInit = onComplete }

      var bannerCalls = 0
      AdsProvider.bannerFactory = { _, _, _ -> bannerCalls++ }

      val listenerSlot = slot<View.OnAttachStateChangeListener>()
      val viewGroup = mockk<ViewGroup>(relaxed = true)
      every { viewGroup.addOnAttachStateChangeListener(capture(listenerSlot)) } returns Unit
      val provider = AdsProvider()

      // Act
      AdsProvider.init(context, systemInfo, testDispatchers(ioDispatcher, mainDispatcher))
      testScheduler.runCurrent()
      provider.showBanner(viewGroup, AdBanner.Birthday)
      testScheduler.runCurrent()

      listenerSlot.captured.onViewDetachedFromWindow(viewGroup)
      completeSdkInit?.invoke()
      testScheduler.advanceUntilIdle()

      // Assert
      assertEquals(0, bannerCalls)
    }

  @Test
  fun `showBanner invokes failListener immediately when init was never started`() =
    runTest {
      // Arrange
      var bannerCalls = 0
      AdsProvider.bannerFactory = { _, _, _ -> bannerCalls++ }
      var failCalls = 0
      val viewGroup = mockk<ViewGroup>(relaxed = true)

      // Act
      AdsProvider().showBanner(viewGroup, AdBanner.Tag) { failCalls++ }

      // Assert
      assertEquals(0, bannerCalls)
      assertEquals(1, failCalls)
      assertFalse(AdsProvider.awaitInitialized())
    }
}
