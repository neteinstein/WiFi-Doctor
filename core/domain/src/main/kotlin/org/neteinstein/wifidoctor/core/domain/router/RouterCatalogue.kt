package org.neteinstein.wifidoctor.core.domain.router

import org.neteinstein.wifidoctor.core.model.InternetProvider
import org.neteinstein.wifidoctor.core.model.RouterFamily
import org.neteinstein.wifidoctor.core.model.RouterModel
import org.neteinstein.wifidoctor.core.model.RouterScheme

/**
 * Routers the Portuguese providers ship, newest first, as found in public sources (manuals, provider
 * pages, open-source clients and forum threads; see `docs/router-support.md`). Models whose protocol
 * no open-source client confirms on that exact model are marked [RouterModel.isProtocolConfirmed]
 * `false`: the app tries its family's protocol and says so.
 */
object RouterCatalogue {
    private const val MEO_ADDRESS = "192.168.1.254"
    private const val VODAFONE_ADDRESS = "192.168.1.1"
    private const val NOS_ADDRESS = "192.168.1.1"

    val models: List<RouterModel> = listOf(
        // MEO: Altice Labs FiberGateways. Their web login is undocumented; the Telnet command line with the
        // same login is what open-source clients use (queimadus/fgw_router, goncalox/fibergateway-phone-detector).
        RouterModel(
            id = "meo-fibergateway-wifi6",
            provider = InternetProvider.MEO,
            name = "FiberGateway Wi-Fi 6",
            hardware = "Altice Labs GR141DG",
            family = RouterFamily.ALTICE_TELNET,
            defaultAddress = MEO_ADDRESS,
            passwordOnLabel = true,
        ),
        RouterModel(
            id = "meo-fibergateway",
            provider = InternetProvider.MEO,
            name = "FiberGateway",
            hardware = "Altice Labs GR241AG",
            family = RouterFamily.ALTICE_TELNET,
            defaultAddress = MEO_ADDRESS,
            defaultUsername = "meo",
        ),
        RouterModel(
            id = "meo-fiber-x7",
            provider = InternetProvider.MEO,
            name = "Fiber X7 (Wi-Fi 7)",
            hardware = "Altice Labs",
            family = RouterFamily.ALTICE_TELNET,
            defaultAddress = MEO_ADDRESS,
            passwordOnLabel = true,
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "meo-tg784n",
            provider = InternetProvider.MEO,
            name = "Router ADSL",
            hardware = "Technicolor TG784n",
            family = RouterFamily.UNSUPPORTED,
            defaultAddress = MEO_ADDRESS,
        ),

        // Vodafone: Huawei ONTs; the Wi-Fi 6 model is confirmed by davidmarqu3s/ha-huawei-hg8247 and
        // ivandrofly/vodafone-router (HTTPS with a self-signed certificate, user "vodafone").
        RouterModel(
            id = "vodafone-smart-router-wifi7",
            provider = InternetProvider.VODAFONE,
            name = "Smart Router Wi-Fi 7",
            hardware = "Huawei HG8247B7-8N",
            family = RouterFamily.HUAWEI_ONT,
            defaultAddress = VODAFONE_ADDRESS,
            defaultUsername = "vodafone",
            passwordOnLabel = true,
            schemes = listOf(RouterScheme.HTTPS, RouterScheme.HTTP),
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "vodafone-smart-router-wifi6",
            provider = InternetProvider.VODAFONE,
            name = "Smart Router Wi-Fi 6",
            hardware = "Huawei HG8247X6-8N",
            family = RouterFamily.HUAWEI_ONT,
            defaultAddress = VODAFONE_ADDRESS,
            defaultUsername = "vodafone",
            passwordOnLabel = true,
            schemes = listOf(RouterScheme.HTTPS, RouterScheme.HTTP),
        ),
        RouterModel(
            id = "vodafone-smart-router-3",
            provider = InternetProvider.VODAFONE,
            name = "Smart Router 3.0",
            hardware = "Sagemcom F@st 5657",
            family = RouterFamily.SAGEMCOM_JSON,
            defaultAddress = VODAFONE_ADDRESS,
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "vodafone-smart-router-2",
            provider = InternetProvider.VODAFONE,
            name = "Smart Router 2.0",
            hardware = "Huawei HS8247W",
            family = RouterFamily.HUAWEI_ONT,
            defaultAddress = VODAFONE_ADDRESS,
            defaultUsername = "vodafone",
            passwordOnLabel = true,
            schemes = listOf(RouterScheme.HTTPS, RouterScheme.HTTP),
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "vodafone-smart-router-1",
            provider = InternetProvider.VODAFONE,
            name = "Smart Router 1.0",
            hardware = "Huawei HG8247Q",
            family = RouterFamily.HUAWEI_ONT,
            defaultAddress = VODAFONE_ADDRESS,
            defaultUsername = "vodafone",
            schemes = listOf(RouterScheme.HTTPS, RouterScheme.HTTP),
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "vodafone-router-fibra",
            provider = InternetProvider.VODAFONE,
            name = "Router Fibra",
            hardware = "Huawei HG8247H",
            family = RouterFamily.HUAWEI_ONT,
            defaultAddress = VODAFONE_ADDRESS,
            defaultUsername = "vodafone",
            schemes = listOf(RouterScheme.HTTPS, RouterScheme.HTTP),
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "vodafone-ultra-hub",
            provider = InternetProvider.VODAFONE,
            name = "Ultra Hub Wi-Fi 7",
            hardware = "",
            family = RouterFamily.UNSUPPORTED,
            defaultAddress = VODAFONE_ADDRESS,
        ),

        // NOS: Sagemcom F@st fibre units speak the JSON-req API of iMicknl/python-sagemcom-api (confirmed on
        // the F@st 5657 with other providers' firmware, not on NOS's). Hitron cable units are not supported yet.
        RouterModel(
            id = "nos-giga-router-wifi6-fibre",
            provider = InternetProvider.NOS,
            name = "Giga Router Wi-Fi 6 (fibra)",
            hardware = "Sagemcom F@st 5670",
            family = RouterFamily.SAGEMCOM_JSON,
            defaultAddress = NOS_ADDRESS,
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "nos-giga-router-5-fibre",
            provider = InternetProvider.NOS,
            name = "Giga Router 5.0 (fibra)",
            hardware = "Sagemcom F@st 5657",
            family = RouterFamily.SAGEMCOM_JSON,
            defaultAddress = NOS_ADDRESS,
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "nos-router-10g",
            provider = InternetProvider.NOS,
            name = "Router 10 Gbps",
            hardware = "Sagemcom F@st 5684 RF",
            family = RouterFamily.SAGEMCOM_JSON,
            defaultAddress = NOS_ADDRESS,
            isProtocolConfirmed = false,
        ),
        RouterModel(
            id = "nos-giga-router-cable",
            provider = InternetProvider.NOS,
            name = "Giga Router (cabo)",
            hardware = "Hitron / Askey",
            family = RouterFamily.UNSUPPORTED,
            defaultAddress = NOS_ADDRESS,
        ),
        RouterModel(
            id = "nos-router-3",
            provider = InternetProvider.NOS,
            name = "Router 3.0 (cabo)",
            hardware = "Hitron CVE-30360",
            family = RouterFamily.UNSUPPORTED,
            defaultAddress = NOS_ADDRESS,
        ),
        RouterModel(
            id = "nos-power-router",
            provider = InternetProvider.NOS,
            name = "Power Router",
            hardware = "",
            family = RouterFamily.UNSUPPORTED,
        ),
    )

    fun find(id: String): RouterModel? = models.firstOrNull { it.id == id }
}
