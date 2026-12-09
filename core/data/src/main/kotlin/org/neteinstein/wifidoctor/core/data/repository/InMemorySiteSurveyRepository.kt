package org.neteinstein.wifidoctor.core.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.neteinstein.wifidoctor.core.domain.repository.SiteSurveyRepository
import org.neteinstein.wifidoctor.core.model.SiteSurvey

/** Never written to storage: the survey and its floor plan reference are gone when the process ends. */
internal class InMemorySiteSurveyRepository : SiteSurveyRepository {
    private val state = MutableStateFlow(SiteSurvey())

    override val survey: StateFlow<SiteSurvey> = state.asStateFlow()

    override fun update(transform: (SiteSurvey) -> SiteSurvey) = state.update(transform)
}
