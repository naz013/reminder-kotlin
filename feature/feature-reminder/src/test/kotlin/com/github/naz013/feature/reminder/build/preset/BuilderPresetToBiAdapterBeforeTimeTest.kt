package com.github.naz013.feature.reminder.build.preset

import com.github.naz013.domain.PresetBuilderScheme
import com.github.naz013.domain.PresetType
import com.github.naz013.domain.RecurPreset
import com.github.naz013.domain.reminder.BiType
import com.github.naz013.feature.reminder.build.BeforeTimeBuilderItem
import com.github.naz013.feature.reminder.build.BuilderItem
import com.github.naz013.feature.reminder.build.bi.BiFactory
import com.github.naz013.feature.reminder.build.formatter.datetime.AlertOffsetsFormatter
import com.github.naz013.feature.reminder.build.reminder.BiTypeToBiValue
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.threeten.bp.LocalDateTime

class BuilderPresetToBiAdapterBeforeTimeTest {
  private val tenMinutes = 600_000L
  private val thirtyMinutes = 1_800_000L
  private val oneHour = 3_600_000L

  @Test
  fun `restores a preset with two comma separated pre-event alerts`() = runBlocking {
    val alerts = restoredAlerts(value = "$tenMinutes,$thirtyMinutes", maxAlerts = 2)

    assertEquals(listOf(tenMinutes, thirtyMinutes), alerts)
  }

  @Test
  fun `restores a legacy preset with a single pre-event alert`() = runBlocking {
    val alerts = restoredAlerts(value = "$tenMinutes", maxAlerts = 2)

    assertEquals(listOf(tenMinutes), alerts)
  }

  @Test
  fun `restores a preset with at time alongside another alert`() = runBlocking {
    val alerts = restoredAlerts(value = "0,$tenMinutes", maxAlerts = 2)

    assertEquals(listOf(0L, tenMinutes), alerts)
  }

  @Test
  fun `trims a free preset with more alerts than the two allowed`() = runBlocking {
    val alerts = restoredAlerts(value = "$oneHour,$tenMinutes,$thirtyMinutes", maxAlerts = 2)

    assertEquals(listOf(tenMinutes, thirtyMinutes), alerts)
  }

  @Test
  fun `trims a pro preset to the five alerts allowed`() = runBlocking {
    val six = listOf(0L, tenMinutes, thirtyMinutes, oneHour, 86_400_000L, 172_800_000L)

    val alerts = restoredAlerts(value = six.joinToString(","), maxAlerts = 5)

    assertEquals(six.take(5), alerts)
  }

  private suspend fun restoredAlerts(value: String, maxAlerts: Int): List<Long>? {
    val items = adapter(maxAlerts).invoke(preset(value))
    return items.filterIsInstance<BeforeTimeBuilderItem>().single().modifier.getValue()
  }

  private fun adapter(maxAlerts: Int): BuilderPresetToBiAdapter {
    val biFactory = mockk<BiFactory>()
    coEvery {
      biFactory.createWithValue<Any?, BuilderItem<Any?>>(any(), any(), any())
    } answers {
      val type = firstArg<BiType>()
      if (type == BiType.BEFORE_TIME) beforeTimeItem(secondArg(), maxAlerts) else null
    }
    return BuilderPresetToBiAdapter(biFactory, BiTypeToBiValue())
  }

  private fun beforeTimeItem(value: Any?, maxAlerts: Int): BuilderItem<Any?> {
    val item = BeforeTimeBuilderItem(
      title = "",
      description = null,
      alertOffsetsFormatter = mockk<AlertOffsetsFormatter>(relaxed = true),
      maxAlerts = maxAlerts,
    )
    item.modifier.update(value as List<Long>?)
    @Suppress("UNCHECKED_CAST")
    return item as BuilderItem<Any?>
  }

  private fun preset(value: String) =
    RecurPreset(
      id = "preset",
      recurObject = "",
      name = "Preset",
      type = PresetType.BUILDER,
      createdAt = LocalDateTime.of(2026, 1, 5, 9, 0),
      builderScheme = listOf(PresetBuilderScheme(type = BiType.BEFORE_TIME, position = 0, value = value)),
      useCount = 0,
      description = null,
      recurItemsToAdd = null,
    )
}
