plugins {
  id("reminder.android.library")
}

android {
  namespace = "com.github.naz013.logging"
}

configurations.testImplementation {
  exclude(module = "logback-android")
}

dependencies {
  implementation(project(":core:logging-api"))
  implementation(libs.slf4j.api)
  implementation(libs.logback.android)

  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.crashlytics)

  testImplementation(libs.junit)
  testImplementation(libs.mockk)
  testImplementation(libs.logback.classic)
}
