# Matriz de Riscos — Prostate Tracker

**Data de referência:** 05/12/2026  
**Metodologia:** Inspirada na **ISO 14971** (gestão de riscos em software de saúde) combinada com avaliação de segurança da informação e UX.

---

## 1. Critérios de Classificação

### 1.1. Probabilidade (P)
- **Baixa (1):** Improvável no uso típico; exige cadeia incomum de eventos ou ataque direcionado sofisticado.
- **Média (2):** Possível no ciclo de vida real do produto ou em cenários recorrentes de uso/dispositivos Android.
- **Alta (3):** Provável de ocorrer com frequência sem controles explícitos de engenharia.

### 1.2. Impacto (I)
- **Baixo (1):** Incômodo operacional temporário, sem dano clínico ou exposição de dados sensíveis.
- **Médio (2):** Perda de usabilidade/dados recuperáveis, ansiedade moderada ou não conformidade menor.
- **Alto (3):** Exposição de dados sensíveis de saúde (LGPD), rejeição/sanção regulatória ou erro de interpretação clínica relevante.
- **Crítico (4):** Atraso no diagnóstico de neoplasia maligna, procedimento invasivo desnecessário, sanção sanitária grave (ANVISA) ou perda/vazamento irreversível em massa de PHI.

### 1.3. Severidade (S = P × I)
- **Baixa (1–2):** Aceitável com monitoramento.
- **Moderada (3–4):** Requer mitigação planejada.
- **Alta (6–8):** Mitigação obrigatória antes da liberação.
- **Crítica (9–12):** Bloqueador de lançamento; exige controle técnico inviolável em arquitetura.

---

## 2. Matriz Completa de Riscos

### 2.1. Riscos Clínicos (`CLN`)

| ID | Categoria | Descrição do Risco | P | I | Severidade | Mitigação Técnica e de Produto | Risco Residual |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- | :--- |
| **CLN-01** | Clínico | **Uso fora de escopo (pós-diagnóstico de câncer de próstata):** Paciente em vigilância ativa, pós-prostatectomia ou pós-radioterapia usa o motor preventivo e recebe falsa tranquilidade com PSA baixo (ex.: PSA 0,3 ng/mL pós-prostatectomia já indica recidiva bioquímica, mas pareceria "normal" no rastreamento). | 2 | 4 | **Alta (8)** | Gate obrigatório no onboarding e nas configurações: declarar diagnóstico/tratamento prévio de câncer de próstata **bloqueia o motor preventivo** na v1 (mantendo apenas registro neutro se aplicável) com explicação clínica explícita. | **Baixo (2)** |
| **CLN-02** | Clínico | **Efeito mascarador de 5-ARI (finasterida/dutasterida):** Inibidores de 5-alfa-redutase reduzem o PSA em ~50% após 6 meses; sem contextualização clínica, uma elevação sobre o *nadir* pós-estabilização pode passar despercebida e atrasar investigação. | 3 | 4 | **Crítica (12)** | Campo dedicado de medicações prostáticas no perfil e no exame; alerta visual permanente no histórico e no PDF exportado sempre que uso de 5-ARI estiver ativo, aplicando **monitoramento a partir do *nadir* sob 5-ARI (`FIVE_ARI_NADIR`)** (sem ajuste multiplicativo automático `×2`, proibido na v1) e destacando que qualquer elevação confirmada sobre o *nadir* requer avaliação do urologista. | **Moderado (3)** |
| **CLN-03** | Clínico | **Confundidores transitórios (prostatite, ITU, ejaculação, ciclismo, toque retal):** Elevação benigna aguda de PSA gerando pânico ou biópsia precipitada; ou variação entre métodos/laboratórios diferentes interpretada como progressão real. | 3 | 3 | **Crítica (9)** | Registro estruturado de "fatores de contexto" e "laboratório/ensaio" em cada exame; flag visual no gráfico para exames com confundidores registrados; nota educativa alertando contra comparação direta entre ensaios distintos. | **Moderado (3)** |
| **CLN-04** | Clínico | **Falsa segurança por PSA "dentro da referência":** Usuário com PSA < 4,0 ng/mL (ou abaixo do corte etário) deixa de fazer avaliação urológica ou toque retal apesar de sintomas ou histórico familiar. | 3 | 4 | **Crítica (12)** | Linguagem estritamente informativa (nunca dizer "normal / livre de risco / sem câncer"); reforço contextual de que PSA isolado não exclui câncer de próstata e não substitui avaliação médica presencial. | **Moderado (4)** |
| **CLN-05** | Clínico | **Erro de cálculo em cinética e indicadores da v1 (`PSAV` / `PSAD` / `%fPSA` / *nadir* 5-ARI):** Fórmula mal implementada, divisão por zero, intervalo curto demais entre exames ou taxa anualizada de 2 pontos gerando `PSAV` absurda e alarmista. *(Nota: `PSADT` é expressamente excluído da v1 — restrito a eventual v2 oncológica.)* | 2 | 3 | **Alta (6)** | Regras estritas de validade mínima (ex.: exigir ≥ 3 pontos válidos e janela ≥ 18 meses para `PSAV` via OLS, proibindo taxa anualizada de 2 pontos e excluindo `PSADT` na v1), testes unitários determinísticos com casos de borda (`TC-001`–`TC-050`) e exibição da fórmula + intervalo utilizado. | **Baixo (2)** |

---

### 2.2. Riscos Regulatórios (`REG`)

| ID | Categoria | Descrição do Risco | P | I | Severidade | Mitigação Técnica e de Produto | Risco Residual |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- | :--- |
| **REG-01** | Regulatório (ANVISA) | **Enquadramento não autorizado como SaMD (RDC 657/2022 e RDC 751/2022):** Publicar o app na Google Play (mesmo gratuito) com motor de estratificação de risco/alertas clínicos sem Notificação/Registro ANVISA, acreditando que um disclaimer basta. | 3 | 4 | **Crítica (12)** | Política rígida de fases ([enquadramento-anvisa.md](enquadramento-anvisa.md)): Fase Pessoal sem distribuição externa; para Fase Pública, modularizar via *build flavor* para publicar apenas o núcleo documental (Caminho A) + consulta formal à ANVISA, ou obter regularização completa (AFE + Notificação/Registro) antes de expor motor analítico. | **Baixo (2)** |
| **REG-02** | Regulatório (Google Play) | **Rejeição ou suspensão na Google Play por Health Apps Policy:** Divergência entre a *Health Apps Declaration*, *Data Safety Form*, permissões no *merged manifest* e funcionalidades/textos da ficha da loja. | 2 | 3 | **Alta (6)** | Checklist de pré-publicação obrigatório: auditoria automatizada do *merged manifest*, Política de Privacidade HTML pública, declaração 100% aderente ao escopo publicado e ausência de SDKs não auditados. | **Baixo (2)** |
| **REG-03** | Regulatório (LGPD/ANPD) | **Ausência de base legal válida ou uso indevido de dados sensíveis (Art. 11):** Invocar legítimo interesse ou tutela da saúde indevidamente, ou vazar dados sensíveis via SDKs de analytics/crash. | 2 | 4 | **Alta (8)** | Consentimento granular explícito (Art. 11, I) com registro local de aceite/versão; proibição arquitetural de SDKs de anúncios/telemetria com PHI; política zero-knowledge no Drive. | **Baixo (2)** |
| **REG-04** | Regulatório (ANPD) | **Falha no prazo de comunicação de incidente (3 dias úteis — Res. CD/ANPD nº 15/2024):** Não detectar ou não responder a vulnerabilidade crítica de vazamento nas Fases Pública/Comercial. | 1 | 4 | **Moderada (4)** | Arquitetura Local-First + E2EE (elimina risco de vazamento centralizado em servidor); plano documentado de resposta a vulnerabilidades (canal de reporte de segurança + runbook de comunicação em < 72h). | **Baixo (1)** |

---

### 2.3. Riscos de Segurança e Privacidade (`SEC`)

| ID | Categoria | Descrição do Risco | P | I | Severidade | Mitigação Técnica e de Produto | Risco Residual |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- | :--- |
| **SEC-01** | Segurança | **Acesso físico não autorizado (celular emprestado na família ou perdido desbloqueado):** Terceiro abre o app e visualiza histórico de PSA e diagnósticos. | 3 | 3 | **Crítica (9)** | Bloqueio obrigatório via `BiometricPrompt` + `CryptoObject` (fallback `DEVICE_CREDENTIAL`), lock automático ao ir para background com timeout configurável via relógio monotônico e `FLAG_SECURE` contra preview no Recents/screenshots. | **Baixo (2)** |
| **SEC-02** | Segurança | **Extração de banco de dados em dispositivo com root / ADB / backup do sistema:** Invasor copia `/data/data/...` ou backup do Google Auto Backup e lê exames em texto claro. | 2 | 4 | **Alta (8)** | Room + **SQLCipher** (`net.zetetic:sqlcipher-android`) com chave 256-bit protegida por Android Keystore/StrongBox; Proto DataStore + **Google Tink**; `android:allowBackup="false"` e `dataExtractionRules` bloqueando cloud-backup e device-transfer. | **Baixo (2)** |
| **SEC-03** | Segurança | **Comprometimento da conta Google (phishing / sessão sequestrada):** Atacante acessa o Google Drive do usuário e tenta baixar dados clínicos do `appDataFolder`. | 2 | 4 | **Alta (8)** | **Criptografia E2EE client-side** (Envelope Encryption: AES-256-GCM + KEK derivada via Argon2id/PBKDF2 de passphrase exclusiva do usuário). Sem a passphrase ou Recovery Key, os blobs no Drive são criptograficamente opacos. | **Baixo (2)** |
| **SEC-04** | Segurança / Disponibilidade | **Perda irrecuperável de dados por esquecimento da Passphrase E2EE:** Usuário troca de celular, esquece a passphrase do backup e perde todo o histórico longitudinal de anos. | 3 | 3 | **Crítica (9)** | Mecanismo **Dual-Wrap** com **Chave de Recuperação (Recovery Key)** de 256 bits exibida no onboarding com verificação de cópia (guardar em papel/cofre) + possibilidade de rotação de passphrase enquanto o dispositivo original estiver desbloqueado + aviso explícito no opt-in. | **Moderado (4)** |
| **SEC-05** | Privacidade | **Vazamento via relatórios exportados (PDF/CSV) ou cache temporário:** Arquivo exportado para levar ao médico fica desprotegido em Downloads/WhatsApp ou permanece em cache acessível. | 3 | 3 | **Crítica (9)** | Exportação apenas via `FileProvider` com URI temporário (`FLAG_GRANT_READ_URI_PERMISSION`), limpeza automática do cache pós-exportação, opção de senha no PDF (quando aplicável) e diálogo de **exportação consciente** avisando que o arquivo sai do perímetro criptografado. | **Moderado (3)** |
| **SEC-06** | Privacidade | **Vazamento acidental em logs de sistema (`Logcat`), crash reports ou clipboard:** Valores de PSA ou nome do paciente impressos em exceções, `toString()` de data classes ou copiados para área de transferência. | 2 | 3 | **Alta (6)** | Regras R8/ProGuard removendo `Log.v/d/i` em release; sobrescrita de `toString()` em entidades clínicas para redactar valores; proibição de logging de payload; marcação `EXTRA_IS_SENSITIVE` caso haja cópia de Recovery Key. | **Baixo (2)** |

---

### 2.4. Riscos Técnicos (`TEC`)

| ID | Categoria | Descrição do Risco | P | I | Severidade | Mitigação Técnica e de Produto | Risco Residual |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- | :--- |
| **TEC-01** | Técnico | **Loop infinito ou sobreposição de `BiometricPrompt` em mudanças de ciclo de vida:** Rotação de tela, retorno rápido de background ou cancelamento pelo usuário trava o app ou exibe múltiplos prompts. | 3 | 2 | **Alta (6)** | Máquina de estados determinística em `ViewModel`/`SessionLockManager` com guarda de execução única (`AUTHENTICATING`), vinculação ao `ProcessLifecycleOwner` e transição para estado `LOCKED` passivo após cancelamento (re-disparo apenas por ação explícita do usuário). | **Baixo (1)** |
| **TEC-02** | Técnico | **Invalidação de chave do Android Keystore (`KeyPermanentlyInvalidatedException`):** Usuário cadastra nova digital/face no sistema ou remove bloqueio de tela, invalidando a chave que protege a DEK local do SQLCipher. | 2 | 4 | **Alta (8)** | Política explícita documentada em [seguranca.md](../architecture/seguranca.md): avaliação criteriosa de `setInvalidatedByBiometricEnrollment(false)` combinada com `AUTH_DEVICE_CREDENTIAL` ou fluxo de recuperação transparente da DEK via Passphrase E2EE / Recovery Key, nunca descartando silenciosamente o banco. | **Baixo (2)** |
| **TEC-03** | Técnico | **Corrupção ou instabilidade de criptografia em OEMs Android (ex.: bug histórico do `EncryptedSharedPreferences` / StrongBox lento):** Falha ao abrir preferências/chaves em aparelhos Samsung/Xiaomi/Motorola. | 2 | 3 | **Alta (6)** | **Não utilizar `EncryptedSharedPreferences`** (descontinuado pelo Google). Utilizar **Jetpack Proto DataStore + Google Tink**; tentar StrongBox com fallback automático para TEE (`StrongBoxUnavailableException`) e validação em matriz de dispositivos reais. | **Baixo (2)** |
| **TEC-04** | Técnico | **Conflito de sincronização ou corrupção de snapshot no Google Drive `appDataFolder`:** Dois dispositivos editam offline e sobrescrevem histórico de exames ao sincronizar. | 2 | 3 | **Alta (6)** | Versionamento de schema + ETag/`If-Match` no Drive + merge determinístico por UUID de exame e timestamp `updatedAt` (com detecção de conflito e preservação de ambos os registros em caso de divergência, nunca descarte silencioso). | **Baixo (2)** |

---

### 2.5. Riscos de Experiência do Usuário (`UX`)

| ID | Categoria | Descrição do Risco | P | I | Severidade | Mitigação Técnica e de Produto | Risco Residual |
| :--- | :--- | :--- | :---: | :---: | :---: | :--- | :--- |
| **UX-01** | UX | **Erro de digitação de valor ou unidade (ex.: vírgula vs. ponto decimal, 45 em vez de 4,5 ng/mL, ou PSA Livre maior que PSA Total):** Gera gráfico distorcido e alarme falso. | 3 | 3 | **Crítica (9)** | Validação semântica na entrada: impedir `PSA Livre > PSA Total`, solicitar confirmação explícita para valores extremos (ex.: > 20 ng/mL ou salto > 3x em relação ao exame anterior), normalizar vírgula/ponto (pt-BR) e exibir unidade (`ng/mL`) fixa e clara. | **Baixo (2)** |
| **UX-02** | UX | **Fricção excessiva para público mais velho (50–80+ anos):** Fontes pequenas, baixo contraste, fluxo complexo de passphrase/recovery key ou timeout de bloqueio agressivo causando abandono ou anotação insegura de senhas. | 3 | 2 | **Alta (6)** | Tipografia acessível (suporte a *font scaling* do Android, contraste WCAG AA/AAA), timeout padrão equilibrado (ex.: 1–2 min configurável), sync em nuvem estritamente opcional (app 100% funcional offline sem obrigar criação de passphrase complexa no primeiro uso). | **Moderado (3)** |
| **UX-03** | UX | **Ansiedade desnecessária (efeito nocebo) por cores ou textos alarmistas:** Uso de vermelho vibrante e mensagens catastróficas diante de oscilação leve de PSA. | 3 | 3 | **Crítica (9)** | Paleta sóbria e clínica (sem semáforo alarmista para variações pequenas); microcopy revisado sob diretrizes de comunicação em saúde (neutro, claro, encorajando conversa tranquila com o médico). | **Baixo (2)** |

---

## 3. Resumo de Prioridade de Controles Bloqueadores (v1)

Antes de qualquer uso real (mesmo na Fase Pessoal), os seguintes controles são **não negociáveis**:
1. **CLN-01 + CLN-02 + UX-01:** Gate de exclusão pós-diagnóstico, alerta de 5-ARI e validação de entrada (`PSA Livre <= PSA Total` + confirmação de outliers).
2. **SEC-01 + SEC-02 + TEC-01:** Room + SQLCipher + Keystore/Tink + `BiometricPrompt` com máquina de estados sem loops + `FLAG_SECURE` + `allowBackup="false"`.
3. **SEC-03 + SEC-04:** E2EE real com Dual-Wrap (Passphrase + Recovery Key) e aviso explícito zero-knowledge antes de ativar o Drive `appDataFolder`.
4. **REG-01 + REG-03:** Bloqueio absoluto de envio de dados clínicos a terceiros/IA e separação modular caso o projeto avance da Fase Pessoal para a Fase Pública.
