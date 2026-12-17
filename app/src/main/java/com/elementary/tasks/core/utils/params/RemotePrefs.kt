package com.elementary.tasks.core.utils.params

import com.elementary.tasks.core.utils.params.remote.InternalMessageV1
import com.elementary.tasks.core.utils.params.remote.SaleMessageV2
import com.elementary.tasks.core.utils.params.remote.UpdateMessageV2
import com.github.naz013.common.PackageManagerWrapper
import com.github.naz013.platform.BuildInfo
import com.github.naz013.datecalc.DateTimeManager
import com.github.naz013.featureflags.FeatureFlag
import com.github.naz013.logging.Logger
import com.github.naz013.ui.common.locale.Language
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.google.gson.Gson
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.resume

class RemotePrefs internal constructor(
  private val prefs: Prefs,
  private val packageManagerWrapper: PackageManagerWrapper,
  private val dateTimeManager: DateTimeManager,
  private val language: Language,
  private val buildInfo: BuildInfo,
  private val configProvider: () -> FirebaseRemoteConfig?,
) {
  constructor(
    prefs: Prefs,
    packageManagerWrapper: PackageManagerWrapper,
    dateTimeManager: DateTimeManager,
    language: Language,
    buildInfo: BuildInfo,
  ) : this(
    prefs = prefs,
    packageManagerWrapper = packageManagerWrapper,
    dateTimeManager = dateTimeManager,
    language = language,
    buildInfo = buildInfo,
    configProvider = ::defaultConfigProvider,
  )

  private val config: FirebaseRemoteConfig? by lazy {
    configProvider()?.apply {
      val configSettings =
        FirebaseRemoteConfigSettings
          .Builder()
          .setMinimumFetchIntervalInSeconds(MINIMUM_FETCH_INTERVAL_SECONDS)
          .build()
      setConfigSettingsAsync(configSettings)
      setDefaultsAsync(DEFAULT_VALUES)
    }
  }

  private val mSaleObservers = CopyOnWriteArrayList<SaleObserver>()
  private val mUpdateObservers = CopyOnWriteArrayList<UpdateObserver>()
  private val mMessageObservers = CopyOnWriteArrayList<MessageObserver>()

  fun preLoad() {
    fetchConfig()
  }

  /**
   * Suspends until this session's remote-config fetch has activated (or [timeoutMillis] elapses,
   * e.g. offline) and [prefs] holds the resolved feature flag values - callers that gate their
   * first render on this (rather than firing-and-forgetting via [preLoad]) avoid a flicker where a
   * flag reads its local `defaultValue` on the very first frame and only flips to the remote value
   * once [preLoad]'s background fetch lands.
   */
  suspend fun awaitFeatureFlags(timeoutMillis: Long = FEATURE_FLAGS_FETCH_TIMEOUT_MS) {
    val fetchTask = config?.fetchAndActivate()
    if (fetchTask != null) {
      withTimeoutOrNull(timeoutMillis) {
        suspendCancellableCoroutine<Unit> { continuation ->
          fetchTask.addOnCompleteListener {
            if (continuation.isActive) {
              continuation.resume(Unit)
            }
          }
        }
      }
    }
    readFeatureFlags()
  }

  private fun fetchConfig() {
    val remoteConfig = config ?: return
    remoteConfig
      .fetchAndActivate()
      .addOnCompleteListener { task ->
        Logger.d(TAG, "fetchConfig: ${task.isSuccessful}, ${task.exception}")
        if (task.isSuccessful) {
          remoteConfig.fetchAndActivate()
        }
        readFeatureFlags()
        readUpdateMessage()
        readInternalMessage()
        if (!buildInfo.isPro) {
          readSaleMessage()
        }
      }.addOnFailureListener {
        it.printStackTrace()
      }
  }

  private fun readUpdateMessage() {
    val json = config?.getString(UPDATE_MESSAGE)

    val updateMessage =
      runCatching { Gson().fromJson(json, UpdateMessageV2::class.java) }.getOrNull()

    Logger.d(TAG, "readUpdateMessage: json=$json")
    Logger.d(TAG, "readUpdateMessage: message=$updateMessage")

    if (updateMessage != null) {
      val currentVersionCode = packageManagerWrapper.getVersionCode()
      if (updateMessage.versionCode > currentVersionCode) {
        notifyUpdateObservers(true, updateMessage.versionName)
      } else {
        notifyUpdateObservers(false, "")
      }
    } else {
      notifyUpdateObservers(false, "")
    }
  }

  private fun notifyUpdateObservers(
    hasUpdate: Boolean,
    version: String,
  ) {
    for (observer in mUpdateObservers) {
      observer.onUpdateChanged(hasUpdate, version)
    }
  }

  private fun readSaleMessage() {
    val json = config?.getString(PRO_SALE_MESSAGE)

    val saleMessageV2 = runCatching { Gson().fromJson(json, SaleMessageV2::class.java) }.getOrNull()

    Logger.d(TAG, "readSaleMessage: json=$json")
    Logger.d(TAG, "readSaleMessage: message=$saleMessageV2")

    if (saleMessageV2 != null) {
      prefs.saleMessage = json ?: ""
      checkSaleMessage(saleMessageV2)
    } else {
      val oldJson = prefs.saleMessage.takeIf { it.isNotEmpty() } ?: return
      runCatching {
        Gson().fromJson(oldJson, SaleMessageV2::class.java)?.also { checkSaleMessage(it) }
      }
    }
  }

  private fun checkSaleMessage(saleMessageV2: SaleMessageV2) {
    val now = dateTimeManager.getCurrentDateTime()
    val startDateTime = dateTimeManager.fromRfc3339ToLocal(saleMessageV2.startAt)
    val endDateTime = dateTimeManager.fromRfc3339ToLocal(saleMessageV2.endAt)

    Logger.d(TAG, "checkSaleMessage: now=$now")
    Logger.d(TAG, "checkSaleMessage: startDateTime=$startDateTime")
    Logger.d(TAG, "checkSaleMessage: endDateTime=$endDateTime")

    if (startDateTime != null && endDateTime != null) {
      if (now.isAfter(startDateTime) && now.isBefore(endDateTime)) {
        val userDateTime = dateTimeManager.getFullDateTime(endDateTime)
        notifySaleObservers(true, saleMessageV2.salePercentage, userDateTime)
      } else {
        notifySaleObservers(false, "", "")
      }
    } else {
      notifySaleObservers(false, "", "")
    }
  }

  private fun notifySaleObservers(
    hasSale: Boolean,
    discount: String,
    endDate: String,
  ) {
    for (observer in mSaleObservers) {
      observer.onSaleChanged(hasSale, discount, endDate)
    }
  }

  private fun readInternalMessage() {
    val json = config?.getString(INTERNAL_MESSAGE)

    val internalMessageV1 =
      runCatching { Gson().fromJson(json, InternalMessageV1::class.java) }.getOrNull()

    Logger.d(TAG, "readInternalMessage: json=$json")
    Logger.d(TAG, "readInternalMessage: message=$internalMessageV1")

    if (internalMessageV1 != null) {
      prefs.internalMessage = json ?: ""
      checkInternalMessage(internalMessageV1)
    } else {
      val oldJson = prefs.internalMessage.takeIf { it.isNotEmpty() } ?: return
      runCatching {
        Gson().fromJson(oldJson, InternalMessageV1::class.java)?.also { checkInternalMessage(it) }
      }
    }
  }

  private fun checkInternalMessage(internalMessageV1: InternalMessageV1) {
    val now = dateTimeManager.getCurrentDateTime()
    val startDateTime = dateTimeManager.fromRfc3339ToLocal(internalMessageV1.startAt)
    val endDateTime = dateTimeManager.fromRfc3339ToLocal(internalMessageV1.endAt)

    Logger.d(TAG, "checkInternalMessage: now=$now")
    Logger.d(TAG, "checkInternalMessage: startDateTime=$startDateTime")
    Logger.d(TAG, "checkInternalMessage: endDateTime=$endDateTime")

    if (startDateTime != null && endDateTime != null) {
      if (now.isAfter(startDateTime) && now.isBefore(endDateTime)) {
        notifyMessageObservers(true, getMessageText(internalMessageV1))
      } else {
        notifyMessageObservers(false, "")
      }
    } else {
      notifyMessageObservers(false, "")
    }
  }

  private fun getMessageText(internalMessageV1: InternalMessageV1): String =
    if (internalMessageV1.localized.isEmpty()) {
      internalMessageV1.message
    } else {
      val locale = language.getCurrentLocale().lowercase()
      internalMessageV1.localized
        .firstOrNull { it.lang.lowercase() == locale }
        ?.text
        ?: internalMessageV1.message
    }

  private fun notifyMessageObservers(
    showMessage: Boolean,
    message: String,
  ) {
    for (observer in mMessageObservers) {
      observer.onMessageChanged(showMessage, message)
    }
  }

  private fun readFeatureFlags() {
    FeatureFlag.entries
      .map {
        it to (readBool(it.key) ?: it.defaultValue)
      }.forEach {
        Logger.d(TAG, "Feature ${it.first} isEnabled=${it.second}")
        prefs.putBoolean(it.first.key, it.second)
      }
  }

  private fun readBool(key: String): Boolean? =
    config?.getBoolean(key).also {
      Logger.d(TAG, "Read bool key=$key, val=$it")
    }

  fun addUpdateObserver(observer: UpdateObserver) {
    if (!mUpdateObservers.contains(observer)) {
      mUpdateObservers.add(observer)
    }
    fetchConfig()
  }

  fun removeUpdateObserver(observer: UpdateObserver) {
    if (mUpdateObservers.contains(observer)) {
      mUpdateObservers.remove(observer)
    }
  }

  fun addSaleObserver(observer: SaleObserver) {
    if (!mSaleObservers.contains(observer)) {
      mSaleObservers.add(observer)
    }
    fetchConfig()
  }

  fun removeSaleObserver(observer: SaleObserver) {
    if (mSaleObservers.contains(observer)) {
      mSaleObservers.remove(observer)
    }
  }

  fun addMessageObserver(observer: MessageObserver) {
    if (!mMessageObservers.contains(observer)) {
      mMessageObservers.add(observer)
    }
    fetchConfig()
  }

  fun removeMessageObserver(observer: MessageObserver) {
    if (mMessageObservers.contains(observer)) {
      mMessageObservers.remove(observer)
    }
  }

  interface UpdateObserver {
    fun onUpdateChanged(
      hasUpdate: Boolean,
      version: String,
    )
  }

  interface SaleObserver {
    fun onSaleChanged(
      showDiscount: Boolean,
      discount: String,
      until: String,
    )
  }

  interface MessageObserver {
    fun onMessageChanged(
      showMessage: Boolean,
      message: String,
    )
  }

  companion object {
    private const val TAG = "RemotePrefs"

    private const val MINIMUM_FETCH_INTERVAL_SECONDS = 60L
    private const val FEATURE_FLAGS_FETCH_TIMEOUT_MS = 3000L

    private const val UPDATE_MESSAGE = "update_message_v2"
    private const val PRO_SALE_MESSAGE = "pro_sale_message_v2"
    private const val INTERNAL_MESSAGE = "internal_message_v1"

    // In-memory defaults avoid FirebaseRemoteConfig.setDefaultsAsync(@XmlRes) parsing XML
    // synchronously on the calling thread via Resources.getXml().
    internal val DEFAULT_VALUES: Map<String, Any> =
      mapOf(
        "sale_started" to false,
        "sale_save_value" to 50,
        "sale_until_time_utc" to "2017-12-31 10:30:00.000",
        "version_code" to 0,
        "version_name" to "5.0.0",
        "voice_help_urls" to "{}",
        "feature_dropbox" to true,
        "feature_google_drive" to true,
        "feature_google_tasks" to true,
        UPDATE_MESSAGE to """{ "versionCode": 0, "versionName": "0.0", "createdAt": "2023-05-15T06:18:56+0000" }""",
        PRO_SALE_MESSAGE to
          """{   "salePercentage": "0%",   "startAt": "2021-05-15T06:18:56+0000",   "endAt": "2021-05-19T06:18:56+0000" }""",
        INTERNAL_MESSAGE to
          """{   "message": "",   "startAt": "2021-05-15T06:18:56+0000",   "endAt": "2021-05-19T06:18:56+0000" }""",
        "allow_log_send" to false,
        "feature_builder_v1" to true,
        "feature_builder_v2" to true,
        "feature_geocoding" to true,
      )

    private fun defaultConfigProvider(): FirebaseRemoteConfig? =
      runCatching { FirebaseRemoteConfig.getInstance() }
        .onFailure { Logger.e(TAG, "Failed to get FirebaseRemoteConfig instance", it) }
        .getOrNull()
  }
}
