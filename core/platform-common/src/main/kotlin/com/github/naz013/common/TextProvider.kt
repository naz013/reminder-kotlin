package com.github.naz013.common

import android.content.Context
import androidx.annotation.ArrayRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.util.Locale

class TextProvider(initContext: Context) {

  private var context: Context = initContext

  val locale: Locale
    get() = context.resources.configuration.locales[0]

  fun updateContext(newContext: Context) {
    if (
      newContext.resources.configuration.locale.language !=
      context.resources.configuration.locale.language
    ) {
      this.context = newContext
    }
  }

  fun getString(@StringRes id: Int): String {
    return context.getString(id)
  }

  fun getText(@StringRes id: Int): String {
    return getString(id)
  }

  fun getString(@StringRes id: Int, vararg args: Any): String {
    return context.getString(id, *args)
  }

  fun getText(@StringRes id: Int, vararg args: Any): String {
    return getString(id, *args)
  }

  fun getQuantityString(@PluralsRes id: Int, quantity: Int): String {
    return context.resources.getQuantityString(id, quantity, quantity)
  }

  fun getStringArray(@ArrayRes id: Int): Array<String> {
    return context.resources.getStringArray(id)
  }

  fun getAppName(): String {
    val packageManager = context.packageManager
    val applicationInfo = context.applicationInfo
    return packageManager.getApplicationLabel(applicationInfo).toString()
  }
}
