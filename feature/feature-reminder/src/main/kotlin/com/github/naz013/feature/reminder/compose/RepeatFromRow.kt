package com.github.naz013.feature.reminder.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons

internal const val REPEAT_FROM_COMPLETION_TEST_TAG = "repeat_from_completion_option"

@Composable
internal fun RepeatFromRow(
  modifier: Modifier = Modifier,
  fromCompletion: Boolean,
  onFromCompletionChange: (Boolean) -> Unit,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = AppIcons.Fluent.ArrowRepeatAll,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 8.dp),
      )
      Spacer(modifier = Modifier.width(16.dp))
      Text(
        text = stringResource(R.string.repeat_from_title),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground,
      )
    }
    SingleChoiceSegmentedButtonRow(
      modifier = Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp),
    ) {
      SegmentedButton(
        selected = !fromCompletion,
        onClick = { onFromCompletionChange(false) },
        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
      ) {
        Text(text = stringResource(R.string.repeat_from_scheduled_date))
      }
      SegmentedButton(
        selected = fromCompletion,
        onClick = { onFromCompletionChange(true) },
        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
        modifier = Modifier.testTag(REPEAT_FROM_COMPLETION_TEST_TAG),
      ) {
        Text(text = stringResource(R.string.repeat_from_completion_date))
      }
    }
  }
}
