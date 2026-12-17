package com.elementary.tasks

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.elementary.tasks.ads.AdBanner
import com.github.naz013.feature.common.coroutine.DispatcherProvider
import com.github.naz013.logging.Logger
import com.github.naz013.platform.SystemInfo
import com.google.android.libraries.ads.mobile.sdk.MobileAds
import com.google.android.libraries.ads.mobile.sdk.initialization.InitializationConfig
import com.google.android.ump.ConsentForm
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AdsProvider {
  private var consentInformation: ConsentInformation? = null
  private var consentForm: ConsentForm? = null
  private var pendingBannerJob: Job? = null

  fun showConsentMessage(activity: Activity) {
    val params = ConsentRequestParameters
        .Builder()
        .setTagForUnderAgeOfConsent(false)
        .build()

    UserMessagingPlatform
      .getConsentInformation(activity)
      .also {
        consentInformation = it
      }.let {
        it.requestConsentInfoUpdate(
          activity,
          params,
          {
            if (it.isConsentFormAvailable) {
              loadForm(activity)
            }
          },
          { formError ->
            Logger.e(TAG, "Consent info update failed: ${formError.message}")
          },
        )
      }
  }

  private fun loadForm(activity: Activity) {
    UserMessagingPlatform.loadConsentForm(
      activity,
      { consentForm ->
        this.consentForm = consentForm
        if (consentInformation?.consentStatus == ConsentInformation.ConsentStatus.REQUIRED) {
          consentForm.show(activity) { formError ->
            loadForm(activity)
          }
        }
      },
      { formError ->
        Logger.e(TAG, "Consent form load failed: ${formError.message}")
      },
    )
  }

  fun showBanner(
    viewGroup: ViewGroup,
    adBanner: AdBanner,
    failListener: (() -> Unit)? = null,
  ) {
    pendingBannerJob?.cancel()
    pendingBannerJob = null

    if (wasError.get()) {
      failListener?.invoke()
      return
    }

    if (initialized.get()) {
      bannerFactory(viewGroup, adBanner.bannerId, failListener)
      return
    }

    if (!initStarted.get()) {
      failListener?.invoke()
      return
    }

    val viewGroupRef = WeakReference(viewGroup)
    var detachListener: View.OnAttachStateChangeListener? = null
    val job =
      mainScope.launch {
        try {
          val ready = initDeferred.await()
          val target = viewGroupRef.get() ?: return@launch
          if (ready) {
            bannerFactory(target, adBanner.bannerId, failListener)
          } else {
            failListener?.invoke()
          }
        } finally {
          detachListener?.let { listener ->
            viewGroupRef.get()?.removeOnAttachStateChangeListener(listener)
          }
        }
      }
    pendingBannerJob = job

    if (job.isActive) {
      val listener =
        object : View.OnAttachStateChangeListener {
          override fun onViewAttachedToWindow(v: View) = Unit

          override fun onViewDetachedFromWindow(v: View) {
            job.cancel()
            v.removeOnAttachStateChangeListener(this)
          }
        }
      detachListener = listener
      viewGroup.addOnAttachStateChangeListener(listener)
    }
  }

  private val AdBanner.bannerId: String
    get() {
      return when (this) {
        AdBanner.ReminderPreview -> "ca-app-pub-5133908997831400/5532170457"
        AdBanner.Birthday -> "ca-app-pub-5133908997831400/1262280397"
        AdBanner.NotePreview -> "ca-app-pub-5133908997831400/9399263275"
        AdBanner.GoogleTask -> "ca-app-pub-5133908997831400/5192898494"
        AdBanner.Group -> "ca-app-pub-5133908997831400/5460018266"
        AdBanner.GoogleTaskList -> "ca-app-pub-5133908997831400/6866147439"
        AdBanner.Tag -> "ca-app-pub-5133908997831400/1613820753"
        AdBanner.Place -> "ca-app-pub-5133908997831400/1110689651"
        AdBanner.PinLogin -> "ca-app-pub-5133908997831400/3859996131"
        AdBanner.ActionScreen -> "ca-app-pub-5133908997831400/8797607986"
        AdBanner.Routine -> "ca-app-pub-5133908997831400/8541500221"
        AdBanner.Habit -> "ca-app-pub-5133908997831400/1574075079"
        AdBanner.Workflow -> "ca-app-pub-5133908997831400/4232028007"
      }
    }

  companion object {
    private const val TAG = "AdsProvider"
    private const val APP_ID = "ca-app-pub-5133908997831400~9675541050"

    private val initStarted = AtomicBoolean(false)
    private val initialized = AtomicBoolean(false)
    private val wasError = AtomicBoolean(false)

    @Volatile
    private var initDeferred = CompletableDeferred<Boolean>()

    @Volatile
    private var mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val defaultSdkInitializer: (Context, () -> Unit) -> Unit = { context, onComplete ->
      val initConfig = InitializationConfig.Builder(APP_ID).build()
      MobileAds.initialize(context, initConfig) {
        onComplete()
      }
    }

    private val defaultBannerFactory: (ViewGroup, String, (() -> Unit)?) -> Unit =
      { viewGroup, bannerId, failListener ->
        RotatingBannerAdsProvider(
          bannerId = bannerId,
          viewGroup = viewGroup,
          onAdsFailureCallback =
            object : OnAdsFailureCallback {
              override fun onAdsFailure() {
                failListener?.invoke()
              }
            },
        )
      }

    internal var sdkInitializer: (Context, () -> Unit) -> Unit = defaultSdkInitializer
    internal var bannerFactory: (ViewGroup, String, (() -> Unit)?) -> Unit = defaultBannerFactory

    fun hasAds(): Boolean = !wasError.get()

    suspend fun awaitInitialized(): Boolean {
      if (initialized.get()) return true
      if (wasError.get() || !initStarted.get()) return false
      return initDeferred.await()
    }

    // MobileAds Next-Gen SDK initialization touches WebView ProfileStore and disk; run off main thread.
    fun init(
      context: Context,
      systemInfo: SystemInfo,
      dispatcherProvider: DispatcherProvider,
    ) {
      if (!initStarted.compareAndSet(false, true)) return

      val appContext = context.applicationContext ?: context
      val deferred = initDeferred
      mainScope = CoroutineScope(SupervisorJob() + dispatcherProvider.main())

      CoroutineScope(SupervisorJob() + dispatcherProvider.io()).launch {
        val hasPlayServices = runCatching { systemInfo.googlePlayServicesAvailable }.getOrDefault(false)
        if (!hasPlayServices) {
          wasError.set(true)
          deferred.complete(false)
          return@launch
        }
        runCatching {
          sdkInitializer(appContext) {
            Logger.i(TAG, "Ads provider initialized")
            initialized.set(true)
            deferred.complete(true)
          }
        }.onFailure { error ->
          Logger.e(TAG, "Failed to initialize ads provider", error)
          wasError.set(true)
          deferred.complete(false)
        }
      }
    }

    internal fun resetForTest() {
      initStarted.set(false)
      initialized.set(false)
      wasError.set(false)
      initDeferred = CompletableDeferred()
      mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
      sdkInitializer = defaultSdkInitializer
      bannerFactory = defaultBannerFactory
    }
  }
}
