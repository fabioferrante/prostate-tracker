# A1-06 — Relatório Executivo do Bloco A.1

**Projeto:** Prostate Tracker  
**Etapa:** Bloco A.1 — Priorização e Validação das Recomendações Clínicas (READ-ONLY)  
**Data:** 09/12/2026  
**Integridade do repositório:** Nenhum arquivo de código, teste, banco, configuração ou documentação existente foi alterado. Criados exclusivamente os 6 documentos de auditoria em `docs/audits/block_a1/`.

---

## 1. Conclusões Principais

1. **Fontes primárias confrontadas diretamente:** Das 8 diretrizes catalogadas, **6 foram verificadas diretamente em portais oficiais/primários** (`EAU_2026`, `ACS_2026`, `AUA_SUO_2026`, `USPSTF_2018`, `UK_NSC_NICE_2026`, `MS_INCA_BR`, além de PCPT/REDUCE e NHS/Mayo para 5-ARI e pré-analítico) e **2 tiveram verificação parcial** por restrição de acesso ao PDF integral (`BR_CONJUNTAS_2026` — comunicados oficiais verificados; `NCCN_2026` — exige login em `nccn.org`).
2. **Intervalos artificiais identificados no código atual:**
   - `BR_CONJUNTAS_2026` emite `2..4` e `4..8` anos no código, sem respaldo em prazo numérico rígido na fonte acessível.
   - `USPSTF_2018` emite `2..4` anos no código, contradizendo o texto oficial (que não define algoritmo prescritivo de periodicidade).
   - `EAU_2026` adiciona piso de `4` anos e ramo intermediário `2..4` anos que são aproximações do desenvolvedor além dos marcos literais da EAU (`2 anos` vs. `até 8 anos`, força *Weak*).
   - `UK_NSC_NICE_2026` no código verifica apenas `BRCA2 + 45–61a`, omitindo o critério adicional de **histórico familiar** publicado na decisão final de maio/2026.
3. **Classificação P0–P5 validada para todas as 30 regras:** Apenas **4 regras** (`RULE-ABS-001`, `RULE-PRE-001`, `RULE-PRE-002`, `RULE-FREQ-001`) podem originar **sugestões temporais condicionais opt-in**, e somente quando atendem integralmente às travas de diretriz, faixa etária e completude de dados. As outras 26 regras são bloqueios (`P0`), encaminhamentos presenciais sem data (`P1`) ou informações educativas (`P5`).
4. **Precedência clínica definida:** `P0 (Bloqueio) > P1 (Avaliação prioritária) > P3 (Condicionantes pré-analíticos/5-ARI) > P2 (Confirmação) > P4 (Periodicidade) > P5 (Informativo)`. Foram mapeados os conflitos hoje desprotegidos no motor (`RULE-PRE-002` vs. `RULE-FREQ-001`, `RULE-PRE-001` vs. `RULE-FREQ-001` e `RULE-PRE-001` vs. `RULE-ABS-001`).
5. **Política de produto recomendada:** Adotar modelo estritamente **opt-in**, separando *Recomendação clínica*, *Sugestão de acompanhamento*, *Lembrete confirmado pelo usuário* e *Lembrete manual pessoal*, com notificações de conteúdo neutro na tela bloqueada e zero participação do `USER-INDICATOR-001`.

---

## 2. Riscos Remanescentes

| Risco | Severidade | Mitigação Requerida |
| :--- | :---: | :--- |
| Emissão de lembrete de rotina de 2–8 anos durante estabilização de 5-ARI (`< 6m`) ou exame contaminado (`RULE-PRE-001`) | **Alta** | Corrigir guarda de `RULE-FREQ-001` no motor (`MT-01`) antes de qualquer agenda |
| Criação de datas automáticas em `BR_CONJUNTAS_2026` ou `USPSTF_2018` sem prazo publicado na fonte | **Alta** | Aprovar Decisões **D1** e **D4** antes do Bloco A.2 |
| Contagem incorreta de `4–6 semanas` em ITU/prostatite a partir da data do exame em vez da resolução clínica | **Alta** | Aprovar Decisão **D7** (`resolvedDate`) e bloquear cálculo automático sem data de resolução |
| Falha silenciosa de persistência ao alternar diretriz `A → B → A` ou editar sintomas/volume/lab (`DA-02`, `DA-03`) | **Média-Alta** | Corrigir `inputDigestSha256` e estratégia de `snapshotId` no Bloco A.2 |
| Leitura literal não verificada do PDF integral de `BR_CONJUNTAS_2026` e `NCCN_2026` | **Média** | Conferir PDFs oficiais (se disponíveis pelo proprietário) para validar `4–6 semanas` (D2) e detalhes NCCN |
| Dupla conversão de `detectionLimitNgMl` quando `isUndetectable = true` e unidade `NG_DL`/`PG_ML` (`MT-03`) | **Média** | Corrigir no Estágio 1 do `DefaultClinicalEngine` no Bloco A.2 |

---

## 3. Decisões Necessárias Antes do Bloco A.2

O proprietário precisa aprovar ou ajustar as **9 decisões** detalhadas em `A1-04` ([decisoes-pendentes-proprietario.md](file:///d:/dev/projetos/antigravity/prostate_tracker/docs/audits/block_a1/decisoes-pendentes-proprietario.md)):
- **D1:** Periodicidade em `BR_CONJUNTAS_2026` (recomendado: remover `2..4`/`4..8` automáticos, manter qualitativo/manual).
- **D2:** Janela `4–6 semanas` em `RULE-ABS-001` (`BR_CONJUNTAS_2026`) — manter como sugestão opt-in ou exigir confirmação no PDF oficial.
- **D3:** `EAU_2026` — restringir sugestões temporais aos marcos literais (`2 anos` e `até 8 anos`).
- **D4:** `USPSTF_2018` — remover `2..4` anos artificiais.
- **D5:** `UK_NSC_NICE_2026` — exigir histórico familiar junto a *BRCA2* (45–61a).
- **D6:** 5-ARI — orientação dedicada para 1ª alta sobre *nadir* (sem prazo fixo) + intervalo mínimo `>= 14d` em `RULE-PRE-003B`.
- **D7:** Interferências pré-analíticas — campo opcional `resolvedDate` para infecções/prostatite.
- **D8:** Escolha de data em faixas — opt-in com escolha do usuário (sem agendamento automático).
- **D9:** Autorizar correção das 5 pendências de fundação (`MT-01..03`, `DA-02..03`) no Bloco A.2.

---

## 4. Sequência Técnica Recomendada (Aguardando Autorização)

1. **Aprovação do Bloco A.1 pelo proprietário** (respostas às decisões `D1–D9`).
2. **Bloco A.2 — Saneamento de Fundação e Contrato Temporal Tipado:**
   - Corrigir `MT-01`, `MT-02`, `MT-03`, `DA-02`, `DA-03`.
   - Aplicar as decisões aprovadas em `:core:guidelines` e `:core:clinical-engine`.
   - Introduzir o contrato tipado `TemporalFollowUpGuidance` (puro JVM, determinístico, versionado) e novos testes unitários (`TC-051+`).
3. **Bloco B — Especificação e Implementação da Agenda Opt-In e Notificações Locais:**
   - Persistência criptografada de lembretes (vinculados ao `snapshotId`, com revogação automática em `P0`/`P1`/novo exame/mudança de diretriz).
   - Agendamento offline (`WorkManager`) com notificações neutras na tela bloqueada.
   - UI fiel ao primeiro design Stitch + testes unitários e instrumentados.

> **Estado atual:** Execução encerrada no Bloco A.1. Nenhum código ou documento pré-existente foi alterado. Aguardando aprovação explícita para iniciar o Bloco A.2.
