package org.neteinstein.wifidoctor.core.data.router.sagemcom

/**
 * JSON-req and REST replies shaped like a Sagemcom F@st 5670's (TR-181), from the reference client's
 * test data and the field names it reads. Values are made up.
 */
internal object SagemcomFixtures {
    const val SESSION_ID = 1234567L
    const val SERVER_NONCE = "2618475920"

    const val LOGIN_OK = """{"reply":{"uid":0,"id":0,"error":{"code":16777216,"description":"XMO_REQUEST_NO_ERR"},
        "actions":[{"uid":1,"id":0,"error":{"code":16777216,"description":"XMO_NO_ERR"},
        "callbacks":[{"uid":1,"result":{"code":16777216,"description":"XMO_NO_ERR"},"xpath":"Device",
        "parameters":{"id":1234567,"nonce":"2618475920"}}]}],"events":[]}}"""

    /** A wrong password: the request itself is refused. */
    const val LOGIN_WRONG = """{"reply":{"uid":0,"id":0,"error":{"code":16777223,"description":"XMO_AUTHENTICATION_ERR"},
        "actions":[]}}"""

    fun replyError(description: String) = """{"reply":{"uid":0,"id":0,"error":{"code":1,"description":"$description"},"actions":[]}}"""

    /** The request goes through but the login action fails. */
    fun loginActionError(description: String) = """{"reply":{"uid":0,"id":0,
        "error":{"code":16777238,"description":"XMO_REQUEST_ACTION_ERR"},
        "actions":[{"uid":1,"id":0,"error":{"code":1,"description":"$description"},"callbacks":[]}]}}"""

    /** One `getValue` action that returned [value] (JSON). */
    private fun value(id: Int, value: String) = """{"uid":${id + 1},"id":$id,"error":{"code":16777216,"description":"XMO_NO_ERR"},
        "callbacks":[{"uid":1,"result":{"code":16777216,"description":"XMO_NO_ERR"},"parameters":{"value":$value}}]}"""

    /** One `getValue` action for a path this firmware does not have. */
    private fun missing(id: Int) = """{"uid":${id + 1},"id":$id,
        "error":{"code":16777221,"description":"XMO_UNKNOWN_PATH_ERR"},"callbacks":[]}"""

    const val DEVICE_INFO = """{"DeviceInfo":{"Manufacturer":"Sagemcom","ModelName":"F@ST5670","ModelNumber":"FAST5670_NOS",
        "ProductClass":"FAST5670","SoftwareVersion":"SGNT10002020","UpTime":356400}}"""

    const val HOSTS = """[
        {"uid":1,"Alias":"HOST1","PhysAddress":"aa:bb:cc:00:00:01","IPAddress":"192.168.1.10","HostName":"pixel",
         "UserFriendlyName":"Pixel 9","InterfaceType":"WiFi","Layer1Interface":"Device/WiFi/SSIDs/SSID[Alias='WL_PRIV5']","Active":true},
        {"uid":2,"PhysAddress":"aa:bb:cc:00:00:02","IPAddress":"192.168.1.11","HostName":"tv","InterfaceType":"WiFi",
         "Layer1Interface":"Device/WiFi/SSIDs/SSID[@uid='1']","Active":true},
        {"uid":3,"PhysAddress":"aa:bb:cc:00:00:03","IPAddress":"192.168.1.2","HostName":"nas","InterfaceType":"Ethernet",
         "Layer1Interface":"Device/Ethernet/Interfaces/Interface[@uid='1']","Active":true},
        {"uid":4,"PhysAddress":"aa:bb:cc:00:00:04","IPAddress":"192.168.1.30","UserHostName":"old-tablet","InterfaceType":"",
         "Layer1Interface":"Device/WiFi/SSIDs/SSID[@uid='1']","Active":false},
        {"uid":5,"PhysAddress":"aa:bb:cc:00:00:05","Layer1Interface":""}
    ]"""

    const val RADIOS = """[
        {"uid":1,"Alias":"RADIO2G4","Enable":true,"OperatingFrequencyBand":"2.4GHz","Channel":6,"AutoChannelEnable":true,
         "OperatingChannelBandwidth":"Auto","CurrentOperatingChannelBandwidth":"20MHz","TransmitPower":-1,"OperatingStandards":"b,g,n,ax"},
        {"uid":2,"Alias":"RADIO5G","Enable":"1","OperatingFrequencyBand":"5GHz","Channel":"100","AutoChannelEnable":false,
         "OperatingChannelBandwidth":"80MHz","TransmitPower":60,"OperatingStandards":"a/n/ac/ax"},
        {"uid":3,"Enable":false,"OperatingFrequencyBand":"6GHz","Channel":0,"OperatingChannelBandwidth":"20/40MHz"}
    ]"""

    const val SSIDS = """[
        {"uid":1,"Alias":"WL_PRIV","SSID":"Casa","LowerLayers":"Device/WiFi/Radios/Radio[@uid='1']"},
        {"uid":2,"Alias":"WL_PRIV5","SSID":"Casa-5G","LowerLayers":"Device.WiFi.Radio.2"},
        {"uid":3,"Alias":"WL_GUEST","SSID":"Casa-Guest","LowerLayers":"Device/WiFi/Radios/Radio[Alias='RADIO2G4']"},
        {"uid":4,"Alias":"WL_HIDDEN","SSID":"  ","LowerLayers":"Device/WiFi/Radios/Radio[@uid='1']"},
        {"uid":5,"Alias":"WL_PRIV_COPY","SSID":"Casa","LowerLayers":"Device/WiFi/Radios/Radio[@uid='1']"}
    ]"""

    const val ACCESS_POINTS = """[
        {"uid":1,"SSIDReference":"Device/WiFi/SSIDs/SSID[@uid='1']","AssociatedDevices":[
            {"MACAddress":"aa:bb:cc:00:00:02","SignalStrength":-52,"LastDataDownlinkRate":72000,"LastDataUplinkRate":65000,"Active":true},
            {"MACAddress":"aa:bb:cc:00:00:09","SignalStrength":-60,"Active":false},
            {"SignalStrength":-70}
        ]},
        {"uid":2,"SSIDReference":"Device/WiFi/SSIDs/SSID[Alias='WL_PRIV5']","AssociatedDevices":[
            {"MACAddress":"AA:BB:CC:00:00:01","SignalStrength":0,"LastDataDownlinkRate":1200000,"LastDataUplinkRate":0}
        ]}
    ]"""

    const val OPTICAL = """[{"uid":1,"Enable":true,"Status":"Up","OpticalSignalLevel":-19400,"TransmitOpticalLevel":2300}]"""

    /** The reply to the eight `getValue` actions of [SagemcomMapper.XPATHS]: a fibre router without DSL. */
    val READ_FIBRE = """{"reply":{"uid":0,"id":1,"error":{"code":16777238,"description":"XMO_REQUEST_ACTION_ERR"},"actions":[
        ${value(0, DEVICE_INFO)},
        ${value(1, HOSTS)},
        ${value(2, RADIOS)},
        ${value(3, SSIDS)},
        ${value(4, ACCESS_POINTS)},
        ${value(5, OPTICAL)},
        ${missing(6)},
        ${missing(7)}
    ]}}"""

    /** Every path unknown: not a firmware this client can read. */
    val READ_NOTHING = """{"reply":{"uid":0,"id":1,"error":{"code":16777238,"description":"XMO_REQUEST_ACTION_ERR"},"actions":[
        ${(0..7).joinToString(",") { missing(it) }}
    ]}}"""

    const val INVALID_SESSION = """{"reply":{"uid":0,"id":1,
        "error":{"code":16777219,"description":"XMO_INVALID_SESSION_ERR"},"actions":[]}}"""

    const val REST_DEVICE = """[{"device":{"modelname":"F@ST5670","running":{"version":"SGNT10003030"},"uptime":"7200"}}]"""

    const val REST_HOME = """[{
        "wirelessListDevice":[{"macAddress":"aa:bb:cc:00:00:01","ipAddress":"192.168.1.10","friendlyname":"Pixel 9"}],
        "ethernetListDevice":[{"mac_address":"aa:bb:cc:00:00:03","ip_address":"192.168.1.2","hostname":"nas","active":false}]}]"""

    const val REST_HOME_WITHOUT_LISTS = """[{"status":"ok"}]"""

    const val REST_HOSTS = """{"hosts":[
        {"phys_address":"aa:bb:cc:00:00:01","ip_address":"192.168.1.10","user_host_name":"Pixel 9","interface_type":"WiFi 5GHz"},
        {"phys_address":"aa:bb:cc:00:00:03","host_name":"nas","interfaceType":"Ethernet","isActive":"false"},
        {"name":"printer","connection_type":"LAN"},
        {"type":"usb"}
    ]}"""
}
