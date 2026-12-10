package org.neteinstein.wifidoctor.feature.router

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.SignalBars
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.model.RouterAccessType
import org.neteinstein.wifidoctor.core.model.RouterCheck
import org.neteinstein.wifidoctor.core.model.RouterCheckKind
import org.neteinstein.wifidoctor.core.model.RouterCheckSeverity
import org.neteinstein.wifidoctor.core.model.RouterClient
import org.neteinstein.wifidoctor.core.model.RouterClientLink
import org.neteinstein.wifidoctor.core.model.RouterError
import org.neteinstein.wifidoctor.core.model.RouterLine
import org.neteinstein.wifidoctor.core.model.RouterRadio
import org.neteinstein.wifidoctor.core.model.RouterSession
import org.neteinstein.wifidoctor.core.model.RouterSnapshot
import org.neteinstein.wifidoctor.core.model.SignalStrength
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.core.ui.rememberLastUpdatedLabel

@Composable
internal fun ConnectedContent(state: RouterUiState.Connected, actions: RouterActions) {
    val snapshot = state.status.snapshot
    LazyColumn(
        modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") { HeaderCard(state.session, snapshot, state.hasSavedLogin, actions) }
        state.status.error?.let { error ->
            item(key = "error") { StaleCard(error, snapshot?.fetchedAtMillis, actions, Modifier.animateItem()) }
        }
        if (state.status.isLoading) {
            item(key = "loading") {
                Row(
                    Modifier.fillMaxWidth().padding(24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.router_loading), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (snapshot != null) {
            item(key = "checks") { ChecksCard(state.status.checks, Modifier.animateItem()) }
            snapshot.line?.let { line -> item(key = "line") { LineCard(line, Modifier.animateItem()) } }
            if (snapshot.radios.isNotEmpty()) item(key = "radios") { RadiosCard(snapshot.radios, Modifier.animateItem()) }
            item(key = "clients-header") { ClientsHeader(snapshot, Modifier.animateItem()) }
            items(snapshot.activeClients, key = { "client-" + (it.macAddress ?: it.ipAddress ?: it.name) }) { client ->
                ClientRow(client, Modifier.animateItem())
            }
        }
        item(key = "tips") { TipsCard(Modifier.animateItem()) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeaderCard(session: RouterSession, snapshot: RouterSnapshot?, hasSavedLogin: Boolean, actions: RouterActions) {
    WifiDoctorCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(session.model.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = stringResource(R.string.router_connected_to, snapshot?.info?.model ?: session.model.hardware, session.address),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val details = listOfNotNull(
            snapshot?.info?.firmware?.let { stringResource(R.string.router_firmware, it) },
            snapshot?.info?.uptimeSeconds?.let { stringResource(R.string.router_uptime, uptimeText(it)) },
        )
        Spacer(Modifier.height(10.dp))
        // The pill sits on its own line so a long model name or address is never cut short beside it.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                session.isCleartextLogin ->
                    Pill(stringResource(R.string.router_unencrypted), MaterialTheme.colorScheme.tertiary, icon = Icons.Rounded.LockOpen)

                // Only HTTPS encrypts the session; a hashed login over plain HTTP keeps the password, not the data, private.
                session.certificateSha256 != null ->
                    Pill(stringResource(R.string.router_encrypted), MaterialTheme.colorScheme.primary, icon = Icons.Rounded.Lock)

                else -> Pill(
                    stringResource(R.string.router_hashed_login),
                    MaterialTheme.colorScheme.secondary,
                    icon = Icons.Rounded.LockOpen,
                )
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = actions.onDisconnect) { Text(stringResource(R.string.router_disconnect)) }
            if (hasSavedLogin) ForgetLoginButton(actions)
        }
    }
}

@Composable
private fun StaleCard(error: RouterError, fetchedAtMillis: Long?, actions: RouterActions, modifier: Modifier = Modifier) {
    Column(modifier) {
        ErrorCard(error, actions, hasSavedLogin = false)
        rememberLastUpdatedLabel(fetchedAtMillis?.takeIf { it > 0 })?.let { updated ->
            Text(
                stringResource(R.string.router_stale, updated),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp),
            )
        }
    }
}

@Composable
private fun ChecksCard(checks: List<RouterCheck>, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.router_checks_title), subtitle = stringResource(R.string.router_checks_subtitle))
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            checks.forEach { check ->
                val text = check.text()
                Row {
                    Icon(check.severity.icon, contentDescription = null, tint = check.severity.color(), modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(text.title, style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(2.dp))
                        Text(text.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun LineCard(line: RouterLine, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.router_line_title)) {
            line.accessType?.let { Pill(stringResource(it.labelRes), MaterialTheme.colorScheme.secondary) }
            Spacer(Modifier.width(6.dp))
            line.isUp?.let { up ->
                val colors = WifiDoctorTheme.extendedColors
                Pill(
                    stringResource(if (up) R.string.router_line_up else R.string.router_line_down),
                    if (up) colors.congestionLow else colors.congestionSevere,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            line.opticalRxDbm?.let { Metric(R.string.router_line_rx, stringResource(R.string.router_dbm, RouterFormat.level(it))) }
            line.opticalTxDbm?.let { Metric(R.string.router_line_tx, stringResource(R.string.router_dbm, RouterFormat.level(it))) }
            line.downstreamSnrMarginDb?.let { down ->
                Metric(
                    R.string.router_line_snr,
                    stringResource(R.string.router_db_pair, RouterFormat.level(down), line.upstreamSnrMarginDb.levelOrDash()),
                )
            }
            line.downstreamAttenuationDb?.let { down ->
                Metric(
                    R.string.router_line_attenuation,
                    stringResource(R.string.router_db_pair, RouterFormat.level(down), line.upstreamAttenuationDb.levelOrDash()),
                )
            }
            line.downstreamRateKbps?.let { down ->
                Metric(
                    R.string.router_line_rate,
                    stringResource(
                        R.string.router_rate_pair,
                        rateText(down),
                        line.upstreamRateKbps?.let { rateText(it) } ?: "–",
                    ),
                )
            }
        }
    }
}

private fun Double?.levelOrDash(): String = this?.let(RouterFormat::level) ?: "–"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RadiosCard(radios: List<RouterRadio>, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.router_wifi_title))
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            radios.forEach { radio ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        radio.band?.let { Pill(stringResource(it.labelRes), it.color()) }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = radio.ssids.joinToString(", ").ifEmpty {
                                if (radio.isEnabled ==
                                    false
                                ) {
                                    stringResource(R.string.router_radio_off)
                                } else {
                                    ""
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (radio.isEnabled != false) {
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            radio.settings().forEach {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouterRadio.settings(): List<String> = listOfNotNull(
    channel.let { channel ->
        when {
            isAutoChannel == true && channel != null -> stringResource(R.string.router_channel_auto_now, channel)
            isAutoChannel == true -> stringResource(R.string.router_channel_auto)
            channel != null -> stringResource(R.string.router_channel, channel)
            else -> null
        }
    },
    widthMhz?.let { stringResource(R.string.router_width, it) }
        ?: if (isAutoWidth == true) stringResource(R.string.router_width_auto) else null,
    transmitPowerPercent?.let { stringResource(R.string.router_power, it) },
    standards.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.router_standards, it.joinToString("/")) },
)

@Composable
private fun ClientsHeader(snapshot: RouterSnapshot, modifier: Modifier = Modifier) {
    val count = snapshot.activeClients.size
    Column(modifier.padding(top = 8.dp, start = 4.dp)) {
        SectionHeader(
            title = stringResource(R.string.router_clients_title),
            subtitle = pluralStringResource(R.plurals.router_clients_count, count, count),
        )
        if (count == 0) {
            Text(
                stringResource(R.string.router_clients_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ClientRow(client: RouterClient, modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (client.link == RouterClientLink.ETHERNET) Icons.Rounded.Lan else Icons.Rounded.Wifi,
                contentDescription = stringResource(
                    if (client.link == RouterClientLink.ETHERNET) R.string.router_client_cable else R.string.router_client_wifi,
                ),
                tint = client.band?.color() ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    client.name ?: stringResource(R.string.router_client_unknown_name),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = listOfNotNull(
                        client.ipAddress,
                        client.band?.let { stringResource(it.labelRes) },
                        client.downlinkRateKbps?.let { rateText(it) },
                    ).joinToString(" · ").ifEmpty { client.macAddress.orEmpty() },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            client.rssiDbm?.let { rssi ->
                val strength = SignalStrength.fromRssi(rssi)
                Column(horizontalAlignment = Alignment.End) {
                    SignalBars(bars = strength.bars, color = strength.color())
                    Text(stringResource(R.string.router_dbm, rssi.toString()), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun TipsCard(modifier: Modifier = Modifier) {
    WifiDoctorCard(modifier = modifier.fillMaxWidth(), contentPadding = 16.dp) {
        SectionHeader(title = stringResource(R.string.router_tips_title))
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                R.string.router_tip_speedtest,
                R.string.router_tip_place,
                R.string.router_tip_interference,
                R.string.router_tip_band,
                R.string.router_tip_cable,
                R.string.router_tip_mesh,
                R.string.router_tip_restart,
            ).forEach { tip ->
                Row {
                    Text("•", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(16.dp))
                    Text(stringResource(tip), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Metric(label: Int, value: String) {
    Row {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(128.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

internal class Message(val title: String, val body: String)

@Composable
internal fun RouterError.text(): Message = when (this) {
    RouterError.NOT_ON_WIFI -> message(R.string.router_error_not_on_wifi_title, R.string.router_error_not_on_wifi_body)
    RouterError.NEEDS_LOCAL_NETWORK_ACCESS -> message(R.string.router_error_local_network_title, R.string.router_error_local_network_body)
    RouterError.ADDRESS_OUTSIDE_NETWORK -> message(R.string.router_error_outside_title, R.string.router_error_outside_body)
    RouterError.UNREACHABLE -> message(R.string.router_error_unreachable_title, R.string.router_error_unreachable_body)
    RouterError.UNSUPPORTED_FIRMWARE -> message(R.string.router_error_firmware_title, R.string.router_error_firmware_body)
    RouterError.UNSUPPORTED_MODEL -> message(R.string.router_error_model_title, R.string.router_error_model_body)
    RouterError.WRONG_CREDENTIALS -> message(R.string.router_error_credentials_title, R.string.router_error_credentials_body)
    RouterError.LOCKED_OUT -> message(R.string.router_error_locked_title, R.string.router_error_locked_body)
    RouterError.TOO_MANY_SESSIONS -> message(R.string.router_error_sessions_title, R.string.router_error_sessions_body)
    RouterError.NETWORK_CHANGED -> message(R.string.router_error_network_changed_title, R.string.router_error_network_changed_body)
    RouterError.CERTIFICATE_CHANGED -> message(R.string.router_error_certificate_title, R.string.router_error_certificate_body)
}

@Composable
private fun message(title: Int, body: Int) = Message(stringResource(title), stringResource(body))

@Composable
internal fun RouterCheck.text(): Message {
    val number = value ?: 0.0
    val count = number.toInt()
    val bandLabel = band?.let { stringResource(it.labelRes) }.orEmpty()
    val people = names.joinToString(", ")
    return when (kind) {
        RouterCheckKind.LINE_DOWN -> message(R.string.router_check_line_down_title, R.string.router_check_line_down_body)

        RouterCheckKind.OPTICAL_POWER_OUT_OF_RANGE -> Message(
            stringResource(R.string.router_check_optical_range_title, RouterFormat.level(number)),
            stringResource(R.string.router_check_optical_range_body),
        )

        RouterCheckKind.OPTICAL_POWER_MARGINAL -> Message(
            stringResource(R.string.router_check_optical_marginal_title, RouterFormat.level(number)),
            stringResource(R.string.router_check_optical_marginal_body),
        )

        RouterCheckKind.DSL_LOW_SNR_MARGIN -> Message(
            stringResource(R.string.router_check_dsl_snr_title, RouterFormat.level(number)),
            stringResource(R.string.router_check_dsl_snr_body),
        )

        RouterCheckKind.BAND_5_GHZ_OFF -> message(R.string.router_check_5ghz_off_title, R.string.router_check_5ghz_off_body)

        RouterCheckKind.WIDE_2_4_GHZ_CHANNEL ->
            Message(stringResource(R.string.router_check_wide_24_title, count), stringResource(R.string.router_check_wide_24_body))

        RouterCheckKind.NARROW_5_GHZ_CHANNEL ->
            Message(stringResource(R.string.router_check_narrow_5_title, count), stringResource(R.string.router_check_narrow_5_body))

        RouterCheckKind.FIXED_CHANNEL -> Message(
            stringResource(R.string.router_check_fixed_channel_title, bandLabel, count),
            stringResource(R.string.router_check_fixed_channel_body),
        )

        RouterCheckKind.DFS_CHANNEL -> Message(
            stringResource(R.string.router_check_dfs_title, count),
            stringResource(R.string.router_check_dfs_body),
        )

        RouterCheckKind.LOW_TRANSMIT_POWER -> Message(
            stringResource(R.string.router_check_power_title, bandLabel, count),
            stringResource(R.string.router_check_power_body),
        )

        RouterCheckKind.LEGACY_802_11B -> message(R.string.router_check_legacy_b_title, R.string.router_check_legacy_b_body)

        RouterCheckKind.WEAK_CLIENTS -> Message(
            pluralStringResource(R.plurals.router_check_weak_title, count, count),
            stringResource(R.string.router_check_weak_body, people),
        )

        RouterCheckKind.CLOSE_CLIENTS_ON_2_4_GHZ -> Message(
            pluralStringResource(R.plurals.router_check_close_24_title, count, count),
            stringResource(R.string.router_check_close_24_body, people),
        )

        RouterCheckKind.MANY_CLIENTS -> Message(
            stringResource(R.string.router_check_many_title, count),
            stringResource(R.string.router_check_many_body),
        )

        RouterCheckKind.LONG_UPTIME -> Message(
            pluralStringResource(R.plurals.router_check_uptime_title, count, count),
            stringResource(R.string.router_check_uptime_body),
        )

        RouterCheckKind.ALL_GOOD -> message(R.string.router_check_all_good_title, R.string.router_check_all_good_body)
    }
}

private val RouterCheckSeverity.icon: ImageVector
    get() = when (this) {
        RouterCheckSeverity.PROBLEM -> Icons.Rounded.Error
        RouterCheckSeverity.WARNING -> Icons.Rounded.Warning
        RouterCheckSeverity.INFO -> Icons.Rounded.Info
        RouterCheckSeverity.GOOD -> Icons.Rounded.CheckCircle
    }

@Composable
private fun RouterCheckSeverity.color(): Color {
    val colors = WifiDoctorTheme.extendedColors
    return when (this) {
        RouterCheckSeverity.PROBLEM -> colors.congestionSevere
        RouterCheckSeverity.WARNING -> colors.congestionModerate
        RouterCheckSeverity.INFO -> colors.band5
        RouterCheckSeverity.GOOD -> colors.congestionLow
    }
}

private val RouterAccessType.labelRes: Int
    get() = when (this) {
        RouterAccessType.FIBRE -> R.string.router_line_fibre
        RouterAccessType.DSL -> R.string.router_line_dsl
        RouterAccessType.CABLE -> R.string.router_line_cable
        RouterAccessType.ETHERNET -> R.string.router_line_ethernet
    }

@Composable
private fun rateText(kbps: Long): String {
    val rate = RouterFormat.rate(kbps)
    return when (rate.unit) {
        RateUnit.KBPS -> stringResource(R.string.router_kbps, kbps.toInt())
        RateUnit.MBPS -> stringResource(R.string.router_mbps, rate.value)
        RateUnit.GBPS -> stringResource(R.string.router_gbps, rate.value)
    }
}

@Composable
private fun uptimeText(seconds: Long): String {
    val uptime = RouterFormat.uptime(seconds)
    return when {
        uptime.days > 0 -> stringResource(R.string.router_duration_days, uptime.days.toInt(), uptime.hours.toInt())
        uptime.hours > 0 -> stringResource(R.string.router_duration_hours, uptime.hours.toInt(), uptime.minutes.toInt())
        else -> stringResource(R.string.router_duration_minutes, uptime.minutes.toInt())
    }
}
