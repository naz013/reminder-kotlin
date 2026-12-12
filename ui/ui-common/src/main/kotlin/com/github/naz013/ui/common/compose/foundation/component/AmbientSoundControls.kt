package com.github.naz013.ui.common.compose.foundation.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.naz013.common.audio.AmbientSound
import com.github.naz013.common.audio.AmbientSoundSelection
import com.github.naz013.ui.common.R
import com.github.naz013.ui.common.compose.AppIcons
import com.github.naz013.ui.common.compose.foundation.MenuIconButton

/** Ambient sound choice chip plus a mute toggle that appears once a sound is chosen. */
@Composable
fun AmbientSoundControls(
  modifier: Modifier = Modifier,
  selection: AmbientSoundSelection,
  onSoundSelected: (AmbientSound) -> Unit,
  onMuteToggle: () -> Unit,
) {
  var isMenuExpanded by rememberSaveable { mutableStateOf(false) }

  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box {
      AssistChip(
        onClick = { isMenuExpanded = true },
        label = {
          Text(
            if (selection.sound == AmbientSound.Off) {
              stringResource(R.string.ambient_sound)
            } else {
              ambientSoundLabel(selection.sound)
            },
          )
        },
        leadingIcon = {
          Icon(
            painter = AppIcons.Fluent.Speaker,
            contentDescription = null,
            modifier = Modifier.size(AssistChipDefaults.IconSize),
          )
        },
      )
      DropdownMenu(expanded = isMenuExpanded, onDismissRequest = { isMenuExpanded = false }) {
        AmbientSound.entries.forEach { sound ->
          DropdownMenuItem(
            text = { Text(ambientSoundLabel(sound)) },
            onClick = {
              isMenuExpanded = false
              onSoundSelected(sound)
            },
          )
        }
      }
    }
    if (selection.sound != AmbientSound.Off) {
      MenuIconButton(
        icon = if (selection.isMuted) AppIcons.Fluent.SpeakerMute else AppIcons.Fluent.Speaker,
        contentDescription = stringResource(
          if (selection.isMuted) R.string.ambient_sound_unmute else R.string.ambient_sound_mute,
        ),
        onClick = onMuteToggle,
      )
    }
  }
}

@Composable
private fun ambientSoundLabel(sound: AmbientSound): String = stringResource(
  when (sound) {
    AmbientSound.Off -> R.string.off
    AmbientSound.White -> R.string.ambient_sound_white_noise
    AmbientSound.Pink -> R.string.ambient_sound_pink_noise
    AmbientSound.Brown -> R.string.ambient_sound_brown_noise
  },
)
