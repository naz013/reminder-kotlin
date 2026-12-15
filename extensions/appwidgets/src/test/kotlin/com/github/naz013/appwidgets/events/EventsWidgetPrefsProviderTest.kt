package com.github.naz013.appwidgets.events

import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class EventsWidgetPrefsProviderTest {

  private val widgetId = 5
  private val storedKey = "new_events_smart_list_id$widgetId"
  private val sharedPreferences = mockk<SharedPreferences>()
  private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
  private val context = mockk<Context>()

  private lateinit var provider: EventsWidgetPrefsProvider

  @Before
  fun setUp() {
    every { context.getSharedPreferences(any(), any()) } returns sharedPreferences
    every { sharedPreferences.edit() } returns editor
    every { editor.putString(any(), any()) } returns editor
    every { sharedPreferences.getString(storedKey, null) } returns null
    provider = EventsWidgetPrefsProvider(context, widgetId)
  }

  @Test
  fun `returns null smart list id when nothing was saved`() {
    assertNull(provider.getSmartListId())
  }

  @Test
  fun `returns null smart list id when the stored value is empty`() {
    every { sharedPreferences.getString(storedKey, null) } returns ""

    assertNull(provider.getSmartListId())
  }

  @Test
  fun `returns the saved smart list id for this widget`() {
    every { sharedPreferences.getString(storedKey, null) } returns "list-1"

    assertEquals("list-1", provider.getSmartListId())
  }

  @Test
  fun `saving a smart list id stores it under the widget key`() {
    provider.setSmartListId("list-1")

    verify(exactly = 1) { editor.putString(storedKey, "list-1") }
  }

  @Test
  fun `saving a null smart list id stores an empty value meaning the default list`() {
    provider.setSmartListId(null)

    verify(exactly = 1) { editor.putString(storedKey, "") }
  }

  @Test
  fun `clearing the widget removes the smart list key`() {
    assertTrue(provider.getKeys().contains("new_events_smart_list_id"))
  }
}
