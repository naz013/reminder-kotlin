package com.github.naz013.feature.reminder.build

import com.github.naz013.domain.reminder.v2.RecurrenceRule
import com.github.naz013.logic.quickadd.QuickAddParser
import com.github.naz013.logic.quickadd.QuickAddResult
import com.github.naz013.ui.common.locale.Language
import com.github.naz013.ui.common.locale.LocalePreferences
import org.threeten.bp.LocalDateTime

internal class SharedTextReminderParser(
  private val quickAddParser: QuickAddParser,
  private val localePreferences: LocalePreferences,
) {
  fun parse(
    text: String,
    subject: String? = null,
    now: LocalDateTime = LocalDateTime.now(),
  ): ParsedSharedText {
    val trimmedSubject = subject?.trim()?.takeIf { it.isNotEmpty() }
    val urlMatch = URL_REGEX.find(text)
    val linkUrl = urlMatch?.value?.let(::stripTrailingPunctuation)?.takeIf { it.isNotEmpty() }
    val textWithoutUrl =
      if (urlMatch != null) {
        removeRange(text, urlMatch.range)
      } else {
        text.trim()
      }

    val languageTag = Language.getScreenLanguage(localePreferences.appLanguage).language
    val quickAddResult =
      if (textWithoutUrl.isNotEmpty()) {
        quickAddParser.parse(textWithoutUrl, languageTag, now)
      } else {
        QuickAddResult.Empty
      }

    val parsedTitle: String
    val startDateTime: LocalDateTime?
    val recurrence: RecurrenceRule?
    when (quickAddResult) {
      is QuickAddResult.Parsed -> {
        parsedTitle = quickAddResult.title
        startDateTime = quickAddResult.startDateTime
        recurrence = quickAddResult.recurrence
      }
      is QuickAddResult.PartiallyParsed -> {
        parsedTitle = quickAddResult.title
        startDateTime = quickAddResult.startDateTime
        recurrence = quickAddResult.recurrence
      }
      QuickAddResult.Empty -> {
        parsedTitle = textWithoutUrl
        startDateTime = null
        recurrence = null
      }
    }

    val summary =
      trimmedSubject
        ?: parsedTitle.takeIf { it.isNotBlank() }
        ?: linkUrl
        ?: ""

    return ParsedSharedText(
      summary = summary,
      linkUrl = linkUrl,
      startDateTime = startDateTime,
      recurrence = recurrence,
    )
  }

  private fun stripTrailingPunctuation(rawUrl: String): String {
    var end = rawUrl.length
    while (end > 0) {
      val last = rawUrl[end - 1]
      val shouldStrip =
        when (last) {
          ')' -> rawUrl.substring(0, end).count { it == ')' } > rawUrl.substring(0, end).count { it == '(' }
          ']' -> rawUrl.substring(0, end).count { it == ']' } > rawUrl.substring(0, end).count { it == '[' }
          else -> last in TRAILING_PUNCTUATION
        }
      if (!shouldStrip) break
      end--
    }
    return rawUrl.substring(0, end)
  }

  private fun removeRange(text: String, range: IntRange): String {
    val before = text.substring(0, range.first)
    val after = text.substring(range.last + 1)
    return "$before $after".replace(MULTI_WHITESPACE_REGEX, " ").trim()
  }

  companion object {
    private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val MULTI_WHITESPACE_REGEX = Regex("""\s+""")
    private val TRAILING_PUNCTUATION = setOf('.', ',', ';', ':', '!', '?', '}', '\'', '"')
  }
}

internal data class ParsedSharedText(
  val summary: String,
  val linkUrl: String?,
  val startDateTime: LocalDateTime?,
  val recurrence: RecurrenceRule?,
)
