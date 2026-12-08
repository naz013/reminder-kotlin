package com.github.naz013.feature.reminder.build.reminder

import com.github.naz013.domain.reminder.BiType
import com.github.naz013.feature.reminder.build.preset.primitive.PrimitiveProtocol
import com.github.naz013.ui.group.UiGroupList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BiTypeToBiValueTest {

  private val parser = BiTypeToBiValue()
  private val protocol = PrimitiveProtocol()

  @Test
  fun `round trips UiGroupList through PrimitiveProtocol and BiTypeToBiValue`() {
    val group = UiGroupList(
      id = "group-1",
      title = "Work",
      color = 0xFF0000,
      colorPosition = 2,
      contrastColor = 0xFFFFFF,
      isDefaultGroup = true,
      canDelete = false,
      canSetAsDefault = false,
      reminderCountText = "3",
    )

    val serialized = protocol.asString(group)
    val parsed = parser<UiGroupList>(BiType.GROUP, serialized)

    assertEquals(group, parsed)
  }

  @Test
  fun `returns null for legacy or obfuscated GROUP json missing title`() {
    val parsed = parser<UiGroupList>(BiType.GROUP, """{"a":"group-1","b":"Work"}""")

    assertNull(parsed)
  }

  @Test
  fun `returns null for malformed json in GROUP preset value`() {
    val parsed = parser<UiGroupList>(BiType.GROUP, "{not-valid-json")

    assertNull(parsed)
  }

  @Test
  fun `returns null for malformed GOOGLE_CALENDAR json missing name`() {
    val parsed = parser<Any>(BiType.GOOGLE_CALENDAR, """{"id":42}""")

    assertNull(parsed)
  }
}
