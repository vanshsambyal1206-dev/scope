# SCOPE

Terminal-style domain recon and Wi-Fi survey for Android. Pitch black, monospace, colour-coded, no root required.

SCOPE is a field instrument: point it at a domain or your own network and get a fast, honest dossier — DNS, TLS, headers, stack fingerprint, open paths, leaked secrets, matching CVEs, and a graded verdict. Everything is inspected over plain TCP connects and HTTP(S), so it runs on an unrooted phone.

> **Authorized systems only.** SCOPE is built for inspecting domains and networks you own or have explicit permission to test. It does not crack Wi-Fi, capture handshakes, or exploit anything. Those limits are deliberate.

## Screens

| Boot | OPS vault |
|---|---|
| ![boot](docs/screens/boot.png) | ![ops](docs/screens/ops-list.png) |

| Access gate | Dossier |
|---|---|
| ![gate](docs/screens/ops-gate.png) | ![dossier](docs/screens/dossier.png) |

## What it does

**Live node survey** — on open, SCOPE surveys the network it is sitting on: uplink and SSID, local address, gateway, DNS resolver, public egress and ASN, gateway ports, and a one-line verdict. One tap re-probes or opens a dossier for the gateway.

**Domain dossier** — resolve, connect, and report:
- DNS records and hosting ASN
- TLS version, cipher, issuer, and certificate age
- security headers (and which ones are missing)
- server stack fingerprint
- graded score with a plain-language `!` findings line

**Deep pass** — streamed below the base report:
- subdomain candidates from a curated wordlist
- common paths and admin surfaces
- endpoint discovery from page source
- secret patterns in shipped JavaScript (cloud keys, payment keys, tokens)
- CVE lookup against the detected stack via the NVD API

**Wi-Fi radar** — nearby networks with signal and security posture, refreshed live.

**Archive** — every dossier can be saved on-device and reopened offline.

**OPS vault** — a full-screen access gate and typewriter dossier for your own engagement notes: credentials, findings, recovery paths. The app ships with a fictional demo vault (`.example` hosts) so the feature works out of the box. Replace `app/src/main/assets/vault.json` with your own to use it for real.

## How it works

```
app/src/main/
├── java/app/scope/recon/
│   ├── MainActivity.kt        shell, top bar, tabs
│   ├── ScopeViewModel.kt      scan orchestration, live survey, archive
│   ├── data/
│   │   ├── Scanner.kt         DNS-over-HTTPS, TLS, headers, TCP connect
│   │   ├── ReconEngine.kt     deep pass: subdomains, paths, endpoints, CVEs
│   │   ├── LocalSurvey.kt     own-network probe, egress, gateway verdict
│   │   ├── Cve.kt             NVD 2.0 lookup, dual-bound date windows
│   │   ├── Secrets.kt         secret-pattern scanner for JS bundles
│   │   ├── Wordlists.kt       asset wordlists
│   │   ├── Archive.kt         on-device dossier store
│   │   └── OpsVault.kt        JSON vault loader
│   └── ui/                    Compose screens: boot, scan, radar, archive, ops
└── assets/
    ├── vault.json             demo OPS vault (fictional data)
    └── wl/                    discovery wordlists
```

- Kotlin + Jetpack Compose, single activity, no navigation library.
- OkHttp for HTTP; raw `Socket` connects for port checks. No SYN scan, no packet capture — unrooted Android cannot do either.
- DNS over HTTPS for lookups that work on mobile networks.
- CVE data comes from the public NVD 2.0 API (rate-limited; the client respects it).
- The OPS vault is baked into the APK because the app is designed to work offline.

## Build

Requirements: JDK 17, Android SDK 36.

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Release builds are signed with the debug key so anyone can install them:

```bash
./gradlew :app:assembleRelease
```

Grant location and nearby-Wi-Fi permissions on first launch for the radar and live survey.

## Limits

- Unrooted Android: **TCP connect scans only**. No SYN, no injection, no monitor mode.
- No Wi-Fi password recovery, handshake capture, or attacks on third-party networks.
- CVE matches are by stack keyword, not version confirmation. Treat them as leads.
- Discovery is wordlist-based, not exhaustive.

## Credits

- Wordlists in `assets/wl/` are derived from [SecLists](https://github.com/danielmiessler/SecLists) (MIT), by Daniel Miessler and contributors.
- CVE data: [NVD](https://nvd.nist.gov/) public API.

## License

MIT — see [LICENSE](LICENSE).

SCOPE is an independent project. It is not affiliated with any of the vendors whose software it fingerprints.
