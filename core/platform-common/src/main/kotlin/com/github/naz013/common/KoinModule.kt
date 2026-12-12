package com.github.naz013.common

import com.github.naz013.common.audio.AmbientSoundController
import com.github.naz013.common.audio.AmbientSoundControllerImpl
import com.github.naz013.common.audio.AndroidAmbientAudioFocus
import com.github.naz013.common.audio.AudioTrackAmbientSoundPlayer
import com.github.naz013.common.contacts.ContactsReader
import com.github.naz013.common.intent.IntentFactory
import com.github.naz013.common.system.StringApiImpl
import com.github.naz013.common.system.SystemInfoImpl
import com.github.naz013.platform.StringApi
import com.github.naz013.platform.SystemInfo
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val platformCommonModule = module {
  singleOf(::TextProvider)
  singleOf(::ContextProvider)
  factoryOf(::PackageManagerWrapper)
  factoryOf(::ContactsReader)
  factory { SystemInfoImpl(get(), get()) as SystemInfo }
  factoryOf(::IntentFactory)

  single { StringApiImpl(get()) as StringApi }

  single<AmbientSoundController> {
    AmbientSoundControllerImpl(AudioTrackAmbientSoundPlayer(get()), AndroidAmbientAudioFocus(androidContext()))
  }
}
