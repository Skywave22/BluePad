# AeroPad Studio — Improvement & Fix Proposals

Grounded in: real-device field report (input screens silent on Android 14–17),
upstream issue tracker, full source audit (2026-12-07), and CI review.
Status legend: `[ ]` proposed · `[x]` already done

---

## A. Bug fixes

| # | Item | Evidence | Effort |
|---|------|----------|--------|
| A1 | ~~Shift + number-row symbols~~ **Already fixed & tested** — latch folds into digit taps (`RemoteControlViewModel.keyTap`), labels swap via `BoardInput.legend`; regression `CommunityInputTest.every shifted number has matching legend and HID output`. Upstream #2 item 4 is stale for our build. | Upstream issue #2 item 4 | `[x]` |
| A2 | ~~Engine boot after reboot~~ **Done** — `BootReceiver` starts `HidService` on `BOOT_COMPLETED` (manifest `exported=false`, permission-gated internally); app-launch auto-start shipped earlier in `ceb8e30`. `[x]` | Field report root cause | `[x]` |
| A3 | ~~Key combos regression~~ **Done** — Ctrl+Alt+Del HID-frame test added to `CommunityInputTest`; chords also covered by `KeyPadTest` (label/order) and `BoardContacts` (modifier composition). Upstream #1 covered. `[x]` | Upstream issue #1 | `[x]` |
| A4 | ~~Dead code cleanup~~ **Done** — removed unused `ui/screens/home/HomeScreen.kt` (zero references; live home is `ui/screens/HomeScreen.kt`). | Code audit | `[x]` |
| A5 | **Lint warnings burn-down** — 71 warnings → target ≤ 20 (informational first: UnusedResources, contentDescription gaps). | **Done (Batch 3)** — 76 → 21 warnings, 0 errors: UnusedResources 35, UseKtx 13, ObsoleteSdkInt 6, ExportedReceiver 1 all cleared | M |

## B. Reliability on real devices (the "many things not working" class)

| # | Item | Evidence | Effort |
|---|------|----------|--------|
| B1 | ~~Notification permission prompt~~ **Done** — one-time rationale dialog on Connection screen right after Nearby-devices grant (Android 13+), persists `notif_asked`. | Manifest has optional POST_NOTIFICATIONS; no prompt existed | `[x]` |
| B2 | ~~Battery-optimization exemption prompt~~ **Done** — one-time dialog chained after the notification prompt on Connection; launches the system "unrestricted battery" request, skips when already exempt, persists `battery_asked`. `[x]` | OEM task-killer deaths | `[x]` |
| B3 | ~~Diagnostics export~~ **Exists + enhanced** — Connection Health already runs `diagnosticBurst()` and exports via SAF ("Export diagnostic log"); the log now also includes the engine's last 20 state transitions (`recentStateTransitions()` surfaced on `HidRuntime`); plus a one-tap **Diagnostics** share row on the Connection screen (`DiagnosticsReport` formatter, unit-tested). `[x]` | Health screen export | `[x]` |
| B4 | ~~Keep-alive interval setting~~ **Already exists** — `PowerProfile` (Performance 3 s / Balanced 4 s / Battery saver 8 s) drives `keepAliveIntervalMs`; selector is in Settings. `[x]` | `HidEngine.kt` init collector | `[x]` |
| B5 | ~~Connection state chip on Home~~ **Done** — `PairingHero` already showed a green CONNECTED dot; it now also shows the connected host's name (`CONNECTED · <host>`). `[x]` | UX gap | `[x]` |

## C. Upstream feature requests (issue #2 — "Please add these features")

| # | Item | Status in our fork | Effort |
|---|------|--------------------|--------|
| C1 | Horizontal scroll | **Already exists** — trackpad bottom strip + two-finger pan (`MouseScreen.kt`). Can be reported back to upstream. `[x]` | — |
| C2 | **Colored touch visualization** — ripple/trail on trackpad and key-press flash on keyboard (per-contact colors). Trackpad shows a plain finger dot today. | **Done (Batch 3)** — fading trail + tap burst rings on the trackpad (gated by Show touches, layered under contactInk) plus primary-tint press feedback on KeyCard/KeyCap | M |
| C3 | **Multi-touch discoverability** — multi-touch exists (`TouchFrame`, 2 contacts) but rides the opt-in "Extended HID Reports" descriptor. Surface a one-tap enable next to the trackpad with host-compatibility warning, or auto-enable. | **Done (Batch 3)** — status row + one-tap enable under the trackpad banner with host-compat note; on-state confirmation line | M |
| C4 | **Universal TV remote** — phased: (1) Android TV / Fire TV / Google TV via ADB-over-WiFi + CEC hints, (2) Samsung/LG webOS over LAN, (3) IR waveform path from reference audit (needs IR-hardware phones). | IR waveform research exists in reference; no screens | L–XL |

## D. CI & quality gates

| # | Item | Evidence | Effort |
|---|------|----------|--------|
| D1 | ~~Test + lint gates in CI~~ **Done** — `testDebugUnitTest` + `lintDebug` now run before the release artifact is built/uploaded. | `.github/workflows/build-apk.yml` | `[x]` |
| D2 | **Version bump policy** — version stays **1.0.0 / versionCode 1** (standing project decision). Each batch refreshes the same `v1.0.0` release asset via tag move → CI → verify → sha doc; no version change until the user directs one. | Release process doc | `[x]` |
| D3 | **Journey-test additions** — cover Settings toggles (extended reports on/off) and pairing permission-denial UI path. | **Done (Batch 3)** — extended-reports toggle journey (hub → advanced → flip + persist) + `PermissionGateTest` (deny/grant gate); 14 tests green | M |

## E. UX polish

| # | Item | Notes | Effort |
|---|------|-------|--------|
| E1 | First-run pairing wizard (grant → scan → pair → test-cursor) | New-user funnel | M |
| E2 | Consistent action feedback — snackbars for macro/layout/voice actions on screens that lack them | Banner pattern already proven | S |
| E3 | Large-screen / landscape pass on remaining screens | Qualifiers exist for tests | M |

---

## Suggested phasing

- **Batch 1 — Quick wins (≈ half a day):** A1, A4, B1, B4, D1, D2
- **Batch 2 — Reliability:** A2, A3, B2, B3, B5
- **Batch 3 — Features:** C2 ✓, C3 ✓, D3 ✓, A5 ✓ shipped; E1–E3 (UX pass) still pending
- **Batch 4 — Big bet:** C4 TV remote (separate design doc first)

Each batch: tests + lint green → commit → release procedure (tag move → CI → verify → sha doc).
