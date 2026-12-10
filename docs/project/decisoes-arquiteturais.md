# Decisões Arquiteturais (ADR) — Prostate Tracker

**Data de Consolidação:** 05/12/2026  
**Escopo:** Etapa 1 — Especificação Científica, Arquitetural, Regulatória e de Design (v1 Android)

Este documento consolida todas as decisões arquiteturais estruturantes tomadas na Etapa 1, registrando contexto, alternativas avaliadas, justificativa técnica, consequências e documento de origem.

---

## Índice de ADRs

| ID | Título | Status | Documento Detalhado |
|---|---|---|---|
| **ADR-001** | Motor Clínico em Kotlin Puro (JVM/KMP-ready) vs. Rust | Aprovada (Recomendação Técnica) | [decisao-rust-kotlin.md](../architecture/decisao-rust-kotlin.md) |
| **ADR-002** | Identidade Visual: 1º Design do Google Stitch Refinado (Rejeição do Obsidian) | Aprovada pelo Proprietário | [design-system.md](../design/design-system.md) |
| **ADR-003** | Escopo Clínico v1 Estritamente Pré-Diagnóstico + Gate Oncológico Rígido | Aprovada pelo Proprietário | [regras-clinicas.md](../clinical/regras-clinicas.md) |
| **ADR-004** | Persistência Criptografada: Room + SQLCipher + Proto DataStore + Tink (Veto a `EncryptedSharedPreferences`) | Aprovada (Recomendação Técnica) | [seguranca.md](../architecture/seguranca.md) |
| **ADR-005** | Precisão Numérica com `BigDecimal` Canônico e Snapshots Imutáveis (*Append-Only*) | Aprovada (Recomendação Técnica) | [modelo-dados.md](../architecture/modelo-dados.md) |
| **ADR-006** | Sincronização Serverless Offline-First via Google Drive `appDataFolder` com E2EE Dual-Wrap | Aprovada (Recomendação Técnica) | [sincronizacao-google.md](../architecture/sincronizacao-google.md) |
| **ADR-007** | Modularização Gradle + Build Flavors (`personal` vs. `storeNeutral`) para Mitigação ANVISA | Aprovada (Recomendação Técnica) | [enquadramento-anvisa.md](../compliance/enquadramento-anvisa.md) |
| **ADR-008** | `minSdk = 30` (Android 11) para Uniformidade Criptográfica do `BiometricPrompt` | Aprovada (Recomendação Técnica) | [arquitetura-android.md](../architecture/arquitetura-android.md) |
| **ADR-009** | Injeção de Dependências com Hilt + Módulos Clínicos JVM Sem Dependência Android + Convivência com `doe.md` | Aprovada (Recomendação Técnica) | [arquitetura-android.md](../architecture/arquitetura-android.md) |
| **ADR-010** | Desacoplamento Total de Internacionalização (PT-BR / EN) via `MessageKey` | Aprovada (Recomendação Técnica) | [motor-clinico.md](../clinical/motor-clinico.md) |

---

## Detalhamento das Decisões

### ADR-001 — Motor Clínico em Kotlin Puro vs. Rust
- **Contexto:** Avaliar se o motor matemático e clínico (`:core:clinical-engine`) deve ser implementado em Kotlin puro ou em Rust integrado via JNI/UniFFI.
- **Decisão:** Adotar **Kotlin puro em módulo JVM (`java-library`, pronto para KMP)** na v1.
- **Justificativa:** O motor executa regras determinísticas de baixa intensidade computacional com `BigDecimal`, não DSP nem criptografia customizada (a criptografia já usa bibliotecas nativas auditadas: SQLCipher, Tink, Keystore, Argon2id). Introduzir Rust adicionaria NDK, 4 ABIs, risco de bugs na fronteira FFI/JNI, complexidade de CI/debug e maior superfície SOUP (IEC 62304) sem benefício proporcional na v1.
- **Consequências:** Build mais simples, testes unitários JVM em milissegundos, menor APK e portabilidade futura preservada via Kotlin Multiplatform.

### ADR-002 — Identidade Visual: Primeiro Design do Google Stitch Refinado
- **Contexto:** Havia conflito nos arquivos de `assets/UI/stitch_prostate_tracker_design_system/`: `prostate_tracker_design_system.md` e parte dos tokens nos HTMLs traziam o conceito *Obsidian Clinical Intelligence*, enquanto os layouts dos 13 HTMLs estruturavam o primeiro design com cards e gráficos legíveis.
- **Decisão:** Por **Correção Oficial do Proprietário**, adotar o **primeiro design do Google Stitch** como referência visual oficial, rejeitando integralmente o conceito *Obsidian*. Refinar tipografia (`Plus Jakarta Sans` + `Inter` + `Fira Code` offline), espaçamento (`4dp`), raios (`8dp–12dp`), contraste WCAG AA (`>= 4.5:1`, corrigindo `onSurfaceVariant` dark para `#A09FAB`) e alvos de toque (`>= 48dp`).
- **Consequências:** Preservação de legibilidade, visualização confortável de dados clínicos e identidade premium sem cair em Material Design genérico.

### ADR-003 — Escopo Clínico v1 Estritamente Pré-Diagnóstico + Gate Oncológico
- **Contexto:** Misturar rastreamento pré-diagnóstico com acompanhamento pós-prostatectomia, pós-radioterapia, vigilância ativa ou ADT cria risco clínico grave (ex.: classificar PSA 0,4 ng/mL como baixo em paciente operado).
- **Decisão:** Restringir o motor clínico da v1 ao acompanhamento preventivo/pré-diagnóstico e impor `RULE-GATE-001` com precedência absoluta. Pacientes com diagnóstico prévio de câncer de próstata recebem estado `ONCOLOGY_BLOCKED`, mantendo apenas registro, histórico, gráficos neutros e exportação.
- **Consequências:** Elimina uma classe crítica de falsos negativos; o módulo oncológico fica isolado para eventual v2 dedicada.

### ADR-004 — Persistência Criptografada e Veto a `EncryptedSharedPreferences`
- **Contexto:** Dados laboratoriais de PSA são dados pessoais sensíveis de saúde (LGPD Art. 5º, II). `EncryptedSharedPreferences` foi descontinuado no AndroidX `security-crypto`.
- **Decisão:** Utilizar **Room + SQLCipher (`net.zetetic:sqlcipher-android`)** com chave `DB_DEK` protegida por `LOCAL_KEK` no **Android Keystore (StrongBox com fallback TEE)**; **Proto DataStore + Google Tink** para preferências; e `StreamingAead` para anexos de laudos.
- **Consequências:** Zero dados em texto claro em repouso; conformidade com boas práticas OWASP MASVS-L2.

### ADR-005 — Precisão Numérica `BigDecimal` e Snapshots Imutáveis (*Append-Only*)
- **Contexto:** Erros de ponto flutuante binário (`Float`/`Double` IEEE-754) podem alterar limiares exatos (`2,99` vs `3,00`), e atualizações futuras de diretrizes não podem reescrever retroativamente o que o app exibiu ao paciente no passado.
- **Decisão:** Armazenar medições clínicas como `TEXT` decimal canônico mapeado para `BigDecimal` no domínio e tornar `RuleCatalogSnapshot` e `ClinicalInterpretationSnapshot` estritamente *append-only* com hash SHA-256.
- **Consequências:** Rastreabilidade clínica e forense preservada ao longo de anos de acompanhamento.

### ADR-006 — Sincronização Serverless via Google Drive `appDataFolder` + E2EE Dual-Wrap
- **Contexto:** O usuário deseja sincronizar entre dispositivos sem manter servidor próprio, mas sem expor dados de saúde em texto claro à nuvem.
- **Decisão:** Integrar **Credential Manager + `AuthorizationClient`** com escopo mínimo `drive.appdata` (opt-in, offline-first). Cifrar pacotes no dispositivo com `SYNC_DEK` (AES-256-GCM + AAD) usando **Dual-Wrap** (Passphrase Argon2id + Recovery Key 256-bit) e protocolo *Write-Ahead + Commit-Last* com resolução de conflitos sem LWW silencioso para dados clínicos.
- **Consequências:** Zero-knowledge real; exige UX clara para guarda da Recovery Key (se o usuário perder passphrase e Recovery Key, o cofre remoto não é recuperável, mantendo intactos os dados locais).

### ADR-007 — Modularização e Build Flavors (`personal` vs. `storeNeutral`)
- **Contexto:** Pela RDC nº 657/2022 e RDC nº 751/2022 da ANVISA, um app com motor de estratificação clínica distribuído publicamente (mesmo gratuito) tende a ser enquadrado como SaMD (Classe II ou III).
- **Decisão:** Isolar `:core:clinical-engine` e criar a dimensão Gradle `distribution` com flavors `personal` (uso próprio/familiar, motor completo) e `storeNeutral` (diário/cofre documental neutro sem motor interpretativo para eventual distribuição pública sem regularização SaMD prévia, sujeito a consulta formal na ANVISA).
- **Consequências:** Protege o projeto juridicamente e evita retrabalho arquitetural na transição para a Google Play.

### ADR-008 — `minSdk = 30` (Android 11)
- **Contexto:** Vincular `CryptoObject` do `BiometricPrompt` com `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` possui inconsistências em APIs < 30.
- **Decisão:** Adotar `minSdk = 30` (Android 11) e `compileSdk = 36`.
- **Consequências:** Máquina de estados biométrica limpa, previsível e livre de workarounds frágeis, cobrindo ampla maioria dos dispositivos Android ativos em 2026.

### ADR-009 — Hilt + Módulos Clínicos Puros + Convivência com `doe.md`
- **Contexto:** O projeto possui `.agents/rules/doe.md` (arquitetura 3 camadas voltada a automação/scripts), enquanto o produto final é um app Android nativo em Kotlin.
- **Decisão:** Seguir arquitetura Android nativa Clean/UDF com Hilt na camada Android, manter `:core:model`, `:core:guidelines` e `:core:clinical-engine` 100% livres de dependências Android/Hilt, e aplicar os princípios de `doe.md` no ciclo de engenharia (diretivas em `docs/` e scripts determinísticos de validação/QA em `execution/` fora do APK).
- **Consequências:** Melhor dos dois mundos sem forçar estrutura incompatível dentro do projeto Gradle.

### ADR-010 — Desacoplamento Total de Internacionalização (PT-BR / EN)
- **Contexto:** Nenhum texto de interface pode ficar acoplado à lógica clínica; o app deve iniciar no idioma do sistema (se suportado) ou em Inglês (fallback), com alternância manual persistida.
- **Decisão:** O motor clínico emite exclusivamente códigos tipados (`RuleId`, `MessageKey`, `FindingSeverity`) e parâmetros numéricos/estruturados; a camada de UI resolve traduções via `strings.xml` (`values/` em EN e `values-pt-rBR/` em PT-BR) e `AppCompatDelegate.setApplicationLocales`.
- **Consequências:** Facilita testes determinísticos independentes de idioma e adição de novos idiomas futuros.
