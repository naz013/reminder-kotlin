plugins {
  id("reminder.android.library.compose")
  alias(libs.plugins.kotlin.serialization)
}

android {
  namespace = "com.github.naz013.feature.home"
}

dependencies {
  implementation(project(":core:domain"))
  implementation(project(":core:logging-api"))
  implementation(project(":core:analytics"))
  implementation(project(":core:feature-common"))
  implementation(project(":core:platform-common"))
  implementation(project(":core:platform-api"))
  implementation(project(":core:date-calculations"))
  implementation(project(":core:feature-flags-api"))
  implementation(project(":data:repository-api"))
  implementation(project(":data:legal-api"))
  implementation(project(":data:cloud-api"))
  implementation(project(":logic:logic-reminder"))
  implementation(project(":logic:logic-workflow"))
  implementation(project(":logic:logic-routine"))
  implementation(project(":logic:logic-tag"))
  implementation(project(":ui:ui-common"))
  implementation(project(":ui:ui-reminder"))
  implementation(project(":ui:ui-tag"))
  implementation(project(":ui:ui-notification-settings"))

  implementation(libs.koin.android)
  implementation(libs.koin.android.ext)
  implementation(libs.koin.androidx.compose)
  implementation(libs.koin.compose.navigation3)

  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.navigation3.ui)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
  implementation(libs.kotlinx.serialization.core)
  implementation(libs.threetenbp)
  implementation(libs.compose.material3.adaptive.navigation3)

  implementation(platform(libs.compose.bom))
  implementation(libs.compose.material3)
  implementation(libs.compose.material.iconsext)
  implementation(libs.compose.foundation.foundation)
  implementation(libs.compose.ui.ui)
  implementation(libs.compose.ui.tooling.preview)
  debugImplementation(libs.compose.ui.tooling)

  testImplementation(project(":core:testing"))
  testImplementation(libs.junit)
  testImplementation(libs.mockk)
  testImplementation(libs.kotlinx.coroutines.test)
}
