package com.github.naz013.files.model

import com.google.gson.annotations.SerializedName

data class SmartListJson(
  @SerializedName("schemaVersion")
  val schemaVersion: String = "v1.0",
  @SerializedName("id")
  val id: String = "",
  @SerializedName("name")
  val name: String = "",
  @SerializedName("icon")
  val icon: String = "",
  @SerializedName("color")
  val color: Int = 0,
  @SerializedName("sortOrder")
  val sortOrder: Int = 0,
  @SerializedName("pinned")
  val pinned: Boolean = false,
  @SerializedName("sortMode")
  val sortMode: String = "DATE",
  @SerializedName("criteria")
  val criteria: SmartListCriteriaJson = SmartListCriteriaJson(),
  @SerializedName("versionId")
  val version: Long = 0L
)

data class SmartListCriteriaJson(
  @SerializedName("groupIds")
  val groupIds: List<String> = emptyList(),
  @SerializedName("tagIds")
  val tagIds: List<String> = emptyList(),
  @SerializedName("tagMatchMode")
  val tagMatchMode: String = "ANY",
  @SerializedName("minPriority")
  val minPriority: String? = null,
  @SerializedName("maxPriority")
  val maxPriority: String? = null,
  @SerializedName("dateWindow")
  val dateWindow: String = "ANY",
  @SerializedName("hasLocation")
  val hasLocation: Boolean? = null,
  @SerializedName("hasChecklist")
  val hasChecklist: Boolean? = null,
  @SerializedName("snoozedAtLeast")
  val snoozedAtLeast: Int? = null
)
