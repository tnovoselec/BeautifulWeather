# Spec-Driven Development (SDD) Methodology

This document defines how features, bug fixes, and architectural changes are specified, implemented, tested, and verified in **BeautifulWeather**.

---

## 1. Core Workflow

Every behavioral change follows a strict five-stage loop:

```text
Specify ──▶ Plan ──▶ Test ──▶ Implement ──▶ Verify
```

1. **Specify**: Author or update a numbered specification in `specs/NNN-short-name.md` defining stable `REQ-XXX` requirements with **Given / When / Then** acceptance criteria and explicit edge cases. Record cross-cutting architectural choices as an Architecture Decision Record in `docs/adr/ADR-NNN-*.md`.
2. **Plan**: Break the specification into module-scoped tasks with explicit file ownership, platform boundaries (`commonMain`, `androidMain`, `iosMain`, `desktopMain`), and target test suites.
3. **Test**: Write or update automated unit, integration, and Compose UI tests (`commonTest`, `desktopTest`, `androidHostTest`) that assert the **Given / When / Then** behavior for each `REQ-XXX` ID.
4. **Implement**: Write the minimal, clean multiplatform production code required to satisfy the specification and make all linked tests pass.
5. **Verify**: Run the full verification command suite across targets, update the **Spec Traceability Matrix** in [docs/TESTING.md](TESTING.md), and confirm every `REQ-XXX` has passing verification before merging or concluding work.

---

## 2. Requirement Numbering Convention (`REQ-XXX`)

Every testable requirement receives a globally unique, stable identifier in the format `REQ-<spec-digit><two-digit-sequence>`:

| Spec File | Range | Domain |
|---|---|---|
| [specs/001-forecast-data-and-bucketing.md](../specs/001-forecast-data-and-bucketing.md) | `REQ-101` – `REQ-108` | OpenWeatherMap API, DTOs, UTC bucketing, icon mapping, formatting |
| [specs/002-location-and-permissions.md](../specs/002-location-and-permissions.md) | `REQ-201` – `REQ-206` | Multiplatform `LocationProvider`, Android/iOS/Desktop location & demo mode |
| [specs/003-section-choreography-and-layout.md](../specs/003-section-choreography-and-layout.md) | `REQ-301` – `REQ-307` | Four-band layout, color palette, staggered choreography, edge-to-edge insets, status bar contrast |
| [specs/004-animated-weather-icons.md](../specs/004-animated-weather-icons.md) | `REQ-401` – `REQ-409` | Eight animated Compose `Canvas` painters, delta-time progression, geometry & bug fixes |
| [specs/005-app-states-and-error-handling.md](../specs/005-app-states-and-error-handling.md) | `REQ-501` – `REQ-506` | UDF `WeatherUiState`, loader overlay, permission & error screens, refresh, demo mode |

### Numbering Rules
- **Never renumber or reuse an ID.** If a requirement is deprecated, mark it `Deprecated` with a pointer to its replacement and allocate the next unused number in that spec's range.
- **One verifiable behavior per requirement.** Split compound behaviors into separate `REQ-XXX` items so failures pinpoint a single contract breach.
- **Every spec has a metadata header** recording `Spec ID`, `Status` (`Draft` | `Approved` | `Implemented` | `Deprecated`), `Target Modules`, and `Related Legacy Files`.

---

## 3. Acceptance Criteria Format (Given / When / Then)

Each requirement in `specs/*.md` MUST include:
1. A concise **Contract** statement (what must hold true).
2. One or more **Given / When / Then** scenarios using concrete inputs, numeric constants, or observable UI states.
3. An explicit **Edge Cases** list covering boundary values, null/empty payloads, resize/cancellation, or platform constraints.

Example template:

```markdown
### REQ-199: Example Requirement Title

**Contract**: Short normative statement of the invariant.

- **Given** an initial precondition with explicit inputs
- **When** an action or event occurs
- **Then** the observable output or state transition holds

**Edge Cases**:
- Boundary value or error condition and expected handling.
```

---

## 4. Spec Traceability Matrix Rule

[docs/TESTING.md](TESTING.md) maintains the canonical **Spec Traceability Matrix** mapping every `REQ-XXX` ID to:
- Its owning specification (`specs/001..005.md`)
- Primary implementation symbol(s) / file(s)
- Automated test class(es) and test source set (`commonTest`, `desktopTest`, `androidHostTest`), or documented manual platform verification (allowed **only** for OS-owned permission sheets and hardware GPS dialogs that cannot execute headlessly)
- Verification status (`Pending` | `Verified`)

### Test Linking Convention
Automated tests MUST reference the `REQ-XXX` IDs they cover in class or function KDoc (e.g., `/** Verifies REQ-104, REQ-105: UTC bucketing and nearest-slot fallback. */`) so reviewers and auditors can trace coverage mechanically via search.

---

## 5. PR & Agent Verification Gate

No pull request or multi-agent migration wave is considered complete until **all** of the following gates pass:

1. **Spec Synchronization**: Any behavior change has an updated `specs/NNN-*.md` requirement before or alongside code changes; no undocumented behavioral drift.
2. **Traceability Completeness**: 100% of `REQ-XXX` IDs in `specs/` appear in the `docs/TESTING.md` Spec Traceability Matrix with either passing automated tests or an explicitly justified platform manual-check note.
3. **Automated Test Suites Green**:
   - `:composeApp:desktopTest` (`commonTest` + headless Compose UI tests) passes with 0 failures.
   - `:composeApp:testAndroidHostTest` and `:app:testDebugUnitTest` pass with 0 failures.
4. **Multiplatform Build Green**:
   - Android APK builds (`:app:assembleDebug`).
   - Desktop JVM compiles (`:composeApp:compileKotlinDesktop`).
   - iOS Simulator framework links (`:composeApp:linkDebugFrameworkIosSimulatorArm64`) and Xcode host builds cleanly.
5. **Defect Non-Regression**: All 9 legacy defects (`D1`–`D9`) cataloged in the migration plan have explicit regression tests verifying they remain fixed.
