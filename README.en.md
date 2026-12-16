# Prostate Tracker

[Ler em Português](README.md)

**Prostate Tracker** is a native Android application (Kotlin + Jetpack Compose) for longitudinal tracking of PSA (Prostate-Specific Antigen) lab results, built with an *offline-first* architecture, encrypted local storage, optional end-to-end encrypted (E2EE) Google Drive synchronization, and an opt-in follow-up agenda.

> **Clinical purpose and limitations:** This application helps organize lab history and supports shared decision-making with a physician. **It does NOT diagnose prostate cancer, does NOT replace medical evaluation, and does NOT provide oncology follow-up** (it enforces an `ONCOLOGY_BLOCKED` safety gate when a prior cancer diagnosis is recorded).

---

## Architecture and Gradle Modules (10 modules)

The project uses a modular architecture separating pure-JVM clinical logic from Android infrastructure and UI:

| Layer | Modules | Responsibility |
| :--- | :--- | :--- |
| **Pure JVM Core** | `:core:model`, `:core:guidelines`, `:core:clinical-engine` | Domain models, `VersionVector`, guideline catalog, and deterministic clinical engine (`BigDecimal`, 30 rules, `TemporalFollowUpGuidance`). |
| **Android Core** | `:core:security`, `:core:database`, `:core:sync`, `:core:data` | Keystore/StrongBox, Tink, Biometrics, `VaultCryptoEngine` (Dual-Wrap), Room v4 + SQLCipher, Drive `appDataFolder`, WorkManager, and repositories. |
| **Presentation** | `:core:designsystem`, `:core:ui`, `:app` | Design System (Light/Dark/System), PT-BR/EN localization, navigation (`T01`–`T21`), Opt-In Agenda, and PDF export. |

---

## Product Flavors Separation

The `:app` module defines two product flavors with physical build-time isolation verified via DEX inspection (`STORE_NEUTRAL_DEX_HITS=0`):

| Flavor | `applicationId` | Scope |
| :--- | :--- | :--- |
| **`personal`** | `com.prostatetracker.app.personal` | Bundles `:core:clinical-engine` for personal preventive pre-diagnostic tracking. |
| **`storeNeutral`** | `com.prostatetracker.app.neutral` | **Does NOT bundle** `:core:clinical-engine`; acts as a neutral personal/documental tracker with manual reminders and physician-defined dates. |

---

## Security, Sync, and Technical Privacy

- **Local storage:** Room v4 encrypted with SQLCipher + Android Keystore / Tink key protection + `FLAG_SECURE` + biometric lock.
- **Google Drive Sync (opt-in):** uses Google Identity (`play-services-auth`) with the restricted `https://www.googleapis.com/auth/drive.appdata` (`appDataFolder`) scope, zero-knowledge Dual-Wrap E2EE recovery (`vault_header.json`), and causal offline concurrency resolution via `VersionVector` (no silent overwrites).
- **Firebase Analytics (aggregated technical telemetry):** prepared in code with default-on technical collection (`firebase_analytics_collection_enabled = true`) for standard SDK technical events and 4 closed-whitelist events (`pt_screen_open`, `pt_theme_changed`, `pt_language_changed`, `pt_export_pdf`), using the SDK's technical app-instance identifier, with no `AD_ID`, no `User ID`, no Firebase Authentication, no Google account linking, and zero clinical or user-entered data collection. **Real collection remains inactive** in builds without a `google-services.json` linked to Firebase Console.
- **Versioning (`v1.0.0`, `versionCode = 1`) and updates:** standardized on `vMAJOR.MINOR.PATCH` across both flavors (`personal` and `storeNeutral`), with a GitHub Releases updater (SHA-256 + signature verification + official Android installer confirmation) integrated exclusively in the `personal` flavor and signed APKs published on [GitHub Releases](https://github.com/fabioferrante/prostate-tracker/releases). Details in [docs/continuity/telemetria-versionamento-e-atualizacoes.md](docs/continuity/telemetria-versionamento-e-atualizacoes.md).

---

## Building Without Private Credentials

The project builds cleanly without a private `google-services.json` (the Google Services Gradle plugin is applied conditionally only when `app/google-services.json` is present locally):

### Prerequisites
- Recent Android Studio or JDK 17.
- Android SDK `compileSdk = 36`, `minSdk = 28` (Android 9+).

### Commands
```bash
# Build both debug flavors
./gradlew :app:assemblePersonalDebug :app:assembleStoreNeutralDebug

# Run unit tests
./gradlew testDebugUnitTest
```

On Windows PowerShell, use `.\gradlew.bat`.

For configuring your own Google Cloud OAuth credentials or Firebase Analytics project, see:
- [docs/continuity/oauth-producao.md](docs/continuity/oauth-producao.md)
- [docs/continuity/telemetria-versionamento-e-atualizacoes.md](docs/continuity/telemetria-versionamento-e-atualizacoes.md)
- [docs/continuity/firebase-analytics-opt-in.md](docs/continuity/firebase-analytics-opt-in.md) *(previous stage history)*

---

## Licensing and Commercial Use

- **Original project code:** licensed under the **PolyForm Noncommercial License 1.0.0** (`SPDX: PolyForm-Noncommercial-1.0.0` — full text in [LICENSE](LICENSE), official source: <https://polyformproject.org/licenses/noncommercial/1.0.0>). This is a *source-available* noncommercial license (not an OSI-approved Open Source license).
- **Third-party dependencies and notices:** see [NOTICE](NOTICE).
- **Commercial use or distribution:** **requires a separate commercial license** (draft terms pending final approval in [COMMERCIAL-LICENSE.md](COMMERCIAL-LICENSE.md), manual payment procedure in [docs/continuity/pagamento-licenca-comercial-usdc.md](docs/continuity/pagamento-licenca-comercial-usdc.md), and planned license system architecture in [docs/commercial/license-system-plan.md](docs/commercial/license-system-plan.md)).
- **Developer:** Fabio Ferrante ([X](https://x.com/fabioferrante) · [GitHub](https://github.com/fabioferrante/prostate-tracker))
- **Commercial contact:** `jovemalgoritmo@gmail.com`

---

## Technical Documentation

The full index of architecture, clinical, security, and audit documentation is available in [docs/README.md](docs/README.md).
