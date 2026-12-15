package com.github.naz013.feature.agenda

import com.github.naz013.feature.agenda.smartlist.SmartListEditViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val featureAgendaModule = module {
  viewModel { AgendaViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
  viewModel { (id: String?) -> SmartListEditViewModel(id, get(), get(), get(), get(), get(), get(), get(), get(), get()) }
}
