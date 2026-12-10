package org.neteinstein.wifidoctor.feature.signal

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.neteinstein.wifidoctor.core.domain.usecase.AnalyzeInterferenceUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.CompareApplianceTestUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.SampleLinkUseCase
import org.neteinstein.wifidoctor.core.model.ApplianceComparison
import org.neteinstein.wifidoctor.core.model.InterferenceReport
import org.neteinstein.wifidoctor.core.model.LinkSampling
import org.neteinstein.wifidoctor.core.model.SignalSample

enum class InterferenceStage {
    /** Explains the check and waits for the user to start it. */
    READY,
    NOT_CONNECTED,
    CHECKING,
    RESULT,
}

/**
 * @property progress of the sampling in progress: the check, or the appliance test once [report] is in.
 * @property isTestingAppliance sampling again with an appliance switched on.
 */
@Immutable
data class InterferenceUiState(
    val stage: InterferenceStage = InterferenceStage.READY,
    val progress: Float = 0f,
    val samples: List<SignalSample> = emptyList(),
    val report: InterferenceReport? = null,
    val isTestingAppliance: Boolean = false,
    val comparison: ApplianceComparison? = null,
)

class InterferenceViewModel(
    private val sampleLink: SampleLinkUseCase,
    private val analyzeInterference: AnalyzeInterferenceUseCase,
    private val compareApplianceTest: CompareApplianceTestUseCase,
) : ViewModel() {
    private val action = MutableStateFlow<Action>(Action.Idle)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<InterferenceUiState> = action
        .flatMapLatest { action ->
            when (action) {
                Action.Idle -> flowOf(InterferenceUiState())

                is Action.Check -> check()

                is Action.TestAppliance -> testAppliance(action.report)

                is Action.Show -> flowOf(
                    InterferenceUiState(InterferenceStage.RESULT, report = action.report, comparison = action.comparison),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), InterferenceUiState())

    private fun check(): Flow<InterferenceUiState> = sampleLink().map { sampling ->
        when (sampling) {
            LinkSampling.NotConnected -> InterferenceUiState(InterferenceStage.NOT_CONNECTED)

            is LinkSampling.Running -> InterferenceUiState(InterferenceStage.CHECKING, sampling.progress, sampling.samples)

            is LinkSampling.Done -> analyzeInterference(sampling.sample).let { report ->
                // Kept as a plain result, so coming back to the screen does not sample again.
                action.value = Action.Show(report)
                InterferenceUiState(InterferenceStage.RESULT, report = report)
            }
        }
    }

    private fun testAppliance(report: InterferenceReport): Flow<InterferenceUiState> = sampleLink().map { sampling ->
        when (sampling) {
            LinkSampling.NotConnected -> InterferenceUiState(InterferenceStage.NOT_CONNECTED)

            is LinkSampling.Running -> InterferenceUiState(
                stage = InterferenceStage.RESULT,
                progress = sampling.progress,
                samples = sampling.samples,
                report = report,
                isTestingAppliance = true,
            )

            is LinkSampling.Done -> compareApplianceTest(report.sample, sampling.sample).let { comparison ->
                action.value = Action.Show(report, comparison)
                InterferenceUiState(InterferenceStage.RESULT, report = report, comparison = comparison)
            }
        }
    }

    /** Runs the check (again). */
    fun start() {
        action.value = Action.Check(runs++)
    }

    /** Samples again with an appliance on, and compares with the check's sample. */
    fun testAppliance() {
        val report = uiState.value.report ?: return
        action.value = Action.TestAppliance(report, runs++)
    }

    private var runs = 0

    private sealed interface Action {
        data object Idle : Action

        /** [run] makes a repeated request a new value, so it restarts. */
        data class Check(val run: Int) : Action

        data class TestAppliance(val report: InterferenceReport, val run: Int) : Action

        data class Show(val report: InterferenceReport, val comparison: ApplianceComparison? = null) : Action
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
