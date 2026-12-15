package com.github.naz013.feature.agenda

import com.github.naz013.feature.agenda.smartlist.SmartListEditViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val featureAgendaModule = module {
  viewModelOf(::AgendaViewModel)
  viewModel { (id: String?) -> SmartListEditViewModel(id, get(), get(), get(), get(), get(), get(), get()) }
}
