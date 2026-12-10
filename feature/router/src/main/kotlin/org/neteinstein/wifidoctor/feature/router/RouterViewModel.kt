package org.neteinstein.wifidoctor.feature.router

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.neteinstein.wifidoctor.core.domain.usecase.ConnectToRouterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.DisconnectFromRouterUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterCatalogueUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetRouterChecksUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.GetSavedRouterLoginUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRouterSessionUseCase
import org.neteinstein.wifidoctor.core.domain.usecase.ObserveRouterStatusUseCase
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterCheck
import org.neteinstein.wifidoctor.core.model.RouterCredentials
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterResult
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot

/**
 * The login form. Not a data class on purpose: its [toString] must not print the password.
 * [hasSavedLogin] is whether a remembered login exists (and can be forgotten).
 */
@Immutable
class RouterForm(
    val catalogue: Map<InternetProvider, List<RouterModel>> = emptyMap(),
    val provider: InternetProvider? = null,
    val model: RouterModel? = null,
    val address: String = "",
    val username: String = "",
    val password: String = "",
    val remember: Boolean = false,
    val hasSavedLogin: Boolean = false,
    val isConnecting: Boolean = false,
    val error: RouterError? = null,
) {
    val models: List<RouterModel> get() = provider?.let { catalogue[it] }.orEmpty()

    val canConnect: Boolean get() = model?.isSupported == true && username.isNotBlank() && password.isNotEmpty() && !isConnecting

    fun copy(
        provider: InternetProvider? = this.provider,
        model: RouterModel? = this.model,
        address: String = this.address,
        username: String = this.username,
        password: String = this.password,
        remember: Boolean = this.remember,
        hasSavedLogin: Boolean = this.hasSavedLogin,
        isConnecting: Boolean = this.isConnecting,
        error: RouterError? = this.error,
    ): RouterForm = RouterForm(catalogue, provider, model, address, username, password, remember, hasSavedLogin, isConnecting, error)

    override fun equals(other: Any?): Boolean = other is RouterForm &&
        other.catalogue == catalogue && other.provider == provider && other.model == model && other.address == address &&
        other.username == username && other.password == password && other.remember == remember &&
        other.hasSavedLogin == hasSavedLogin && other.isConnecting == isConnecting && other.error == error

    override fun hashCode(): Int =
        listOf(provider, model, address, username, password, remember, hasSavedLogin, isConnecting, error).hashCode()

    override fun toString(): String = "RouterForm(provider=$provider, model=${model?.id}, address=$address, username=$username, " +
        "password=***, remember=$remember, isConnecting=$isConnecting, error=$error)"
}

/** What the router said lately. [error] is why the last read failed, while [snapshot] still shows the read before it. */
@Immutable
data class RouterStatus(
    val snapshot: RouterSnapshot? = null,
    val checks: List<RouterCheck> = emptyList(),
    val error: RouterError? = null,
) {
    val isLoading: Boolean get() = snapshot == null && error == null
}

@Immutable
sealed interface RouterUiState {
    data object Loading : RouterUiState

    data class Setup(val form: RouterForm) : RouterUiState

    data class Connected(val session: RouterSession, val status: RouterStatus, val hasSavedLogin: Boolean) : RouterUiState
}

class RouterViewModel(
    getCatalogue: GetRouterCatalogueUseCase,
    private val getSavedLogin: GetSavedRouterLoginUseCase,
    private val connectToRouter: ConnectToRouterUseCase,
    observeSession: ObserveRouterSessionUseCase,
    private val observeStatus: ObserveRouterStatusUseCase,
    private val disconnectFromRouter: DisconnectFromRouterUseCase,
    private val getChecks: GetRouterChecksUseCase,
) : ViewModel() {
    private val form = MutableStateFlow(RouterForm(catalogue = getCatalogue()))
    private val isLoaded = MutableStateFlow(false)
    private val refreshes = MutableStateFlow(0)
    private val session = observeSession()

    /** Polls the router while the screen is shown and logged in; stops on its own after an answer that retrying cannot fix. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val status = combine(session, refreshes) { session, _ -> session }
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(RouterStatus())
            } else {
                observeStatus()
                    .onEach { result -> if (result is RouterResult.Failure) form.update { it.copy(error = result.error) } }
                    .runningFold(RouterStatus()) { status, result ->
                        when (result) {
                            is RouterResult.Success -> RouterStatus(result.value, getChecks(result.value))
                            is RouterResult.Failure -> status.copy(error = result.error)
                        }
                    }
            }
        }

    val uiState: StateFlow<RouterUiState> = combine(isLoaded, form, session, status) { loaded, form, session, status ->
        when {
            !loaded -> RouterUiState.Loading
            session != null -> RouterUiState.Connected(session, status, form.hasSavedLogin)
            else -> RouterUiState.Setup(form)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), RouterUiState.Loading)

    init {
        viewModelScope.launch {
            val saved = getSavedLogin()
            if (saved != null) {
                form.update {
                    it.copy(
                        provider = saved.model.provider,
                        model = saved.model,
                        address = saved.login.address.orEmpty(),
                        username = saved.login.credentials.username,
                        password = saved.login.credentials.password,
                        remember = true,
                        hasSavedLogin = true,
                    )
                }
            }
            isLoaded.value = true
            // Logs in on its own only on the Wi-Fi network the login was saved on.
            if (saved != null && saved.isOnSavedNetwork && session.value == null) connect()
        }
    }

    fun onSelectProvider(provider: InternetProvider) = form.update {
        if (it.provider == provider) {
            it
        } else {
            // The previous model's default user ("vodafone") means nothing to another provider's router.
            val username = if (it.username == it.model?.defaultUsername) "" else it.username
            it.copy(provider = provider, model = null, username = username, error = null)
        }
    }

    fun onSelectModel(model: RouterModel) = form.update {
        val username = if (it.username.isBlank() ||
            it.username == it.model?.defaultUsername
        ) {
            model.defaultUsername.orEmpty()
        } else {
            it.username
        }
        it.copy(model = model, username = username, error = null)
    }

    fun onAddressChange(address: String) = form.update { it.copy(address = address.trim(), error = null) }

    fun onUsernameChange(username: String) = form.update { it.copy(username = username, error = null) }

    fun onPasswordChange(password: String) = form.update { it.copy(password = password, error = null) }

    fun onRememberChange(remember: Boolean) = form.update { it.copy(remember = remember) }

    fun connect() {
        val current = form.value
        val model = current.model ?: return
        if (current.isConnecting) return
        form.update { it.copy(isConnecting = true, error = null) }
        viewModelScope.launch {
            val credentials = RouterCredentials(current.username.trim(), current.password)
            val result = connectToRouter(model, current.address, credentials, current.remember)
            form.update {
                when (result) {
                    is RouterResult.Failure -> it.copy(isConnecting = false, error = result.error)

                    // The session holds the password now; the form only keeps it when the user asked to remember it.
                    is RouterResult.Success ->
                        it.copy(
                            isConnecting = false,
                            password = if (current.remember) it.password else "",
                            hasSavedLogin = current.remember,
                        )
                }
            }
        }
    }

    fun refresh() {
        refreshes.value++
    }

    /** Logs out; [forget] also deletes the remembered login and its key. */
    fun disconnect(forget: Boolean) {
        viewModelScope.launch {
            disconnectFromRouter(forgetLogin = forget)
            form.update {
                if (forget) {
                    it.copy(password = "", remember = false, hasSavedLogin = false, error = null)
                } else {
                    it.copy(error = null)
                }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
