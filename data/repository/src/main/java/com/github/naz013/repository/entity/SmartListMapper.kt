package com.github.naz013.repository.entity

import androidx.annotation.Keep
import com.github.naz013.domain.reminder.v2.ReminderPriority
import com.github.naz013.domain.smartlist.SmartList
import com.github.naz013.domain.smartlist.SmartListCriteria
import com.github.naz013.domain.smartlist.SmartListDateWindow
import com.github.naz013.domain.smartlist.SmartListSortMode
import com.github.naz013.domain.smartlist.TagMatchMode
import com.github.naz013.domain.sync.SyncState
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

@Keep
internal data class SmartListCriteriaDto(
  @SerializedName("groupIds")
  val groupIds: List<String>? = null,
  @SerializedName("tagIds")
  val tagIds: List<String>? = null,
  @SerializedName("tagMatchMode")
  val tagMatchMode: String? = null,
  @SerializedName("minPriority")
  val minPriority: String? = null,
  @SerializedName("maxPriority")
  val maxPriority: String? = null,
  @SerializedName("dateWindow")
  val dateWindow: String? = null,
  @SerializedName("hasLocation")
  val hasLocation: Boolean? = null,
  @SerializedName("hasChecklist")
  val hasChecklist: Boolean? = null,
  @SerializedName("snoozedAtLeast")
  val snoozedAtLeast: Int? = null
)

internal fun SmartList.toEntity(): SmartListEntity = SmartListEntity(
  id = id,
  name = name,
  icon = icon,
  color = color,
  sortOrder = sortOrder,
  pinned = pinned,
  sortMode = sortMode.name,
  criteria = criteria.toJsonString(),
  version = version,
  syncState = syncState.name
)

internal fun SmartListEntity.toDomain(): SmartList = SmartList(
  id = id,
  name = name,
  icon = icon,
  color = color,
  sortOrder = sortOrder,
  pinned = pinned,
  sortMode = runCatching { SmartListSortMode.valueOf(sortMode) }.getOrDefault(SmartListSortMode.DATE),
  criteria = criteria.toSmartListCriteria(),
  version = version,
  syncState = SyncState.valueOf(syncState)
)

internal fun SmartListCriteria.toJsonString(): String = Gson().toJson(
  SmartListCriteriaDto(
    groupIds = groupIds,
    tagIds = tagIds,
    tagMatchMode = tagMatchMode.name,
    minPriority = minPriority?.name,
    maxPriority = maxPriority?.name,
    dateWindow = dateWindow.name,
    hasLocation = hasLocation,
    hasChecklist = hasChecklist,
    snoozedAtLeast = snoozedAtLeast
  )
)

internal fun String.toSmartListCriteria(): SmartListCriteria {
  val dto = runCatching { Gson().fromJson(this, SmartListCriteriaDto::class.java) }.getOrNull()
    ?: return SmartListCriteria()
  return SmartListCriteria(
    groupIds = dto.groupIds ?: emptyList(),
    tagIds = dto.tagIds ?: emptyList(),
    tagMatchMode = dto.tagMatchMode.toEnumOrDefault(TagMatchMode.ANY),
    minPriority = dto.minPriority?.let { runCatching { ReminderPriority.valueOf(it) }.getOrNull() },
    maxPriority = dto.maxPriority?.let { runCatching { ReminderPriority.valueOf(it) }.getOrNull() },
    dateWindow = dto.dateWindow.toEnumOrDefault(SmartListDateWindow.ANY),
    hasLocation = dto.hasLocation,
    hasChecklist = dto.hasChecklist,
    snoozedAtLeast = dto.snoozedAtLeast
  )
}

private inline fun <reified T : Enum<T>> String?.toEnumOrDefault(default: T): T {
  return this?.let { name -> runCatching { enumValueOf<T>(name) }.getOrNull() } ?: default
}
