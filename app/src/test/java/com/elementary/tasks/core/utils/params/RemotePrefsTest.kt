package com.elementary.tasks.core.utils.params

import com.elementary.tasks.BaseTest
import com.github.naz013.common.PackageManagerWrapper
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.featureflags.FeatureFlag
import com.github.naz013.platform.BuildInfo
import com.github.naz013.ui.common.locale.Language
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RemotePrefsTest : BaseTest() {
  private val prefs = mockk<Prefs>(relaxed = true)
  private val packageManagerWrapper = mockk<PackageManagerWrapper>(relaxed = true)
  private val dateTimeManager = mockk<DateTimeManager>(relaxed = true)
  private val language = mockk<Language>(relaxed = true)
  private val buildInfo = mockk<BuildInfo>(relaxed = true)
  private val firebaseRemoteConfig = mockk<FirebaseRemoteConfig>(relaxed = true)

  private var configProviderInvocations = 0

  @Before
  override fun setUp() {
    super.setUp()
    configProviderInvocations = 0
  }

  private fun createRemotePrefs(config: FirebaseRemoteConfig? = firebaseRemoteConfig): RemotePrefs =
    RemotePrefs(
      prefs = prefs,
      packageManagerWrapper = packageManagerWrapper,
      dateTimeManager = dateTimeManager,
      language = language,
      buildInfo = buildInfo,
      configProvider = {
        configProviderInvocations++
        config
      },
    )

  @Test
  fun `does not initialize FirebaseRemoteConfig in constructor`() {
    // Act
    createRemotePrefs()

    // Assert
    assertEquals(0, configProviderInvocations)
    verify(exactly = 0) { firebaseRemoteConfig.setConfigSettingsAsync(any()) }
    verify(exactly = 0) { firebaseRemoteConfig.setDefaultsAsync(any<Map<String, Any>>()) }
    verify(exactly = 0) { firebaseRemoteConfig.setDefaultsAsync(any<Int>()) }
  }

  @Test
  fun `preLoad lazily configures FirebaseRemoteConfig with in-memory defaults once`() {
    // Arrange
    val fetchTask = mockk<Task<Boolean>>(relaxed = true)
    every { firebaseRemoteConfig.fetchAndActivate() } returns fetchTask
    val settingsSlot = slot<FirebaseRemoteConfigSettings>()
    every { firebaseRemoteConfig.setConfigSettingsAsync(capture(settingsSlot)) } returns mockk(relaxed = true)
    val remotePrefs = createRemotePrefs()

    // Act
    remotePrefs.preLoad()
    remotePrefs.preLoad()

    // Assert
    assertEquals(1, configProviderInvocations)
    assertEquals(60L, settingsSlot.captured.minimumFetchIntervalInSeconds)
    verify(exactly = 1) { firebaseRemoteConfig.setConfigSettingsAsync(any()) }
    verify(exactly = 1) { firebaseRemoteConfig.setDefaultsAsync(RemotePrefs.DEFAULT_VALUES) }
    verify(exactly = 0) { firebaseRemoteConfig.setDefaultsAsync(any<Int>()) }
    verify(exactly = 2) { firebaseRemoteConfig.fetchAndActivate() }
  }

  @Test
  fun `awaitFeatureFlags persists remote flag values after fetch completes`() =
    runTest {
      // Arrange
      val fetchTask = mockk<Task<Boolean>>(relaxed = true)
      every { fetchTask.addOnCompleteListener(any<OnCompleteListener<Boolean>>()) } answers {
        firstArg<OnCompleteListener<Boolean>>().onComplete(fetchTask)
        fetchTask
      }
      every { firebaseRemoteConfig.fetchAndActivate() } returns fetchTask
      every { firebaseRemoteConfig.getBoolean(any()) } answers {
        firstArg<String>() == FeatureFlag.WORKFLOW_ENABLED.key
      }
      val remotePrefs = createRemotePrefs()

      // Act
      remotePrefs.awaitFeatureFlags()

      // Assert
      verify { prefs.putBoolean(FeatureFlag.WORKFLOW_ENABLED.key, true) }
      verify { prefs.putBoolean(FeatureFlag.DROPBOX.key, false) }
    }

  @Test
  fun `awaitFeatureFlags writes default values when FirebaseRemoteConfig is unavailable`() =
    runTest {
      // Arrange
      val remotePrefs = createRemotePrefs(config = null)

      // Act
      remotePrefs.awaitFeatureFlags()

      // Assert
      FeatureFlag.entries.forEach { flag ->
        verify { prefs.putBoolean(flag.key, flag.defaultValue) }
      }
    }

  @Test
  fun `awaitFeatureFlags completes after timeout and still persists flags`() =
    runTest {
      // Arrange
      val neverCompletingTask = mockk<Task<Boolean>>(relaxed = true)
      every { firebaseRemoteConfig.fetchAndActivate() } returns neverCompletingTask
      every { firebaseRemoteConfig.getBoolean(any()) } returns true
      val remotePrefs = createRemotePrefs()

      // Act
      remotePrefs.awaitFeatureFlags(timeoutMillis = 50L)

      // Assert
      FeatureFlag.entries.forEach { flag ->
        verify { prefs.putBoolean(flag.key, true) }
      }
    }

  @Test
  fun `default values map matches expected remote config defaults`() {
    // Act
    val defaults = RemotePrefs.DEFAULT_VALUES

    // Assert
    assertEquals(16, defaults.size)
    assertFalse(defaults["sale_started"] as Boolean)
    assertEquals(50, defaults["sale_save_value"])
    assertEquals("2017-12-31 10:30:00.000", defaults["sale_until_time_utc"])
    assertEquals(0, defaults["version_code"])
    assertEquals("5.0.0", defaults["version_name"])
    assertEquals("{}", defaults["voice_help_urls"])
    assertTrue(defaults["feature_dropbox"] as Boolean)
    assertTrue(defaults["feature_google_drive"] as Boolean)
    assertTrue(defaults["feature_google_tasks"] as Boolean)
    assertFalse(defaults["allow_log_send"] as Boolean)
    assertTrue(defaults["feature_builder_v1"] as Boolean)
    assertTrue(defaults["feature_builder_v2"] as Boolean)
    assertTrue(defaults["feature_geocoding"] as Boolean)
    assertTrue((defaults["update_message_v2"] as String).contains("\"versionCode\": 0"))
    assertTrue((defaults["pro_sale_message_v2"] as String).contains("\"salePercentage\": \"0%\""))
    assertTrue((defaults["internal_message_v1"] as String).contains("\"message\": \"\""))
  }
}
