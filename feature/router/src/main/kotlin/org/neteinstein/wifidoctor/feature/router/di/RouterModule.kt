package org.neteinstein.wifidoctor.feature.router.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.router.RouterViewModel

val routerModule = module {
    viewModelOf(::RouterViewModel)
}
