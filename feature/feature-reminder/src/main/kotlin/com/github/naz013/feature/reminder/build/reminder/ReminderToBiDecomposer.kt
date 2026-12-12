package com.github.naz013.feature.reminder.build.reminder

import com.github.naz013.feature.reminder.build.BuilderItem
import com.github.naz013.feature.reminder.build.bi.BiComparator
import com.github.naz013.feature.reminder.build.bi.BiFactory
import com.github.naz013.feature.reminder.build.bi.BiFilter
import com.github.naz013.feature.reminder.build.reminder.decompose.ActionDecomposer
import com.github.naz013.feature.reminder.build.reminder.decompose.ExtrasDecomposer
import com.github.naz013.feature.reminder.build.reminder.decompose.GroupDecomposer
import com.github.naz013.feature.reminder.build.reminder.decompose.NoteDecomposer
import com.github.naz013.feature.reminder.build.reminder.decompose.TimeZoneDecomposer
import com.github.naz013.feature.reminder.build.reminder.decompose.TypeDecomposer
import com.github.naz013.domain.reminder.BiType
import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.domain.reminder.v2.ReminderV2

internal class ReminderToBiDecomposer(
  private val biFactory: BiFactory,
  private val typeDecomposer: TypeDecomposer,
  private val actionDecomposer: ActionDecomposer,
  private val extrasDecomposer: ExtrasDecomposer,
  private val groupDecomposer: GroupDecomposer,
  private val biFilter: BiFilter,
  private val noteDecomposer: NoteDecomposer,
  private val timeZoneDecomposer: TimeZoneDecomposer,
) {
  suspend operator fun invoke(reminder: ReminderV2): List<BuilderItem<*>> {
    val items = mutableListOf<BuilderItem<*>>()

    items.addAll(extrasDecomposer(reminder))
    items.addAll(typeDecomposer(reminder))
    items.addAll(actionDecomposer(reminder))
    items.addAll(groupDecomposer(reminder))
    items.addAll(noteDecomposer(reminder))
    items.addAll(timeZoneDecomposer(reminder))

    val itemsMap = items.associateBy { it.biType }
    val builderScheme =
      reminder.builderScheme
        ?.sortedBy { it.position }
        ?.mapNotNull { scheme -> BiType.entries.getOrNull(scheme.type) }

    return if (builderScheme.isNullOrEmpty()) {
      items.filter { biFilter(it) }.sortedWith(BiComparator())
    } else {
      // A weekly interval can be set without its item being part of the saved layout (quick add),
      // and dropping it here would reset the interval on the next save.
      val unsavedInterval =
        BiType.REPEAT_INTERVAL.takeIf {
          reminder.recurrence is RecurrenceRule.Weekly && it in itemsMap && it !in builderScheme
        }
      (builderScheme + listOfNotNull(unsavedInterval))
        .map {
          if (itemsMap.containsKey(it)) {
            itemsMap[it] ?: biFactory.create(it)
          } else {
            biFactory.create(it)
          }
        }.filter { biFilter(it) }
    }
  }
}
