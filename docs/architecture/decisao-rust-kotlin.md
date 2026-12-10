# ADR-001: Escolha Tecnológica do Motor Clínico — Kotlin Puro vs. Rust (FFI/JNI)

> **Status:** Aprovada para v1  
> **Data:** 05/12/2026  
> **Escopo:** Definição da linguagem e empacotamento do módulo `:core:clinical-engine` (cálculos longitudinais de PSA, detecção de interferências e aplicação de diretrizes versionadas).  
> **Diretriz de produto aplicável:** *"A implementação inicial deverá priorizar a solução mais simples e segura."*

---

## 1. Contexto da Decisão

O núcleo de valor técnico do **Prostate Tracker** é o módulo `:core:clinical-engine`, responsável por:
- Validar entradas clínicas e aplicar a trava de inelegibilidade oncológica;
- Calcular indicadores determinísticos da v1: **Relação PSA Livre/Total (`%fPSA`)**, **Variação Absoluta e Percentual ($\Delta\text{PSA}$ / $\Delta\%\text{PSA}$)**, **Velocidade de PSA (`PSAV` via regressão linear OLS)**, **Densidade de PSA (`PSAD`, incluindo volume por elipsoide)** e **monitoramento a partir do *nadir* sob inibidores de 5-alfa-redutase (5-ARI)** *(excluindo expressamente `PSADT` — restrito a eventual v2 oncológica — e ajuste multiplicativo `×2` para 5-ARI)*;
- Identificar interferências pré-analíticas e mudanças de laboratório/método/calibração;
- Emitir `ClinicalInterpretationSnapshot` imutável com códigos canônicos (`ClinicalFindingCode`, `RuleMessageKey`) e rastreabilidade completa da versão das diretrizes.

Avaliam-se duas arquiteturas candidatas para esse módulo:
- **Opção A — Kotlin Puro (Módulo Gradle JVM `:core:clinical-engine`):** Zero dependências `android.*` / `androidx.*`, compatível estruturalmente com futura promoção para Kotlin Multiplatform (KMP).
- **Opção B — Kotlin (Android/UI) + Rust (`:core:clinical-engine-rs`):** Motor escrito em Rust, compilado via `cargo-ndk` para 4 ABIs Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`) e exposto ao Kotlin via **UniFFI** (ou JNI manual).

---

## 2. Análise Comparativa por Critérios Objetivos

| Critério | Opção A: Kotlin Puro (JVM / KMP-Ready) | Opção B: Kotlin + Rust (UniFFI / cargo-ndk) | Vantagem |
| :--- | :--- | :--- | :---: |
| **1. Complexidade de Build e CI/CD** | **Mínima.** Apenas Gradle + JDK. Compilação incremental em segundos; zero configuração de NDK, Rustup, targets cross-compile ou `cargo-ndk`. | **Alta.** Exige manter sincronizados Gradle, Android NDK, toolchain Rust (`rustc`/`cargo`), `cargo-ndk`, gerador `uniffi-bindgen` e 4 targets de compilação cruzada no CI e em cada máquina de desenvolvimento. | **Kotlin** |
| **2. Tamanho do APK / AAB** | **Desprezível** (~50–150 KB em DEX minificado pelo R8). | **Significativo.** Cada biblioteca `.so` compilada em Rust (mesmo com `opt-level = "z"` e LTO) adiciona ~500 KB a 2 MB **por ABI** (4 ABIs no APK universal, ainda que mitigado por App Bundle na Play Store). | **Kotlin** |
| **3. Depuração e Crash Reporting** | **Nativa e imediata.** Breakpoints contínuos entre UI e motor clínico no Android Studio; stack traces legíveis em JVM. | **Fragmentada.** Depuração mista Kotlin ↔ Rust exige LLDB/NDK; falhas nativas geram tombstones/símbolos `.so` separados e mais difíceis de diagnosticar. | **Kotlin** |
| **4. Testabilidade e Velocidade de Ciclo** | **Excelente.** Testes unitários JUnit/Kotest executam na JVM local em milissegundos, cobrindo diretamente os mesmos tipos de domínio usados pela UI. | **Mista.** `cargo test` é rápido para a lógica interna, mas exige testes instrumentados Android adicionais para validar a serialização e mapeamento na fronteira FFI/JNI. | **Kotlin** |
| **5. Segurança Numérica e de Memória** | **Alta e adequada ao problema.** Memória gerenciada pela JVM (sem *buffer overflows* ou *use-after-free*); `java.math.BigDecimal` nativo na biblioteca padrão para aritmética decimal exata e arredondamento controlado (`RoundingMode.HALF_UP`). | **Excelente em sistemas de baixo nível, porém sem ganho real aqui.** O motor clínico não manipula ponteiros brutos, buffers de rede, parsers binários não confiáveis nem DSP. A criptografia real (SQLCipher, Tink, Keystore, Argon2id) **já é executada em código nativo auditado**. Além disso, `rust_decimal` não cruza FFI nativamente (precisa serializar como string/bytes). | **Empate prático** *(leve vantagem Kotlin pela ergonomia de `BigDecimal`)* |
| **6. Risco de Bugs na Fronteira FFI / JNI** | **Zero.** Chamada direta de função na mesma VM, com checagem de tipos e null-safety pelo compilador Kotlin. | **Moderado a Alto.** Toda mudança em `PsaExam`, enums ou listas exige regenerar bindings UniFFI, converter tipos (`LocalDate`, `BigDecimal`, sealed classes) e cuidar para que nenhum `panic!` cruze a fronteira FFI (o que derruba o processo Android com `SIGABRT`). | **Kotlin** |
| **7. Portabilidade Futura (iOS / Web)** | **Alta via KMP.** Como `:core:clinical-engine` e `:core:model` não importam `android.*`, a migração para `commonMain` em **Kotlin Multiplatform** (exportando `XCFramework` para iOS) é direta e mantém uma única linguagem. | **Alta via UniFFI.** Também gera bindings Swift para iOS, mas obriga o projeto a carregar duas linguagens e toolchains complexas desde o Dia 1 antes mesmo de existir demanda por iOS. | **Empate** *(Kotlin reduz custo inicial)* |
| **8. Custo de Manutenção (Equipe Enxuta / Solo)** | **Baixo.** Uma única linguagem, uma única pilha de ferramentas, refatorações atômicas no IDE de ponta a ponta. | **Alto.** Troca constante de contexto entre Kotlin e Rust; atualizações de NDK/AGP frequentemente quebram builds nativos. | **Kotlin** |
| **9. Superfície Regulatória (IEC 62304 / SOUP)** | **Menor.** Menos componentes de terceiros/toolchains de ponte para rastrear no inventário de SOUP caso o app evolua para SaMD. | **Maior.** Introduz `uniffi`, `cargo-ndk`, crates transitivos e camada JNI/FFI como itens adicionais de verificação e controle de configuração. | **Kotlin** |

---

## 3. Análise Crítica de Pontos Cegos

É comum projetos modernos considerarem Rust por prestígio técnico ou pela fama de "segurança absoluta". Sob análise rigorosa aplicada ao **Prostate Tracker**, essa escolha seria **overengineering prejudicial**:

1. **O risco real do motor clínico não é corrupção de memória — é erro de regra médica ou de fronteira de dados.** Erros como confundir unidade (`ng/mL` vs `µg/L`), esquecer o efeito supressor de finasterida/dutasterida, calcular PSAV com intervalo curto demais ou errar arredondamento de `BigDecimal` são prevenidos por **modelagem de tipos forte, pureza funcional e suíte exaustiva de testes unitários de casos clínicos** — algo em que Kotlin puro (com `sealed interface`, `value class`, `BigDecimal` e zero side-effects) é excelente.
2. **A segurança criptográfica não depende de escrever o motor clínico em Rust.** Todo código criptográfico sensível já roda em bibliotecas nativas amplamente auditadas pela indústria (`SQLCipher` / OpenSSL, `Android Keystore` / StrongBox-TEE, `Google Tink`, `Argon2id`).
3. **Introdução de risco desnecessário:** Adicionar uma camada FFI/JNI entre o Room/UI (Kotlin) e regras puras de negócio (Rust) cria uma nova categoria de falhas (serialização, divergência de enums, `UnsatisfiedLinkError` em dispositivos específicos, crashes `SIGABRT` por panic) sem entregar nenhum benefício perceptível ao paciente.

---

## 4. Decisão Formal Recomendada

**Decisão:** Adotar **Opção A — Kotlin puro em módulos Gradle JVM (`:core:model`, `:core:guidelines`, `:core:clinical-engine`)**, rigorosamente isolados do Android SDK.

### Salvaguardas Obrigatórias na Implementação Kotlin
Para garantir nível máximo de confiabilidade clínica no módulo `:core:clinical-engine`:
1. **Zero dependências Android:** Os `build.gradle.kts` de `:core:model`, `:core:guidelines` e `:core:clinical-engine` usam exclusivamente o plugin `kotlin("jvm")` (proibido aplicar `com.android.library`).
2. **Pureza e Determinismo:** Nenhuma chamada a `System.currentTimeMillis()`, `LocalDate.now()`, I/O ou estado global mutável. Todas as entradas (incluindo data de referência `asOfDate: LocalDate`) são passadas explicitamente como parâmetros imutáveis.
3. **Aritmética Decimal Controlada:** Uso estrito de `BigDecimal` com `MathContext` e `RoundingMode.HALF_UP` documentados para `PSAV` (OLS), `%fPSA`, `PSAD` (elipsoide), variações $\Delta\text{PSA}$/$\Delta\%\text{PSA}$ e *nadir* 5-ARI, com validação explícita de domínio (`psa >= 0` com tratamento de indetectáveis `< limite`, `deltaDays >= minWindow`, guarda contra divisão por zero, `NaN` e `Infinity`). *(Eventuais cálculos logarítmicos como `PSADT` não existem na v1 e ficariam restritos a uma futura v2 oncológica.)*
4. **Cobertura de Testes Clínicos:** Meta de cobertura >= 95% de linhas/ramos no `:core:clinical-engine`, incluindo testes de fronteira (exames no mesmo dia, PSA livre > total, 5-ARI ativo < 6 meses vs >= 6 meses, troca de calibração WHO/Hybritech, trava oncológica).

### Critérios Objetivos para Reavaliar Rust no Futuro
Esta decisão só deverá ser revisitada caso o roadmap futuro do Prostate Tracker passe a incluir requisitos genuinamente de sistemas/alto desempenho nativo, tais como:
- Processamento local pesado de imagens médicas (ex.: parsing DICOM / segmentação de ressonância multiparamétrica no dispositivo);
- Necessidade de distribuir o motor clínico como biblioteca embarcada C/C++ para hardware médico proprietário sem suporte a JVM/KMP.

Enquanto o domínio permanecer centrado em acompanhamento longitudinal de biomarcadores e regras clínicas determinísticas, **Kotlin puro é a solução mais simples, segura, testável e sustentável**.
