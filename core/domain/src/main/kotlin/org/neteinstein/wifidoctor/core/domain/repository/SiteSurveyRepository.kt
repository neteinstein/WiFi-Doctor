package org.neteinstein.wifidoctor.core.domain.repository

import kotlinx.coroutines.flow.StateFlow
import org.neteinstein.wifidoctor.core.model.SiteSurvey

/** The site survey in progress. It lives in memory only and is gone when the app's process ends. */
interface SiteSurveyRepository {
    val survey: StateFlow<SiteSurvey>

    fun update(transform: (SiteSurvey) -> SiteSurvey)
}
