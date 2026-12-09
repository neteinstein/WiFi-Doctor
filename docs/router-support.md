# Router support

"Your router" (`feature/router`) logs in to the router's own admin interface on the local network
and shows what Android cannot see by itself: every client with its band, signal and rate, the Wi-Fi
settings, the fibre or DSL line and the router's uptime and firmware. It is opt-in and works with the
routers MEO, Vodafone and NOS ship in Portugal.

This page records what we know about those routers and how each login works, with sources, so the
next person can extend it without redoing the research. Nothing here was tested against a real router
during development: the protocols come from the open-source clients cited below and are covered by
unit tests on fixture responses. **Untested** in the app marks a model whose protocol is inferred
rather than read from a client that targets it.

## Models

Defaults are what the operator ships; the app pre-fills them and the user can change the address
(it must stay inside the Wi-Fi subnet). "–" in the User column means the app pre-fills nothing. No default password is recorded anywhere in the app or here.

| Operator | Customer name | Hardware | Address | User | Protocol (`RouterFamily`) | Status |
|---|---|---|---|---|---|---|
| MEO | FiberGateway Wi-Fi 6 | Altice Labs GR141DG | 192.168.1.254 | on the label | Telnet CLI (`ALTICE_TELNET`) | Supported |
| MEO | FiberGateway | Altice Labs GR241AG | 192.168.1.254 | `meo` | Telnet CLI | Supported |
| MEO | Fiber X7 (Wi-Fi 7) | Altice Labs, unpublished | 192.168.1.254 | on the label | Telnet CLI | Untested |
| MEO | ADSL router | Technicolor TG784n | – | – | – | Not supported |
| Vodafone | Smart Router Wi-Fi 7 | Huawei HG8247B7-8N | 192.168.1.1 | `vodafone` | Huawei ONT web (`HUAWEI_ONT`) | Untested |
| Vodafone | Smart Router Wi-Fi 6 | Huawei HG8247X6-8N | 192.168.1.1 | `vodafone` | Huawei ONT web | Supported |
| Vodafone | Smart Router 2.0 | Huawei HS8247W | 192.168.1.1 | `vodafone` | Huawei ONT web | Supported |
| Vodafone | Smart Router 1.0 | Huawei HG8247Q | 192.168.1.1 | `vodafone` | Huawei ONT web | Supported |
| Vodafone | Router Fibra | Huawei HG8247H | 192.168.1.1 | `vodafone` | Huawei ONT web | Supported |
| Vodafone | Smart Router 3.0 | Sagemcom F@st 5657 | 192.168.1.1 | – | Sagemcom JSON-req (`SAGEMCOM_JSON`) | Untested |
| Vodafone | Ultra Hub Wi-Fi 7 | unknown (maybe Sercomm) | – | – | – | Not supported |
| NOS | Giga Router Wi-Fi 6 (fibre) | Sagemcom F@st 5670 | 192.168.1.1 | – | Sagemcom JSON-req | Untested |
| NOS | Giga Router 5.0 (fibre) | Sagemcom F@st 5657 | 192.168.1.1 | – | Sagemcom JSON-req | Untested |
| NOS | Router 10 Gbps | Sagemcom F@st 5684 RF | 192.168.1.1 | – | Sagemcom JSON-req | Untested |
| NOS | Giga Router (cable) | Hitron / Askey | – | – | – | Not supported |
| NOS | Router 3.0 | Hitron CVE-30360 | – | – | – | Not supported |
| NOS | Power Router | Hitron (cloud-managed) | – | – | – | Not supported |

The catalogue lives in `core/domain/.../router/RouterCatalogue.kt`. Adding a model that speaks a known
protocol is one entry there.

## Protocols

All traffic goes over the Wi-Fi network's own socket factory, only to the gateway or an address in the
Wi-Fi subnet (`RouterAddressPolicy`), with Android 17's local network permission. HTTP is spoken over
plain sockets (`RouterHttpClient`), because the platform blocks cleartext `HttpURLConnection` and the
Huawei token is tied to the TCP connection.

### Huawei ONT web login (Vodafone)

Source: [ha-huawei-hg8247](https://github.com/davidmarqu3s/ha-huawei-hg8247) (Vodafone PT) and
[onu-app](https://github.com/mtgofa/onu-app) (Kotlin, HG8145V5).

1. `POST /asp/GetRandCount.asp` returns a token (strip a UTF-8 BOM).
2. On the same connection, `POST /login.cgi` with `UserName`, `PassWord` = base64(password),
   `Language=english`, `x.X_HW_Token`, and the cookie `Cookie=body:Language:english:id=-1`.
3. Success sets `Cookie=sid=…`. Otherwise `GET /` tells why: `var LockLeftTime = '<n>'` (locked out),
   `var FailStat = '1'` (wrong password), or a login form (another admin session is open).
4. Pages, each with a fallback path for other firmwares:
   - `html/amp/wlanbasic/WlanBasic.asp`: `stWlanWifi(...)` per SSID (channel, width, power, mode).
     The page also carries the Wi-Fi keys: the app parses the radio settings and drops the page.
   - `html/bbsp/common/GetLanUserDevInfo.asp` (POST), else `getLanUserDevInfo_ptvdf.asp`: clients.
   - `html/bbsp/status/Status_ptvdf.asp` or `html/ssmp/deviceinfo/deviceinfo.asp`: model, firmware,
     uptime.
   - `newvdfopticinfo.asp`, else `opticinfo.asp`: optical Tx/Rx and loss of signal.
5. `POST /logout.cgi?RequestFile=html/logout.html`.

The router allows one admin session at a time, so the app logs in, reads and logs out on every
refresh (every 30 s while the screen is open). It tries HTTPS (self-signed) first and falls back to
HTTP only when HTTPS does not answer and no certificate is pinned yet.

### Sagemcom F@st JSON-req (NOS, Vodafone Smart Router 3.0)

Source: [python-sagemcom-api](https://github.com/iMicknl/python-sagemcom-api) (behind Home Assistant's
`sagemcom_fast`), [sagemcom-dashboard](https://github.com/rotab24/sagemcom-dashboard),
[gladys-sagemcom](https://github.com/guim31/gladys-sagemcom).

- `POST /cgi/json-req`, form field `req` holding the JSON request.
- `logIn` with `authKey = H(H(user:nonce:H(password)):requestId:cnonce:JSON:/cgi/json-req)`, H being
  MD5 or SHA-512 depending on firmware (the app tries MD5, then SHA-512). The reply's `id` and `nonce`
  become the session id and server nonce; every later request increments the request id.
- One `getValue` batch reads TR-181 paths: `Device/DeviceInfo`, `Device/Hosts/Hosts`,
  `Device/WiFi/Radios`, `Device/WiFi/SSIDs`, `Device/Optical/Interfaces`, `Device/DSL/Lines`, …
  Units: optical power in thousandths of a dBm, DSL margins and attenuation in tenths of a dB, rates in
  kbit/s, transmit power in percent (-1 = automatic).
- Newer firmware answers 404 there and offers a REST API instead: `POST /api/v1/login`, then
  `GET /api/v1/device`, `GET /api/v1/home` (or `/api/v1/hosts`), `POST /api/v1/logout`.

None of these clients targets NOS or Vodafone firmware, hence **Untested**.

### Altice Labs Telnet CLI (MEO FiberGateway)

Source: [fgw_router](https://github.com/queimadus/fgw_router),
[home-assistant-fibergateway](https://github.com/goncalox/home-assistant-fibergateway) (GR141DG,
firmware 3GN8020900r29), [altice-exporter](https://github.com/Themimitoof/altice-exporter).

- Telnet on port 23, prompts `Login:` / `Password:` then `cli>`. The app refuses every Telnet option.
- `wireless/show-stationinfo --wifi-index=0` (2.4 GHz) and `--wifi-index=1` (5 GHz): associated
  clients with RSSI.
- `/lan/dhcp/show`: leases (names and addresses).
- `statistics/optical/show --option=all`: link status, received and transmitted optical level.
- `quit`.

The web interface (`/locallmngt.cmd`) has an undocumented login, so the app does not use it. Telnet
is unencrypted: the app warns before connecting.

## Security

- Credentials stay in memory unless the user ticks "Remember". Then they are encrypted with AES-GCM
  under an Android Keystore key, in their own DataStore file (`router_login`) that is excluded from
  backups. Forgetting the login deletes the key.
- A remembered login only reconnects automatically on the Wi-Fi network (SSID) it was saved on.
- HTTPS certificates are pinned on first use (SHA-256 of the leaf). A different certificate later
  stops the session ("certificate changed") and is never downgraded to HTTP.
- The session is bound to the Wi-Fi network: if the phone moves to another network the session ends
  without sending anything.
- A rejected password is never retried automatically, to avoid the router's lockout.
- Nothing is logged, and the password is redacted from every `toString()`.

## Health checks

`GetRouterChecksUseCase` turns what the router reports into hints for slow Wi-Fi:

| Check | When |
|---|---|
| Line down | Fibre or DSL reports no link |
| Optical power out of range / marginal | Rx outside −27…−8 dBm, or below −24 dBm |
| Low DSL noise margin | Downstream SNR margin under 6 dB |
| 5 GHz off | Only 2.4 GHz is enabled |
| Wide 2.4 GHz channel | 40 MHz or more on 2.4 GHz |
| Narrow 5 GHz channel | Fixed 20 MHz on 5 GHz |
| Fixed channel | Automatic channel selection is off |
| DFS channel | 5 GHz on channels 52–144 (may pause after radar) |
| Low transmit power | Under 100 % (warning under 50 %) |
| 802.11b allowed | The 2.4 GHz mode still includes 802.11b |
| Weak clients | Wi-Fi clients under −75 dBm |
| Close clients on 2.4 GHz | 2.4 GHz clients at −55 dBm or stronger, which could use 5 GHz |
| Many clients | 30 or more Wi-Fi clients |
| Long uptime | 30 days or more without a restart |

The screen also lists general tips for slow Wi-Fi (placement, interference, bands, cables, mesh,
restarting).

## Not supported, and why

- **Hitron and Askey cable routers (NOS HFC)**: no documented local API on NOS firmware; newer units
  may be managed only from the operator's cloud.
- **Vodafone Ultra Hub Wi-Fi 7**: vendor and interface unknown.
- **MEO TG784n (ADSL)**: login protocol not confirmed.
