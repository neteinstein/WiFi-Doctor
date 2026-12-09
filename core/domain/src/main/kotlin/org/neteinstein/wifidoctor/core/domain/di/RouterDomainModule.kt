package org.neteinstein.wifidoctor.core.domain.di

import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.core.domain.usecase.ConnectToRouterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.DisconnectFromRouterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterCatalogueUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterChecksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSavedRouterLoginUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRouterSessionUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRouterStatusUseCase

/** Use cases of the router login, kept apart from [domainModule] so the feature stays self-contained. */
val routerDomainModule = module {
    factoryOf(::GetRouterCatalogueUseCase)
    factoryOf(::GetSavedRouterLoginUseCase)
    factoryOf(::ConnectToRouterUseCase)
    factoryOf(::ObserveRouterSessionUseCase)
    factoryOf(::ObserveRouterStatusUseCase)
    factoryOf(::DisconnectFromRouterUseCase)
    factoryOf(::GetRouterChecksUseCase)
}
