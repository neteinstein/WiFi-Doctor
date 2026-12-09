package org.neteinstein.wifidoctor.feature.survey.di

import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.neteinstein.wifidoctor.feature.survey.SiteSurveyViewModel

val surveyModule = module {
    viewModelOf(::SiteSurveyViewModel)
}
