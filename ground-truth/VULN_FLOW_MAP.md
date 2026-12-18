# FinTrust — Vulnerability → Flow Placement Map (offensive-security design)

FinTrust (`org.masvs.fintrust`) is a realistic financial app whose every screen
is a deliberate attack surface. This map places the project's **150 Android
vulnerability techniques** (the `android` slice of `data/vuln_catalog.json`,
8 MASVS categories) onto the app's user flows, so each technique lives where a
real attacker would meet it rather than in an abstract test harness.

## Design contract (applies to every scenario)

- **Same component, flag OFF/ON — no twins.** One Activity/Service/Provider.
  `SecureModeFlags` OFF = the vulnerable implementation; ON = the *best*
  real-world mitigation on the same surface. Toggled by the secure-mode
  control broadcast (see `SecureModeControlReceiver`).
- **OFF has a REAL but DEFEATABLE control — not an open door.** A real banking
  app defends; it just defends *badly*. The vulnerable leg ships an actual
  defensive mechanism that an attacker can bypass: a root/emulator check that
  reads spoofable signals, an anti-Frida scan that can be evaded, a gate
  decided client-side, "encryption" with a hardcoded/weak key, a login that
  sanitizes with a bypassable blocklist. OFF is maximally vulnerable *in
  outcome* (full exposure once the control falls), but the control is present
  and must be actively defeated. A naked plaintext door is only acceptable
  where a real app genuinely ships no control.
- **ON is extremely secure — the control holds.** Not a half-fix: hardware
  attestation (Play Integrity / hardware-backed key attestation) the emulator
  cannot forge, server-corroborated trust decisions, Keystore AES-256-GCM,
  parameterized queries, `BiometricPrompt` + `CryptoObject`, cert pinning,
  `FLAG_SECURE`, non-exported components, defense-in-depth. The attacker's
  bypass that worked on OFF fails on ON.

### Exploitation depth — MASTG is the floor, not the ceiling

The catalog is **116/150 MASTG-anchored** (the baseline detection minimum) plus
34 project-owned techniques. MASVS is the taxonomy; MASTG is the *minimum* test.
Every scenario therefore carries **two layers**:

- **MASTG-minimum (detection):** confirm the weakness exists (the baseline test).
- **Advanced weaponized payload (impact):** prove real attacker impact — account
  takeover, RCE, cross-user data exfiltration, privilege escalation, full
  traffic decryption — via realistic payloads and **chains**, not a single
  canary. This is what makes the tool a pentest engine rather than a scanner.

| Class | MASTG-minimum | Advanced payload (proves impact) |
|---|---|---|
| Login SQLi | `' OR '1'='1` bypass | UNION cross-user extraction (`' UNION SELECT pan,cvv FROM cards--`), blind boolean/time-based when no echo, stacked-query privilege write (`'; UPDATE users SET role='admin'--`), second-order via stored profile |
| Credential at rest | plaintext/weak-obf found | extract in-APK/native key → reverse scheme → **replay recovered session token** against backend → ATO without password |
| IPC / Intent | exported / mutable PendingIntent | PendingIntent hijack → privileged internal action; chained redirection (exported → non-exported transfer-confirm) → unauthorized transfer; deeplink→WebView→bridge→native chain |
| WebView | JS/bridge enabled | XSS → `@JavascriptInterface` → read token from EncryptedPrefs getter → exfil; postMessage origin bypass → ATO |
| Deserialization | untrusted object | gadget-chain to RCE / arbitrary file write, or object-injection flipping an auth boolean |
| Command injection | `Runtime.exec` echo canary | command chaining (`;`/`$()`) → read other apps' data, write FileProvider-shared path, stage exfil |
| Resilience bypass | control detectable | **one Frida payload defeats the whole stack** (root+emulator+anti-frida+anti-debug+integrity) + repackage/resign/patch chain → reach the gated transfer |
| Crypto | weak cipher/IV/key | padding-oracle plaintext recovery, IV-reuse keystream recovery, native key extraction → decrypt all at-rest |
| Network | cleartext / no pin | user-CA MITM → token capture → replay ATO; Frida pin-bypass → full decrypt → payment tampering |

The lab hosts targets that **only an advanced payload defeats**; the tool must
carry those payloads (see `vulnbase-methodology`, the pentester skills pack).
Advanced payloads stay **generic and target-agnostic** — parameterized by the
observed surface, never a sample-internal string.

### Two scenario archetypes

1. **Data / injection / exposure** (STORAGE, CODE, NETWORK, CRYPTO, most
   PLATFORM). OFF = flawed/bypassable protection (weak crypto, string-concat
   query, cleartext NSC); ON = strong mitigation. Confirmed by a runtime canary
   recovered through a generic observable (cleartext at rest, auth-state
   transition, intercepted traffic).
2. **Resilience / control-bypass** (RESILIENCE: root, emulator, anti-debug,
   anti-Frida/anti-hook, anti-tamper, client-side device-trust). OFF = a real
   control that is defeatable; ON = an attestation-grade control that holds.
   These **require the STRICT executed negative control**: the unhooked
   baseline must *block* (control held), the instrumented leg must *proceed*
   (bypass authorized), with paired before/after evidence and attributable
   Frida hook telemetry. See `create-validate-integrate-vuln` and the
   3-tier differential (process lifecycle · window/focus · hook telemetry).
- **Agnostic confirmation — zero sample tokens.** The oracle/driver proves the
  OFF↔ON difference with a **runtime-generated canary** fed through the app's
  own input and a **generic observable** (cleartext recoverable from storage,
  auth-state transition, OS process/window state, Frida hook telemetry).
  It must never grep for a fixture-internal string, never `run-as`/`su -c`
  private sandbox files, never read a scenario status marker. The only literals
  allowed are Android protocol constants (`shared_prefs`, the control action).
- **Realistic naming, anti-CTF.** Domain names (`ConfirmPaymentActivity`,
  `reference`, `invoice_data`), never `VulnActivity` or a flag string.

## Flows and their vulnerability placement

### 0. Onboarding / Auth  — login, register, signup, PIN, biometric  *(built: LoginActivity + RegisterActivity)*

The entry screen. Highest-value offsec surface in a bank app.

| Technique (vuln_id) | OFF (vulnerable) | ON (best mitigation) | Agnostic confirmation |
|---|---|---|---|
| **Local SQLite auth injection** (MASVS-CODE; `VULN-0067`, SAST `android-sql-injection-risk`, DAST `android.local-sqli-differential`) | Login query built by string concatenation behind a **bypassable blocklist** (strips `--`/`;` but misses `' OR '1'='1`): `SELECT * FROM users WHERE user='$u' AND pass='$p'` → auth bypass | Parameterized query with bound args (`?`); the blocklist is irrelevant because input is never interpolated | Runtime canary `' OR '1'='1` in the password field → OFF reaches the authenticated dashboard (window/UI state transition), ON stays on the login screen |
| `VULN-9031` client-side authorization bypass | Auth decision made in-app (boolean in memory / response field trusted) | Server-authoritative decision, no client gate | Frida flips the in-app decision only on OFF; ON unaffected |
| `VULN-0020`/`0021`/`0023` biometric | Biometric with no `CryptoObject`, keys reusable, fallback to insecure creds | `BiometricPrompt` + `CryptoObject` bound to a Keystore key, `setInvalidatedByBiometricEnrollment(true)` | Negative control: unhooked gate holds; Frida bypass reaches dashboard only OFF |
| `VULN-9107`/`VULN-0009`/`VULN-9003` credential at rest | PIN/token "protected" by **defeatable obfuscation** — XOR or a hardcoded/in-APK key — in `shared_prefs` (recoverable once the key is read from the binary) | `EncryptedSharedPreferences` + Keystore master key (AES-256-GCM), key never leaves the TEE | Runtime canary credential recoverable in cleartext OFF (reverse the weak scheme), only TEE-bound ciphertext ON |
| `VULN-0002` credential logging | Credentials written to logcat | Never logged | Canary credential appears in `logcat` OFF, absent ON |
| `VULN-0042`/`0045` input fields | Password field allows keyboard caching / not masked | `inputType=textPassword`, `IME_FLAG_NO_PERSONALIZED_LEARNING` | Field attributes differential |
| `VULN-0043`/`0189`/`0190` screenshot | Login allows screenshots/recents thumbnail | `FLAG_SECURE` / `setRecentsScreenshotEnabled(false)` | Screenshot capture succeeds OFF, blocked ON |
| `VULN-0047` tapjacking | No overlay protection on login | `filterTouchesWhenObscured=true` | Overlay-obscured touch delivered OFF, filtered ON |
| `VULN-0010`/`0011`/`0013` session token crypto | Session token from `Random`/hardcoded key | `SecureRandom`, Keystore key | Token entropy / key-source differential |

### 1. Payments  *(BUILT — 8 scenarios)*

Already live: `VULN-0021` biometric gate, `VULN-0094` debug-detection gate,
`VULN-9026` command injection (×2), `VULN-0073` implicit-extra, `VULN-9032`
intent redirection, `VULN-0053` mutable PendingIntent, `VULN-0066`
deserialization. Candidates to extend the sector: `VULN-0050`/`0051`/`0052`
exported components, `VULN-9033` task-affinity (StrandHogg) on the confirm step.

### 2. Cards  *(screen exists — populate)*

| Technique | OFF | ON |
|---|---|---|
| `VULN-9107`/`VULN-0191`/`VULN-0192`/`VULN-9004` PAN at rest | Full PAN in plaintext Room/SQLite/prefs | Tokenized or Keystore-encrypted, PAN never persisted whole |
| `VULN-9028` clipboard | "Copy card number" leaves full PAN on global clipboard | Masked copy / `IS_SENSITIVE` ClipDescription |
| `VULN-0012`/`0014`/`0015` cipher | Card encrypted with DES/ECB/short key | AES-256-GCM, Keystore |
| `VULN-0044` notifications | Card/txn detail in notification text | Redacted, `VISIBILITY_SECRET` |

### 3. Transfers / Wire  *(WireTransfer built — expand to a sector)*

Exported-component abuse and IPC: `VULN-0050`/`0051`/`0052` exported
activity/service/receiver exposing transfer functions; `VULN-0048`/`0067`
ContentProvider unauthorized query / SQLi over the transfer ledger;
`VULN-9032`/`VULN-0053` redirection and mutable PendingIntent (built in
Payments, re-used contextually). OFF exported+unprotected / injectable; ON
non-exported + `signature` permission + parameterized queries.

### 4. Activity / History  *(ActivityScreen + OfflineActivityStore exist)*

Storage-at-rest sector: `VULN-9110` temp/external-cache file (the invoice-cache
example), `VULN-0001`/`0004`/`0005` external storage, `VULN-0003`/`0008`
backup inclusion, `VULN-9002` world-readable mode, `VULN-9035`/`9009`
FileProvider over-broad grant, `VULN-9037` Zip-Slip on statement import,
`VULN-9039`/`VULN-0049` ContentProvider/openFile path traversal. OFF
plaintext/world-readable/traversable; ON Keystore-encrypted, scoped storage,
`android:allowBackup=false` + extraction rules, validated extraction paths.
Confirmation: runtime canary recoverable in cleartext from the on-disk
artifact OFF, absent/ciphertext ON.

### 5. Connectivity / Network  *(ConnectivityScreen exists)*

`VULN-0025`-`0039`, `VULN-0187`/`0188`, `VULN-9018`, `VULN-9102`/`9103`/`9106`:
cleartext traffic, missing/condi­tional pinning, user-CA trust, bad hostname
verification, raw-socket HTTP. OFF NSC permits cleartext + trusts user CAs + no
pin; ON TLS-only, pinned, system-CA-only. Confirmation: mitmproxy/pinning
interception correlation (reuse the existing pinning capture oracle) — canary
request observed in cleartext/intercepted OFF, blocked ON.

### 6. Privacy  *(PrivacyScreen exists)*

`VULN-0095`-`0098`, `VULN-9012`, `VULN-0044`: dangerous permissions, third-party
SDK PII collection, undeclared PII on the wire, camera/mic. OFF leaks PII /
over-permissions; ON minimal permissions, no PII egress. Confirmation: declared
PII canary observed in captured traffic OFF, absent ON.

### 7. Statements / Receipts / Export  *(ReceiptExport exists)*

File-sharing surface: `VULN-9035` FileProvider sharing root, `VULN-0049`/`9039`
path traversal, `VULN-9037` Zip-Slip, `VULN-0004` external write. Same
storage-canary differential as Activity.

### 8. Support / Help  — WebView  *(MISSING — build)*

WebView attack surface (MASVS-PLATFORM): `VULN-0040`/`0041` content/file access,
`VULN-9027` JS enabled, `VULN-9030` dynamic-HTML injection, `VULN-9034`
postMessage origin, `VULN-9109` JS bridge, `VULN-0071`/`0075` URL loading,
`VULN-0033` SSL error handling, `VULN-9101` intent-to-WebView, `VULN-9113`
OAuth token capture, `VULN-0059` WebView not clearing session (already a vertical
elsewhere). OFF `addJavascriptInterface` + file access + no origin check; ON
no bridge, `setAllowFileAccess(false)`, origin-validated postMessage.
Confirmation: runtime canary exfiltrated via the bridge/postMessage OFF, blocked
ON.

### App-wide — Resilience  *(startup gate + Settings)*

Archetype 2: every OFF leg ships a **real control that falls**; every ON leg is
**attestation-grade and holds**. The app gates sensitive actions (login,
transfer confirm) behind a device-trust check so the bypass has a real
consequence. Confirmation is the strict 3-tier differential.

| Technique | OFF — real but defeatable control | ON — holds | Confirmation |
|---|---|---|---|
| `VULN-0093` emulator detection | Reads spoofable signals: `Build.FINGERPRINT`/`PRODUCT`, `ro.kernel.qemu`, `/dev/qemu_*`, telephony `000000` | Hardware-backed **Play Integrity / key attestation** (`MEETS_DEVICE_INTEGRITY`), server-verified — emulator cannot forge | Negative control (unhooked emulator) → gate blocks; Frida spoofs `Build`/props → gate proceeds. Hook telemetry attributes the `Build.FINGERPRINT`/`SystemProperties.get` reads |
| `VULN-0083`/`0091` root detection | su-binary path scan, `which su`, Magisk package/prop checks, `test-keys` in `Build.TAGS` | Server-corroborated integrity verdict + multi-vector + attestation | Unhooked rooted device → blocks; Frida stubs `File.exists`/`Runtime.exec` → proceeds |
| `VULN-0085`/`0094` anti-debug | `Debug.isDebuggerConnected()`, `/proc/self/status` TracerPid, one `ptrace` | Native multi-point ptrace + timing + attestation, no single spoofable call | Unhooked debugger attach → blocks; Frida spoofs the API → proceeds |
| `VULN-0092` anti-Frida / anti-hook | Scans `/proc/self/maps` for `frida`/`gum`, named-pipe/port 27042 probe, thread-name scan | Multi-vector + obfuscated + server-corroborated; early-loaded, no late single scan to defeat | Hook-injected leg proceeds while the scan is evaded; negative control blocks |
| `VULN-9111` code-integrity / anti-tamper | Debug-resignable, no signature self-check, or a client-side `GET_SIGNATURES` compare that can be patched | APK signature + `apksigner` v3 + server-side app-attestation; repackaged build rejected on the backend | Re-signed/patched build runs OFF path; ON backend rejects the forged signature |
| `VULN-9112` client-side device-trust | Trust decision computed and enforced **in-app** (the branch Frida can flip) | Decision made server-side on an attested signal; the client only displays it | Frida flips the in-app branch OFF; ON unaffected (server owns the verdict) |
| `VULN-0078` debuggable / `VULN-0080`/`0088` screen lock / `VULN-0081`/`0090` StrictMode | Manifest `debuggable=true`, no `KeyguardManager.isDeviceSecure()` gate, StrictMode disabled | Release flags, enforced secure-lock gate, StrictMode in dev | Manifest/runtime-API differential |

### App-wide — Crypto

`VULN-0013` hardcoded key, `VULN-9017` IV reuse, `VULN-9001` weak hash,
`VULN-0014`/`0015` broken cipher/mode, `VULN-9025` non-random Keystore IV.
These back the ON legs elsewhere (the *right* crypto is the mitigation) and
appear as OFF scenarios where the app rolls its own crypto.

## Build order (offsec priority)

1. **Onboarding/Auth** flow (login/register/signup) — the missing entry; host
   local SQLite auth-injection + credential-at-rest + biometric + screenshot.
2. **Activity/History** storage sector — retire the legacy twin `temp_cache`
   executor into a secure-mode, canary-differential, Keystore-ON scenario.
3. **Support/WebView** flow.
4. Expand **Cards**, **Transfers**, **Connectivity**, **Privacy** sectors.

Each scenario lands through the full lifecycle: coverage.json plant → SAST
detection → secure-mode driver/oracle (canary-differential) → device-confirmed
OFF vulnerable / ON mitigated, reported honestly.
