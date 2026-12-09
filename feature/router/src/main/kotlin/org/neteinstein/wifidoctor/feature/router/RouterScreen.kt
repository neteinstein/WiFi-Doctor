package org.neteinstein.wifidoctor.feature.router

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.neteinstein.wifidoctor.core.designsystem.component.AuroraBackground
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterFamily
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterScheme
import org.neteinstein.wifidoctor.core.ui.component.rememberLocalNetworkAccessRequest

internal val CONTENT_MAX_WIDTH = 720.dp

@Composable
fun RouterRoute(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: RouterViewModel = koinViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RouterScreen(
        state = state,
        onBack = onBack,
        modifier = modifier,
        actions = RouterActions(
            onSelectProvider = viewModel::onSelectProvider,
            onSelectModel = viewModel::onSelectModel,
            onAddressChange = viewModel::onAddressChange,
            onUsernameChange = viewModel::onUsernameChange,
            onPasswordChange = viewModel::onPasswordChange,
            onRememberChange = viewModel::onRememberChange,
            onConnect = viewModel::connect,
            onAllowLocalNetwork = rememberLocalNetworkAccessRequest(onResult = viewModel::connect),
            onRefresh = viewModel::refresh,
            onDisconnect = { viewModel.disconnect(forget = false) },
            onForgetLogin = { viewModel.disconnect(forget = true) },
        ),
    )
}

/** Everything the screen can ask for. */
internal class RouterActions(
    val onSelectProvider: (InternetProvider) -> Unit = {},
    val onSelectModel: (RouterModel) -> Unit = {},
    val onAddressChange: (String) -> Unit = {},
    val onUsernameChange: (String) -> Unit = {},
    val onPasswordChange: (String) -> Unit = {},
    val onRememberChange: (Boolean) -> Unit = {},
    val onConnect: () -> Unit = {},
    val onAllowLocalNetwork: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onDisconnect: () -> Unit = {},
    val onForgetLogin: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RouterScreen(
    state: RouterUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: RouterActions = RouterActions(),
) {
    AuroraBackground(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.router_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.router_back))
                        }
                    },
                    actions = {
                        if (state is RouterUiState.Connected) {
                            IconButton(onClick = actions.onRefresh) {
                                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.router_refresh))
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                )
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                AnimatedContent(targetState = state, contentKey = { it::class }, label = "routerStage") { stage ->
                    when (stage) {
                        RouterUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }

                        is RouterUiState.Setup -> SetupContent(stage.form, actions)

                        is RouterUiState.Connected -> ConnectedContent(stage, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupContent(form: RouterForm, actions: RouterActions) {
    LazyColumn(
        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "intro") { IntroCard() }
        form.error?.let { error ->
            item(key = "error") {
                ErrorCard(error, actions, hasSavedLogin = form.hasSavedLogin, modifier = Modifier.animateItem())
            }
        }
        item(key = "provider") { ProviderCard(form, actions) }
        if (form.provider != null) item(key = "models") { ModelsCard(form, actions, Modifier.animateItem()) }
        form.model?.takeIf { it.isSupported }?.let { model ->
            item(key = "login") { LoginCard(form, model, actions, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun IntroCard() {
    WifiDoctorCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row {
            Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(R.string.router_intro_title), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.router_intro_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.router_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderCard(form: RouterForm, actions: RouterActions) {
    WifiDoctorCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.router_provider))
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InternetProvider.entries.forEach { provider ->
                FilterChip(
                    selected = form.provider == provider,
                    onClick = { actions.onSelectProvider(provider) },
                    label = { Text(stringResource(provider.labelRes)) },
                )
            }
        }
    }
}

@Composable
private fun ModelsCard(form: RouterForm, actions: RouterActions, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.router_model))
        Spacer(Modifier.height(4.dp))
        form.models.forEach { model ->
            val selected = form.model?.id == model.id
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = selected, onClick = { actions.onSelectModel(model) }, role = Role.RadioButton)
                    .padding(vertical = 6.dp),
            ) {
                RadioButton(selected = selected, onClick = null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(model.name, style = MaterialTheme.typography.bodyLarge)
                    if (model.hardware.isNotEmpty()) {
                        Text(model.hardware, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                when {
                    !model.isSupported -> Pill(stringResource(R.string.router_model_unsupported), MaterialTheme.colorScheme.outline)
                    !model.isProtocolConfirmed -> Pill(stringResource(R.string.router_model_untested), MaterialTheme.colorScheme.tertiary)
                }
            }
        }
        form.model?.let { model ->
            val note = when {
                !model.isSupported -> R.string.router_model_unsupported_body
                !model.isProtocolConfirmed -> R.string.router_model_untested_body
                else -> null
            }
            AnimatedVisibility(visible = note != null) {
                note?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LoginCard(form: RouterForm, model: RouterModel, actions: RouterActions, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        OutlinedTextField(
            value = form.address,
            onValueChange = actions.onAddressChange,
            label = { Text(stringResource(R.string.router_address)) },
            placeholder = { Text(stringResource(R.string.router_address_hint)) },
            supportingText = model.defaultAddress?.let { { Text(stringResource(R.string.router_address_default, it)) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = form.username,
            onValueChange = actions.onUsernameChange,
            label = { Text(stringResource(R.string.router_username)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Next, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        PasswordField(form.password, model.passwordOnLabel, actions.onPasswordChange)
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = form.remember, onValueChange = actions.onRememberChange, role = Role.Checkbox),
        ) {
            Checkbox(checked = form.remember, onCheckedChange = null, modifier = Modifier.padding(top = 2.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(stringResource(R.string.router_remember), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.router_remember_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        model.cleartextWarning?.let { warning ->
            Spacer(Modifier.height(12.dp))
            Row {
                Icon(
                    Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(onClick = actions.onConnect, enabled = form.canConnect, modifier = Modifier.fillMaxWidth()) {
            if (form.isConnecting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.router_connecting))
            } else {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.router_connect))
            }
        }
    }
}

/**
 * The password field. Its text lives in a plain (not saveable) state, so the password never lands in
 * the saved instance state Android may write to disk; the view model holds the one copy that matters.
 */
@Composable
private fun PasswordField(password: String, isOnLabel: Boolean, onPasswordChange: (String) -> Unit) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val state = remember { TextFieldState(password) }
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect(onPasswordChange) }
    LaunchedEffect(password) { if (state.text.toString() != password) state.setTextAndPlaceCursorAtEnd(password) }
    OutlinedSecureTextField(
        state = state,
        label = { Text(stringResource(R.string.router_password)) },
        supportingText = if (isOnLabel) {
            { Text(stringResource(R.string.router_password_on_label)) }
        } else {
            null
        },
        textObfuscationMode = if (showPassword) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        trailingIcon = {
            IconButton(onClick = { showPassword = !showPassword }) {
                Icon(
                    if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = stringResource(if (showPassword) R.string.router_hide_password else R.string.router_show_password),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Why this model's login may travel unencrypted, or `null`: always over Telnet and a plain Huawei page;
 * only sometimes when HTTPS is tried first, or for Sagemcom, whose JSON-req login sends hashes but whose
 * newer REST login sends the password as typed.
 */
private val RouterModel.cleartextWarning: Int?
    get() = when {
        family == RouterFamily.ALTICE_TELNET -> R.string.router_cleartext_warning
        RouterScheme.HTTP !in schemes -> null
        family == RouterFamily.HUAWEI_ONT && schemes.first() == RouterScheme.HTTP -> R.string.router_cleartext_warning
        family == RouterFamily.HUAWEI_ONT || family == RouterFamily.SAGEMCOM_JSON -> R.string.router_cleartext_maybe_warning
        else -> null
    }

@Composable
internal fun ErrorCard(error: RouterError, actions: RouterActions, hasSavedLogin: Boolean, modifier: Modifier = Modifier) {
    val text = error.text()
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(text.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(text.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when {
                    error == RouterError.NEEDS_LOCAL_NETWORK_ACCESS -> {
                        Spacer(Modifier.height(12.dp))
                        FilledTonalButton(onClick = actions.onAllowLocalNetwork) { Text(stringResource(R.string.router_allow)) }
                    }

                    error == RouterError.CERTIFICATE_CHANGED && hasSavedLogin -> {
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = actions.onForgetLogin) { Text(stringResource(R.string.router_forget_login)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ForgetLoginButton(actions: RouterActions) {
    TextButton(onClick = actions.onForgetLogin) { Text(stringResource(R.string.router_forget_login)) }
}

private val InternetProvider.labelRes: Int
    get() = when (this) {
        InternetProvider.MEO -> R.string.router_provider_meo
        InternetProvider.VODAFONE -> R.string.router_provider_vodafone
        InternetProvider.NOS -> R.string.router_provider_nos
    }
