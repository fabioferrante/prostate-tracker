# Prostate Tracker

[Read in English](README.en.md)

**Prostate Tracker** é um aplicativo Android nativo (Kotlin + Jetpack Compose) voltado ao acompanhamento longitudinal de exames de PSA (Antígeno Prostático Específico), com arquitetura *offline-first*, banco de dados criptografado localmente, sincronização cifrada ponta a ponta (E2EE) opcional no Google Drive e agenda de acompanhamento opt-in.

> **Finalidade e limitações clínicas:** Este aplicativo apoia a organização do histórico laboratorial e a tomada de decisão compartilhada com o médico. **Ele NÃO diagnostica câncer de próstata, NÃO substitui avaliação médica e NÃO realiza acompanhamento oncológico** (possui bloqueio de segurança `ONCOLOGY_BLOCKED` para casos com diagnóstico prévio).

---

## Arquitetura e Módulos Gradle (10 módulos)

O projeto adota arquitetura modular com separação rigorosa entre domínio clínico JVM puro, infraestrutura Android e interface:

| Camada | Módulos | Responsabilidade |
| :--- | :--- | :--- |
| **Core JVM Puro** | `:core:model`, `:core:guidelines`, `:core:clinical-engine` | Modelos de domínio, `VersionVector`, catálogo de diretrizes e motor clínico determinístico (`BigDecimal`, 30 regras, `TemporalFollowUpGuidance`). |
| **Core Android** | `:core:security`, `:core:database`, `:core:sync`, `:core:data` | Keystore/StrongBox, Tink, Biometria, `VaultCryptoEngine` (Dual-Wrap), Room v4 + SQLCipher, Drive `appDataFolder`, WorkManager e repositórios. |
| **Apresentação** | `:core:designsystem`, `:core:ui`, `:app` | Design System (Claro/Escuro/Sistema), i18n PT-BR/EN, navegação (`T01`–`T21`), Agenda Opt-In e Exportação PDF. |

---

## Separação de Flavors

O módulo `:app` define dois *product flavors* com isolamento físico garantido por Gradle e verificado em inspeção de DEX (`STORE_NEUTRAL_DEX_HITS=0`):

| Flavor | `applicationId` | Escopo |
| :--- | :--- | :--- |
| **`personal`** | `com.prostatetracker.app.personal` | Inclui `:core:clinical-engine` para uso pessoal e apoio preventivo pré-diagnóstico. |
| **`storeNeutral`** | `com.prostatetracker.app.neutral` | **Não empacota** `:core:clinical-engine`; atua como registro pessoal/documental neutro com agenda manual e datas definidas pelo médico. |

---

## Segurança, Sincronização e Privacidade Técnica

- **Armazenamento local:** Room v4 criptografado com SQLCipher + chave protegida por Android Keystore / Tink + `FLAG_SECURE` + bloqueio biométrico.
- **Sincronização Google Drive (opt-in):** utiliza Google Identity (`play-services-auth`) com escopo restrito `https://www.googleapis.com/auth/drive.appdata` (`appDataFolder`), criptografia E2EE com recuperação *zero-knowledge* Dual-Wrap (`vault_header.json`) e resolução causal de concorrência offline via `VersionVector` (sem sobrescrita silenciosa).
- **Firebase Analytics (opt-in):** desativado por padrão desde a inicialização do app (`firebase_analytics_collection_enabled = false`), sem `AD_ID`, sem Firebase Authentication, sem vinculação com conta Google e sem coleta de dados clínicos ou texto digitado pelo usuário. O usuário decide voluntariamente em **Ajustes (`T15`)**.

---

## Como Compilar (Sem Credenciais Privadas)

O projeto compila normalmente sem `google-services.json` privado (a integração do plugin Google Services é condicional à presença local do arquivo):

### Pré-requisitos
- Android Studio atualizado ou JDK 17.
- Android SDK `compileSdk = 36`, `minSdk = 30`.

### Comandos
```bash
# Compilar os dois flavors (debug)
./gradlew :app:assemblePersonalDebug :app:assembleStoreNeutralDebug

# Executar testes unitários
./gradlew testDebugUnitTest
```

No Windows PowerShell, substitua `./gradlew` por `.\gradlew.bat`.

Para habilitar Google Drive OAuth em ambiente próprio ou Firebase Analytics com projeto Firebase próprio, consulte:
- [docs/continuity/oauth-producao.md](docs/continuity/oauth-producao.md)
- [docs/continuity/firebase-analytics-opt-in.md](docs/continuity/firebase-analytics-opt-in.md)

---

## Licenciamento e Uso Comercial

- **Código próprio:** licenciado sob a **PolyForm Noncommercial License 1.0.0** (`SPDX: PolyForm-Noncommercial-1.0.0` — texto integral em [LICENSE](LICENSE), fonte oficial: <https://polyformproject.org/licenses/noncommercial/1.0.0>). Esta é uma licença *source-available* de uso estritamente não comercial (não é uma licença Open Source OSI).
- **Dependências de terceiros e avisos:** ver [NOTICE](NOTICE).
- **Uso ou distribuição comercial:** **depende de licença comercial específica**, separada da licença não comercial (rascunho de termos em definição em [COMMERCIAL-LICENSE.md](COMMERCIAL-LICENSE.md), procedimento manual de pagamento em [docs/continuity/pagamento-licenca-comercial-usdc.md](docs/continuity/pagamento-licenca-comercial-usdc.md) e planejamento arquitetural futuro do sistema de licenças em [docs/commercial/license-system-plan.md](docs/commercial/license-system-plan.md)).
- **Desenvolvedor:** Fabio Ferrante ([X](https://x.com/fabioferrante) · [GitHub](https://github.com/fabioferrante/prostate-tracker))
- **Contato comercial:** `jovemalgoritmo@gmail.com`

---

## Documentação Técnica

O índice completo da documentação técnica, clínica, arquitetural e de auditorias está em [docs/README.md](docs/README.md).
