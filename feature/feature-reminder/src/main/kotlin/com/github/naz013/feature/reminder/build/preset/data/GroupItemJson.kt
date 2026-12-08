package com.github.naz013.feature.reminder.build.preset.data

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

@Keep
internal data class GroupItemJson(
  @SerializedName("id")
  val id: String? = null,
  @SerializedName("title")
  val title: String? = null,
  @SerializedName("color")
  val color: Int = 0,
  @SerializedName("colorPosition")
  val colorPosition: Int = 0,
  @SerializedName("contrastColor")
  val contrastColor: Int = 0,
  @SerializedName("isDefaultGroup")
  val isDefaultGroup: Boolean = false,
  @SerializedName("canDelete")
  val canDelete: Boolean = false,
  @SerializedName("canSetAsDefault")
  val canSetAsDefault: Boolean = false,
  @SerializedName("reminderCountText")
  val reminderCountText: String? = null,
)
