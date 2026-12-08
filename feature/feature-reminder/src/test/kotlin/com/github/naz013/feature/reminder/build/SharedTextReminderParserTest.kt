package com.github.naz013.feature.reminder.build

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.logic.quickadd.QuickAddParser
import com.github.naz013.logic.quickadd.QuickAddResult
import com.github.naz013.ui.common.locale.LocalePreferences
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.threeten.bp.LocalDateTime

class SharedTextReminderParserTest {
  private val quickAddParser = mockk<QuickAddParser>()
  private val localePreferences = mockk<LocalePreferences>()
  private lateinit var parser: SharedTextReminderParser

  private val fixedNow = LocalDateTime.of(2025, 6, 1, 9, 0)

  @Before
  fun setUp() {
    every { localePreferences.appLanguage } returns 1
    every { quickAddParser.parse(any(), any(), any()) } returns QuickAddResult.Empty
    parser = SharedTextReminderParser(quickAddParser, localePreferences)
  }

  @Test
  fun `extracts https url and uses subject as summary`() {
    val text = "Read this later https://example.com/article"

    val result = parser.parse(text = text, subject = "  Kotlin Guide  ", now = fixedNow)

    assertEquals("Kotlin Guide", result.summary)
    assertEquals("https://example.com/article", result.linkUrl)
    assertNull(result.startDateTime)
    assertNull(result.recurrence)
  }

  @Test
  fun `extracts http url case-insensitively and falls back to non-url text when subject is null`() {
    val text = "Check HTTP://example.com/docs today"

    val result = parser.parse(text = text, subject = null, now = fixedNow)

    assertEquals("Check today", result.summary)
    assertEquals("HTTP://example.com/docs", result.linkUrl)
    verify(exactly = 1) { quickAddParser.parse("Check today", "en", fixedNow) }
  }

  @Test
  fun `strips trailing punctuation from extracted url`() {
    val text = "See https://example.com/path/to/page.,;!?:}' now"

    val result = parser.parse(text = text, subject = null, now = fixedNow)

    assertEquals("https://example.com/path/to/page", result.linkUrl)
    assertEquals("See now", result.summary)
  }

  @Test
  fun `preserves balanced parentheses in url while stripping unmatched outer closing parenthesis`() {
    val text = "(https://en.wikipedia.org/wiki/Kotlin_(programming_language))."

    val result = parser.parse(text = text, subject = null, now = fixedNow)

    assertEquals("https://en.wikipedia.org/wiki/Kotlin_(programming_language)", result.linkUrl)
  }

  @Test
  fun `strips unmatched trailing square bracket from url`() {
    val text = "[https://example.com/items[1]]"

    val result = parser.parse(text = text, subject = null, now = fixedNow)

    assertEquals("https://example.com/items[1]", result.linkUrl)
  }

  @Test
  fun `falls back to url as summary when only a url is shared`() {
    val text = "  https://example.com/only-link  "

    val result = parser.parse(text = text, subject = null, now = fixedNow)

    assertEquals("https://example.com/only-link", result.summary)
    assertEquals("https://example.com/only-link", result.linkUrl)
    verify(exactly = 0) { quickAddParser.parse(any(), any(), any()) }
  }

  @Test
  fun `ignores blank subject and falls back to parsed title`() {
    val text = "Buy groceries https://shop.example.com"
    every { quickAddParser.parse("Buy groceries", "en", fixedNow) } returns
      QuickAddResult.PartiallyParsed(
        title = "Buy groceries",
        startDateTime = null,
        recurrence = null,
        matchedRanges = emptyList(),
      )

    val result = parser.parse(text = text, subject = "   ", now = fixedNow)

    assertEquals("Buy groceries", result.summary)
    assertEquals("https://shop.example.com", result.linkUrl)
  }

  @Test
  fun `removes url before passing remaining text to quick add parser and returns schedule and recurrence`() {
    val startDateTime = LocalDateTime.of(2025, 6, 2, 10, 0)
    val recurrence = RecurrenceRule.Daily(repeatInterval = 1)
    every { quickAddParser.parse("Read docs tomorrow at 10am every day", "en", fixedNow) } returns
      QuickAddResult.Parsed(
        title = "Read docs",
        startDateTime = startDateTime,
        recurrence = recurrence,
        matchedRanges = listOf(10..35),
      )

    val result =
      parser.parse(
        text = "Read docs https://kotlinlang.org/docs tomorrow at 10am every day",
        subject = null,
        now = fixedNow,
      )

    assertEquals("Read docs", result.summary)
    assertEquals("https://kotlinlang.org/docs", result.linkUrl)
    assertEquals(startDateTime, result.startDateTime)
    assertEquals(recurrence, result.recurrence)
    verify(exactly = 1) { quickAddParser.parse("Read docs tomorrow at 10am every day", "en", fixedNow) }
  }

  @Test
  fun `handles partially parsed schedule-only text without subject`() {
    val startDateTime = LocalDateTime.of(2025, 6, 2, 9, 0)
    every { quickAddParser.parse("tomorrow at 9am", "en", fixedNow) } returns
      QuickAddResult.PartiallyParsed(
        title = "",
        startDateTime = startDateTime,
        recurrence = RecurrenceRule.Once,
        matchedRanges = listOf(0..14),
      )

    val result = parser.parse(text = "tomorrow at 9am", subject = null, now = fixedNow)

    assertEquals("", result.summary)
    assertNull(result.linkUrl)
    assertEquals(startDateTime, result.startDateTime)
    assertEquals(RecurrenceRule.Once, result.recurrence)
  }

  @Test
  fun `handles partially parsed schedule-only text with url by falling back to url as summary`() {
    val startDateTime = LocalDateTime.of(2025, 6, 2, 9, 0)
    every { quickAddParser.parse("tomorrow at 9am", "en", fixedNow) } returns
      QuickAddResult.PartiallyParsed(
        title = "",
        startDateTime = startDateTime,
        recurrence = null,
        matchedRanges = listOf(0..14),
      )

    val result =
      parser.parse(
        text = "tomorrow at 9am https://example.com/meeting",
        subject = null,
        now = fixedNow,
      )

    assertEquals("https://example.com/meeting", result.summary)
    assertEquals("https://example.com/meeting", result.linkUrl)
    assertEquals(startDateTime, result.startDateTime)
    assertNull(result.recurrence)
  }

  @Test
  fun `handles plain text without url when quick add returns empty`() {
    val result = parser.parse(text = "  Call the dentist  ", subject = null, now = fixedNow)

    assertEquals("Call the dentist", result.summary)
    assertNull(result.linkUrl)
    assertNull(result.startDateTime)
    assertNull(result.recurrence)
    verify(exactly = 1) { quickAddParser.parse("Call the dentist", "en", fixedNow) }
  }

  @Test
  fun `handles subject-only input without calling quick add parser`() {
    val result = parser.parse(text = "", subject = "Pay electric bill", now = fixedNow)

    assertEquals("Pay electric bill", result.summary)
    assertNull(result.linkUrl)
    assertNull(result.startDateTime)
    assertNull(result.recurrence)
    verify(exactly = 0) { quickAddParser.parse(any(), any(), any()) }
  }

  @Test
  fun `returns empty result for blank text and null or blank subject`() {
    val nullSubjectResult = parser.parse(text = "   ", subject = null, now = fixedNow)
    val blankSubjectResult = parser.parse(text = "   ", subject = "  ", now = fixedNow)

    assertEquals(ParsedSharedText(summary = "", linkUrl = null, startDateTime = null, recurrence = null), nullSubjectResult)
    assertEquals(ParsedSharedText(summary = "", linkUrl = null, startDateTime = null, recurrence = null), blankSubjectResult)
    verify(exactly = 0) { quickAddParser.parse(any(), any(), any()) }
  }
}
