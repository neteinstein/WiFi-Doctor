package org.neteinstein.wifidoctor.feature.networks.detail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.neteinstein.wifidoctor.core.designsystem.component.Pill
import org.neteinstein.wifidoctor.core.designsystem.component.SectionHeader
import org.neteinstein.wifidoctor.core.designsystem.component.WifiDoctorCard
import org.neteinstein.wifidoctor.core.designsystem.theme.WifiDoctorTheme
import org.neteinstein.wifidoctor.core.designsystem.theme.tabularNumbers
import org.neteinstein.wifidoctor.core.model.AuthKeyManagement
import org.neteinstein.wifidoctor.core.model.BeaconElement
import org.neteinstein.wifidoctor.core.model.BeaconInfo
import org.neteinstein.wifidoctor.core.model.Cipher
import org.neteinstein.wifidoctor.core.model.ElementKind
import org.neteinstein.wifidoctor.core.model.ManagementFrameProtection
import org.neteinstein.wifidoctor.core.model.RoamingFeature
import org.neteinstein.wifidoctor.core.model.SignalAssessment
import org.neteinstein.wifidoctor.core.model.WifiNetwork
import org.neteinstein.wifidoctor.core.ui.R as CoreUiR
import org.neteinstein.wifidoctor.core.ui.color
import org.neteinstein.wifidoctor.core.ui.component.ActivityReadinessRow
import org.neteinstein.wifidoctor.core.ui.component.SnrSummary
import org.neteinstein.wifidoctor.core.ui.labelRes
import org.neteinstein.wifidoctor.feature.networks.R

private const val PERCENT = 100
private const val BUSY_UTILIZATION = 0.5f
private const val CROWDED_STATIONS = 20
private const val SLOW_BASIC_RATE_MBPS = 6f
private const val HEX_BYTES_PER_GROUP = 2

/** Readiness for calls, browsing and messages at this access point's signal, with the estimated SNR. */
@Composable
internal fun SignalQualityCard(assessment: SignalAssessment, isConnected: Boolean) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.network_detail_quality_title),
            subtitle = stringResource(if (isConnected) R.string.network_detail_quality_connected else R.string.network_detail_quality_scan),
        )
        Spacer(Modifier.height(12.dp))
        ActivityReadinessRow(assessment)
        Spacer(Modifier.height(12.dp))
        SnrSummary(assessment)
    }
}

/** Everything the access point says about itself in its beacon. */
@Composable
internal fun AccessPointCard(beacon: BeaconInfo) {
    val items = listOfNotNull(
        beacon.stationCount?.let { stringResource(R.string.network_detail_ap_clients) to "$it" },
        beacon.channelUtilization?.let {
            stringResource(R.string.network_detail_ap_busy) to stringResource(R.string.network_detail_percent, (it * PERCENT).roundToInt())
        },
        beacon.maxSpatialStreams?.let { stringResource(R.string.network_detail_ap_streams) to "$it×$it" },
        beacon.transmitPowerDbm?.let {
            stringResource(R.string.network_detail_ap_power) to
                stringResource(R.string.network_detail_dbm_value, it)
        },
        beacon.countryCode?.let { stringResource(R.string.network_detail_ap_country) to it },
        beacon.dtimPeriod?.let { stringResource(R.string.network_detail_ap_dtim) to "$it" },
        beacon.lowestBasicRateMbps?.let {
            stringResource(R.string.network_detail_ap_basic_rate) to
                stringResource(R.string.network_detail_mbps_decimal, it)
        },
        beacon.vendors.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.network_detail_ap_vendors) to it.joinToString() },
    )
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.network_detail_ap_title),
            subtitle = stringResource(R.string.network_detail_ap_subtitle),
        )
        Spacer(Modifier.height(12.dp))
        if (items.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items.forEach { (label, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            value,
                            style = MaterialTheme.typography.titleSmall.tabularNumbers,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        SecuritySection(beacon)
        Spacer(Modifier.height(16.dp))
        RoamingSection(beacon)
        Warnings(beacon)
    }
}

@Composable
private fun SecuritySection(beacon: BeaconInfo) {
    Column {
        Text(stringResource(R.string.network_detail_ap_security), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            beacon.authKeyManagement.sorted().forEach {
                Pill(text = stringResource(it.labelRes), color = MaterialTheme.colorScheme.primary)
            }
            (beacon.pairwiseCiphers.sorted() + listOfNotNull(beacon.groupCipher).filterNot { it in beacon.pairwiseCiphers })
                .forEach { cipher ->
                    val legacy = cipher == Cipher.TKIP || cipher == Cipher.WEP
                    Pill(
                        text = stringResource(cipher.labelRes),
                        color = if (legacy) WifiDoctorTheme.extendedColors.congestionSevere else MaterialTheme.colorScheme.tertiary,
                    )
                }
            beacon.managementFrameProtection?.let { pmf ->
                Pill(
                    text = stringResource(pmf.labelRes),
                    color = if (pmf ==
                        ManagementFrameProtection.OFF
                    ) {
                        MaterialTheme.colorScheme.outline
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                )
            }
        }
    }
}

@Composable
private fun RoamingSection(beacon: BeaconInfo) {
    Column {
        Text(stringResource(R.string.network_detail_ap_roaming), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            RoamingFeature.entries.forEach { feature -> Feature(stringResource(feature.labelRes), feature in beacon.roaming) }
            Feature(stringResource(R.string.network_detail_ap_wmm), beacon.hasWmm)
            Feature(stringResource(R.string.network_detail_ap_mlo), beacon.isMultiLink)
        }
    }
}

@Composable
private fun Feature(label: String, supported: Boolean) {
    val color = if (supported) WifiDoctorTheme.extendedColors.congestionLow else MaterialTheme.colorScheme.outline
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (supported) Icons.Rounded.Check else Icons.Rounded.Close,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (supported) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** What a careful owner would change, read from the beacon. */
@Composable
private fun Warnings(beacon: BeaconInfo) {
    val warnings = listOfNotNull(
        stringResource(R.string.network_detail_warn_wps).takeIf { beacon.hasWps },
        stringResource(R.string.network_detail_warn_legacy_cipher).takeIf { beacon.usesLegacyCipher },
        stringResource(R.string.network_detail_warn_transition).takeIf { beacon.isTransitionMode },
        stringResource(R.string.network_detail_warn_no_pmf).takeIf {
            beacon.managementFrameProtection == ManagementFrameProtection.OFF && AuthKeyManagement.SAE !in beacon.authKeyManagement
        },
        beacon.lowestBasicRateMbps?.takeIf {
            it < SLOW_BASIC_RATE_MBPS
        }?.let { stringResource(R.string.network_detail_warn_basic_rate, it) },
        beacon.channelUtilization?.takeIf { it >= BUSY_UTILIZATION }?.let {
            stringResource(R.string.network_detail_warn_busy, (it * PERCENT).roundToInt())
        },
        beacon.stationCount?.takeIf { it >= CROWDED_STATIONS }?.let { pluralStringResource(R.plurals.network_detail_warn_crowded, it, it) },
    )
    if (warnings.isEmpty()) return
    Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HorizontalDivider(Modifier.padding(bottom = 2.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        warnings.forEach { text ->
            Row {
                Icon(
                    Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = WifiDoctorTheme.extendedColors.congestionHigh,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The router's other bands, mesh nodes and extenders: same name, other access points. */
@Composable
internal fun SameNameCard(networks: List<WifiNetwork>) {
    WifiDoctorCard(contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.network_detail_same_name_title),
            subtitle = pluralStringResource(R.plurals.network_detail_same_name_subtitle, networks.size, networks.size),
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            networks.forEach { other ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(other.band.color(), CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(other.bssid, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace))
                        Text(
                            stringResource(
                                R.string.network_detail_same_name_line,
                                stringResource(other.band.labelRes),
                                other.channel,
                                other.channelWidth.totalWidthMhz,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        stringResource(CoreUiR.string.core_ui_dbm, other.rssiDbm),
                        style = MaterialTheme.typography.labelLarge.tabularNumbers,
                        color = other.signalStrength.color(),
                    )
                }
            }
        }
    }
}

/** The beacon's raw information elements, for the curious: ID, name, length and bytes. */
@Composable
internal fun FrameInspectorCard(elements: List<BeaconElement>) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    WifiDoctorCard(modifier = Modifier.animateContentSize(), contentPadding = 16.dp) {
        SectionHeader(
            title = stringResource(R.string.network_detail_frames_title),
            subtitle = pluralStringResource(
                R.plurals.network_detail_frames_subtitle,
                elements.size,
                elements.size,
                elements.sumOf {
                    it.length
                },
            ),
            trailing = {
                TextButton(onClick = { expanded = !expanded }) {
                    Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(if (expanded) R.string.network_detail_frames_hide else R.string.network_detail_frames_show))
                }
            },
        )
        AnimatedVisibility(visible = expanded) {
            SelectionContainer {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    elements.forEach { element -> ElementRow(element) }
                }
            }
        }
    }
}

@Composable
private fun ElementRow(element: BeaconElement) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                element.extensionId?.let { stringResource(R.string.network_detail_frames_ext_id, element.id, it) }
                    ?: stringResource(R.string.network_detail_frames_id, element.id),
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(8.dp))
            Text(stringResource(element.kind.labelRes), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                pluralStringResource(R.plurals.network_detail_frames_bytes, element.length, element.length),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (element.hex.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                element.hex.chunked(HEX_BYTES_PER_GROUP).joinToString(" "),
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal val AuthKeyManagement.labelRes: Int
    get() = when (this) {
        AuthKeyManagement.PSK -> R.string.network_detail_akm_psk
        AuthKeyManagement.SAE -> R.string.network_detail_akm_sae
        AuthKeyManagement.EAP -> R.string.network_detail_akm_eap
        AuthKeyManagement.OWE -> R.string.network_detail_akm_owe
        AuthKeyManagement.FAST_TRANSITION -> R.string.network_detail_akm_ft
        AuthKeyManagement.OTHER -> R.string.network_detail_akm_other
    }

internal val Cipher.labelRes: Int
    get() = when (this) {
        Cipher.WEP -> R.string.network_detail_cipher_wep
        Cipher.TKIP -> R.string.network_detail_cipher_tkip
        Cipher.CCMP -> R.string.network_detail_cipher_ccmp
        Cipher.GCMP -> R.string.network_detail_cipher_gcmp
        Cipher.CCMP_256 -> R.string.network_detail_cipher_ccmp_256
        Cipher.GCMP_256 -> R.string.network_detail_cipher_gcmp_256
        Cipher.OTHER -> R.string.network_detail_cipher_other
    }

internal val ManagementFrameProtection.labelRes: Int
    get() = when (this) {
        ManagementFrameProtection.OFF -> R.string.network_detail_pmf_off
        ManagementFrameProtection.OPTIONAL -> R.string.network_detail_pmf_optional
        ManagementFrameProtection.REQUIRED -> R.string.network_detail_pmf_required
    }

internal val RoamingFeature.labelRes: Int
    get() = when (this) {
        RoamingFeature.NEIGHBOR_REPORTS -> R.string.network_detail_roaming_k
        RoamingFeature.BSS_TRANSITION -> R.string.network_detail_roaming_v
        RoamingFeature.FAST_TRANSITION -> R.string.network_detail_roaming_r
    }

internal val ElementKind.labelRes: Int
    get() = when (this) {
        ElementKind.SSID -> R.string.network_detail_ie_ssid
        ElementKind.SUPPORTED_RATES -> R.string.network_detail_ie_rates
        ElementKind.DS_PARAMETERS -> R.string.network_detail_ie_ds
        ElementKind.TIM -> R.string.network_detail_ie_tim
        ElementKind.COUNTRY -> R.string.network_detail_ie_country
        ElementKind.BSS_LOAD -> R.string.network_detail_ie_bss_load
        ElementKind.POWER_CONSTRAINT -> R.string.network_detail_ie_power_constraint
        ElementKind.TPC_REPORT -> R.string.network_detail_ie_tpc
        ElementKind.HT_CAPABILITIES -> R.string.network_detail_ie_ht_caps
        ElementKind.RSN -> R.string.network_detail_ie_rsn
        ElementKind.EXTENDED_RATES -> R.string.network_detail_ie_ext_rates
        ElementKind.MOBILITY_DOMAIN -> R.string.network_detail_ie_mobility
        ElementKind.HT_OPERATION -> R.string.network_detail_ie_ht_op
        ElementKind.RM_CAPABILITIES -> R.string.network_detail_ie_rm
        ElementKind.EXTENDED_CAPABILITIES -> R.string.network_detail_ie_ext_caps
        ElementKind.VHT_CAPABILITIES -> R.string.network_detail_ie_vht_caps
        ElementKind.VHT_OPERATION -> R.string.network_detail_ie_vht_op
        ElementKind.TRANSMIT_POWER_ENVELOPE -> R.string.network_detail_ie_tpe
        ElementKind.VENDOR_SPECIFIC -> R.string.network_detail_ie_vendor
        ElementKind.HE_CAPABILITIES -> R.string.network_detail_ie_he_caps
        ElementKind.HE_OPERATION -> R.string.network_detail_ie_he_op
        ElementKind.EHT_OPERATION -> R.string.network_detail_ie_eht_op
        ElementKind.MULTI_LINK -> R.string.network_detail_ie_mlo
        ElementKind.EHT_CAPABILITIES -> R.string.network_detail_ie_eht_caps
        ElementKind.OTHER -> R.string.network_detail_ie_other
    }
