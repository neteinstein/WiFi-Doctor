package org.neteinstein.wifidoctor.core.data.router.huawei

/**
 * Pages as Huawei ONT firmware serves them: data as JavaScript constructor calls whose strings escape
 * every non-alphanumeric character as `\xNN`. Addresses and names are made up.
 */
internal object HuaweiFixtures {
    /** `WlanBasic.asp`: two 2.4 GHz SSIDs (one off), one 5 GHz. Holds a Wi-Fi key, as the real page does. */
    val WLAN_BASIC = """
        <script language="JavaScript" type="text/javascript">
        function stWlanWifi(domain,name,enable,ssid,mode,channel,power,Country,AutoChannelEnable,channelWidth)
        {
            this.domain = domain;
        }
        var WpaKey = 'not\x2dused\x2dby\x2dthe\x2dapp';
        var WlanWifiArr = new Array(new stWlanWifi("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e1","ath0","1","Casa","11bgn","6","100","PT","1","0"),new stWlanWifi("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e2","ath1","0","Convidados","11bgn","6","100","PT","1","0"),new stWlanWifi("InternetGatewayDevice\x2eLANDevice\x2e1\x2eWLANConfiguration\x2e5","ath4","1","Casa\x2d5G","11a\x2fn\x2fac\x2fax","100","60","PT","0","3"),null);
        </script>
    """.trimIndent()

    /** `GetLanUserDevInfo.asp`, without the constructor's declaration (the fallback field order applies). */
    val LAN_USER_DEVICES = """
        var UserDevinfo = new Array(
        new USERDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eX_HW_UserDev\x2e1","192\x2e168\x2e1\x2e10","a0\x3ab1\x3ac2\x3ad3\x3ae4\x3af5","SSID5","DHCP","","Online","WIFI","00\x3a12\x3a00","Pixel\x2d9","1","1","phone","","",""),
        new USERDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eX_HW_UserDev\x2e2","192\x2e168\x2e1\x2e11","a0\x3ab1\x3ac2\x3ad3\x3ae4\x3a01","SSID1","DHCP","","Offline","WIFI","","tv","1","1","","Living\x20room\x20TV","",""),
        new USERDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eX_HW_UserDev\x2e3","192\x2e168\x2e1\x2e11","A0\x3aB1\x3aC2\x3aD3\x3aE4\x3a01","SSID2","DHCP","","Online","WIFI","01\x3a00\x3a00","tv","1","1","","Living\x20room\x20TV","",""),
        new USERDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eX_HW_UserDev\x2e4","192\x2e168\x2e1\x2e2","a0\x3ab1\x3ac2\x3ad3\x3ae4\x3a02","LAN1","Static","","Online","ETH","","nas","1","1","","","",""),
        new USERDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eX_HW_UserDev\x2e5","192\x2e168\x2e1\x2e3","a0\x3ab1\x3ac2\x3ad3\x3ae4\x3a03","","DHCP","","Online","","","\x2d\x2d","1","1","","","",""),
        new USERDevice("InternetGatewayDevice\x2eLANDevice\x2e1\x2eX_HW_UserDev\x2e6","","\x2d\x2d","SSID1","DHCP","","Online","WIFI","","ghost","1","1","","","",""),
        null);
    """.trimIndent()

    /** Vodafone's `getLanUserDevInfo_ptvdf.asp`: its own declaration, another order, `USERDeviceNew`. */
    val VODAFONE_USER_DEVICES = """
        function USERDeviceNew(Domain,MacAddr,IpAddr,HostName,DevStatus,PortType,Port,UserDevAlias)
        { this.Domain = Domain; }
        var UserDevinfo = new Array(new USERDeviceNew("d1","a0\x3ab1\x3ac2\x3ad3\x3ae4\x3a07","192\x2e168\x2e1\x2e40","laptop","Online","WIFI","SSID6",""),null);
    """.trimIndent()

    /** Vodafone's `Status_ptvdf.asp`. */
    val VODAFONE_STATUS = """
        function stDeviceInfo(domain,SerialNumber,HardwareVersion,SoftwareVersion,Description,UpTime)
        { this.domain = domain; }
        var deviceInfos = new Array(new stDeviceInfo("InternetGatewayDevice\x2eDeviceInfo","4857544300000000","1A2B\x2eA","V5R020C10S230","EchoLife\x20HG8247X6\x2d8N\x20GPON\x20Terminal","278400"),null);
    """.trimIndent()

    /** The generic `deviceinfo.asp`, uptime in a separate variable. */
    val DEVICE_INFO = """
        var deviceInfos = new Array(new stDeviceInfo("InternetGatewayDevice\x2eDeviceInfo","4857544300000001","15AD\x2eA","V3R017C10S120","HG8245H","","2019\x2d01\x2d01","00\x3a00\x3a00\x3a00\x3a00\x3a00","EchoLife\x20HG8245H","Huawei"),null);
        var dev_uptime = '86400';
    """.trimIndent()

    /** Vodafone's `newvdfopticinfo.asp`: declared fields, loss of signal included. */
    val VODAFONE_OPTIC = """
        function stOpticInfo(domain,transOpticPower,revOpticPower,voltage,temperature,bias,LosStatus)
        { this.domain = domain; }
        var opticInfos = new Array(new stOpticInfo("InternetGatewayDevice\x2eX_HW_DEBUG\x2eAMP\x2eOptic","2\x2e31","\x2d19\x2e52","3280","45","12","0"),null);
    """.trimIndent()

    /** The generic `opticinfo.asp`: no declaration, loss of signal fifteenth. */
    val OPTIC = """
        var opticInfos = new Array(new stOpticInfo("InternetGatewayDevice\x2eX_HW_DEBUG\x2eAMP\x2eOptic","1\x2e90","\x2d\x2d","3300","40","10","a","b","c","d","e","f","g","h","1"),null);
    """.trimIndent()
}
