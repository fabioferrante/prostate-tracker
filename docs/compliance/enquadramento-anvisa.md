# Enquadramento Regulatório Sanitário (ANVISA) — Prostate Tracker

**Data de referência:** 05/12/2026  
**Escopo:** Análise regulatória de Software como Dispositivo Médico (SaMD) no Brasil para o aplicativo Android nativo **Prostate Tracker** (acompanhamento longitudinal de PSA com escopo preventivo/pré-diagnóstico na v1).  
**Aviso metodológico:** Este documento constitui análise técnica e regulatória de engenharia para orientação de arquitetura e estratégia de produto. Antes de qualquer distribuição pública ou comercialização no Brasil, é obrigatória revisão por advogado regulatório sanitário e, em caso de zona cinzenta, peticionamento de consulta formal de enquadramento junto à ANVISA.

---

## 1. Base Normativa Vigente Verificada

A avaliação regulatória no Brasil para aplicativos de saúde baseia-se no seguinte arcabouço:

| Norma | Ementa / Escopo | Impacto no Prostate Tracker |
| :--- | :--- | :--- |
| **Lei nº 6.360/1976** | Vigilância sanitária sobre medicamentos, insumos e produtos para a saúde. | Estabelece que nenhum produto submetido à vigilância sanitária pode ser industrializado, exposto à venda ou entregue ao consumo (inclusive gratuitamente) sem registro/regularização prévia. |
| **RDC nº 657/2022 (ANVISA)** | Regularização de Software como Dispositivo Médico (**SaMD**). | Define SaMD, lista exclusões expressas (Art. 1º, § 2º — incluindo softwares de bem-estar), estabelece regras de desenvolvimento interno (*in-house*) por serviços de saúde (Art. 5º), rotulagem/instruções de uso eletrônicas e controle de atualizações. |
| **RDC nº 751/2022 (ANVISA)** | Classificação de risco, regimes de notificação/registro e rotulagem de dispositivos médicos. | Introduz a **Regra 11** do Anexo I (classificação específica de SaMD em Classes I, II, III ou IV conforme o impacto na decisão diagnóstica ou terapêutica). |
| **RDC nº 848/2024 (ANVISA)** | Requisitos essenciais de segurança e desempenho aplicáveis a dispositivos médicos. | Exige demonstração documentada de segurança, desempenho clínico, gestão de riscos e confiabilidade de software durante todo o ciclo de vida. |
| **RDC nº 665/2022 (ANVISA)** | Boas Práticas de Fabricação (BPF) de produtos médicos e IVD. | Harmonizada com a **ISO 13485**; exigida para fabricantes de dispositivos médicos regularizados, com Certificação de BPF (CBPF) obrigatória para Classes III e IV. |

---

## 2. Critérios de Enquadramento como SaMD: Finalidade Pretendida vs. Disclaimer

### 2.1. O que define um SaMD (RDC nº 657/2022)
Um software é enquadrado como **SaMD** quando atende à definição de dispositivo médico operando de forma independente de hardware médico físico, sendo destinado pelo fabricante a uma ou mais finalidades médicas: **prevenção, diagnóstico, tratamento, reabilitação ou anticoncepção**.

### 2.2. Exclusões expressas (Art. 1º, § 2º da RDC nº 657/2022)
A RDC nº 657/2022 **não se aplica** a:
1. **Softwares para Bem-Estar (*Wellness*):** destinados exclusivamente a encorajar, manter ou monitorar bem-estar geral e hábitos saudáveis, **desde que sem finalidade de prevenção, diagnóstico, tratamento, reabilitação ou anticoncepção**.
2. **Produtos não regulados:** constantes em lista oficial de produtos isentos da ANVISA.
3. **Gestão administrativa e financeira** de serviços de saúde.
4. **Processamento de dados demográficos/epidemiológicos** sem finalidade clínica individual.
5. **Softwares embarcados** (*embedded*) em hardware médico físico (regularizados junto ao equipamento).

### 2.3. Alerta Crítico: Por que um "Disclaimer" NÃO blinda o produto
> **Ponto cego frequente em projetos de saúde digital:** A crença de que inserir um aviso *"Este aplicativo não é um dispositivo médico e não substitui consulta médica"* evita o enquadramento pela ANVISA é **juridicamente falsa**.

A ANVISA (alinhada ao IMDRF e à prática da FDA/EMA) avalia a **finalidade pretendida objetiva**, inferida a partir do conjunto de:
- Funcionalidades efetivamente entregues (algoritmos, cálculos derivados, alertas, semáforos de risco);
- Interface do usuário (cores de alerta vermelho/amarelo, rótulos como "Risco Elevado", "Alterado", "Sugestivo de...");
- Descrição na loja de aplicativos (Google Play), site, materiais de divulgação e documentação.

Se o Prostate Tracker receber valores de PSA, idade, volume prostático e medicações (ex.: inibidores de 5-alfa-redutase) e **calcular/interpretar risco individualizado de câncer de próstata ou sugerir investigação/biópsia**, ele **atua como SaMD**, independentemente de qualquer disclaimer na tela inicial.

### 2.4. Enquadramento pela Regra 11 da RDC nº 751/2022 (se classificado como SaMD)
A **Regra 11** do Anexo I da RDC nº 751/2022 estabelece:
- **Classe I (Notificação):** SaMD com finalidade médica que não fornece informações para tomada de decisão diagnóstica ou terapêutica. *(Raramente aplicável a softwares que analisam biomarcadores oncológicos.)*
- **Classe II (Notificação):** SaMD destinado a fornecer informações utilizadas para tomada de decisões diagnósticas ou terapêuticas, cujo erro **não** possa causar deterioração grave da saúde, intervenção cirúrgica ou morte.
- **Classe III (Registro + CBPF):** SaMD cujas decisões orientadas possam causar **deterioração grave da saúde do paciente** ou **intervenção cirúrgica**.
- **Classe IV (Registro + CBPF):** SaMD cujas decisões orientadas possam causar **morte** ou **deterioração irreversível da saúde**.

**Análise crítica para o domínio de PSA / Câncer de Próstata:**
O câncer de próstata é uma **condição clínica séria/grave**. Sob a lógica do IMDRF N12 (que fundamenta a Regra 11):
- Se o app apenas **informa** o paciente ou médico sobre tendências históricas de PSA sem prescrever conduta e com a decisão final integralmente dependente do urologista e de exames confirmatórios, tende a enquadrar-se em **Classe II (Notificação)** — **desde que** configurado como ferramenta informativa/auxiliar de baixa autonomia.
- Porém, se o app **estratificar risco de malignidade** ou **recomendar/desencorajar investigação invasiva** (ex.: induzir biópsia prostática — procedimento invasivo com risco de sepse/sangramento — ou gerar falsa tranquilidade que atrase diagnóstico de câncer clinicamente significativo, levando a doença metastática), há risco real de a ANVISA enquadrá-lo como **Classe III (Registro obrigatório + CBPF)**!
- **Importante sobre o bloqueio v1 (pré-diagnóstico):** Bloquear o motor preventivo para pacientes já diagnosticados com câncer de próstata (evitando uso em vigilância ativa, recidiva bioquímica pós-prostatectomia ou pós-radioterapia) é uma **medida clínica e regulatória excelente**, pois o monitoramento pós-tratamento oncológico eleva drasticamente a gravidade de um erro (aproximando-se de Classe III/IV). Ainda assim, o rastreamento pré-diagnóstico com interpretação clínica continua na zona de SaMD se distribuído ao público.

---

## 3. Análise Obrigatória por Fase do Projeto

Abaixo apresenta-se a análise regulatória separada e sem ambiguidades para os três estágios possíveis do Prostate Tracker. **Nenhuma dispensa de regularização é presumida sem fundamentação jurídica explícita.**

### 3.1. Fase 1: Fase Pessoal (Uso Estritamente Pessoal e Familiar)

- **Cenário:** O desenvolvedor constrói o aplicativo exclusivamente para uso próprio e de familiares próximos (ex.: pai, irmão), sem publicação em lojas (Google Play, F-Droid), sem disponibilização pública em repositórios como produto pronto ao consumidor, sem cessão/doação a terceiros externos e sem qualquer finalidade econômica ou prestação de serviço assistencial.
- **Enquadramento Jurídico:**
  - **Fora do escopo de exigência de registro/notificação da ANVISA**, com fundamento na **ausência de colocação no mercado ou entrega ao consumo** (Art. 12 da Lei nº 6.360/1976: *"Nenhum dos produtos de que trata esta Lei [...] poderá ser industrializado, exposto à venda ou entregue ao consumo antes de registrado no Ministério da Saúde"*).
  - **Esclarecimento técnico importante:** Essa não incidência **NÃO** decorre do Art. 5º da RDC nº 657/2022 (*desenvolvimento interno / in-house*), pois o Art. 5º aplica-se exclusivamente a **serviços de saúde** (hospitais, clínicas e redes assistenciais sob CNES/CNPJ). Na Fase Pessoal, a não incidência decorre do exercício privado/doméstico sem distribuição a terceiros.
- **Limites rígidos que, se violados, encerram a Fase Pessoal imediatamente:**
  - Enviar o APK para amigos, conhecidos, médicos ou pacientes fora do núcleo familiar doméstico;
  - Publicar em Google Play (mesmo em trilha de teste aberto/fechado amplo ou gratuito);
  - Cobrar qualquer valor ou oferecer como serviço.
- **Obrigações de engenharia recomendadas já na Fase Pessoal:**
  - Bloqueio explícito do motor preventivo para pacientes com diagnóstico prévio de câncer de próstata;
  - Transparência matemática total (mostrar fórmulas, referências médicas de diretrizes SBU/AUA/EAU e aviso de que fatores confundidores — prostatite, ITU, ejaculação recente, ciclismo, toque retal, finasterida/dutasterida — alteram o PSA);
  - Documentação de arquitetura e gestão de riscos (base pronta caso evolua de fase).

### 3.2. Fase 2: Fase de Distribuição Pública (Gratuita — ex.: Google Play, Open Source compilado)

- **Cenário:** O aplicativo é disponibilizado gratuitamente ao público geral (Google Play, site próprio ou loja alternativa), sem monetização.
- **Alerta Jurídico Crucial:** **Gratuidade NÃO isenta da ANVISA.** A Lei nº 6.360/1976 e a RDC nº 657/2022 incidem sobre a entrega ao consumo e disponibilização a terceiros, inclusive gratuita ou por doação.
- **Caminhos juridicamente válidos nesta fase (decisão obrigatória de produto):**

| Caminho | Descrição | Status ANVISA | Trade-off de Produto |
| :--- | :--- | :--- | :--- |
| **Caminho A — Escopo Estritamente Documental ("Diário de Exames")** | Remover qualquer motor de inferência diagnóstica, alertas de risco personalizados, cálculos prescritivos ou sugestões de conduta. O app funciona apenas como **repositório criptografado de laudos/valores de PSA**, gráficos cronológicos neutros (sem faixas de risco "perigo/normal" personalizadas como diagnóstico) e biblioteca educativa genérica com citação de sociedades médicas. | **Candidato a não-SaMD** (organização pessoal de registros de saúde), **recomendando-se confirmação prévia** via formulário de enquadramento da ANVISA para eliminar risco jurídico. | Perde o diferencial de alertas/estratificação clínica; mantém altíssimo valor como cofre longitudinal seguro para levar ao urologista. |
| **Caminho B — Manter Motor Preventivo / Cinética Interpretativa** | Manter cálculos clínicos derivados da v1 (`%fPSA`, PSA Velocity — `PSAV` via OLS, densidade de PSA — `PSAD` e monitoramento a partir do *nadir* sob 5-ARI; observando que `PSADT` — eventual v2 oncológica — e ajuste multiplicativo `×2` de 5-ARI estão excluídos da v1) e alertas/orientações baseadas em perfil de risco. | **Provável SaMD (Regra 11 — Classe II ou III)**. **Proibido publicar sem regularização prévia na ANVISA** (Notificação ou Registro) e sem pessoa jurídica habilitada (AFE). | Mantém inteligência clínica, mas exige estrutura empresarial, custos regulatórios e prazo de regularização (meses a >1 ano). |

- **Exigência adicional da plataforma (Google Play):** Independentemente do caminho escolhido, a publicação na Google Play obriga o preenchimento da **Health Apps Declaration** (seção *App content*), com risco de remoção imediata caso haja inconsistência entre a declaração, o manifesto do app e as alegações da loja.

### 3.3. Fase 3: Fase Comercial (Monetização B2C, Assinatura, Freemium ou B2B)

- **Cenário:** Exploração econômica do aplicativo (assinatura, compras no app, licenciamento para clínicas/médicos ou plano corporativo).
- **Enquadramento:**
  - Se operar com **Caminho B (inteligência clínica / suporte à decisão / estratificação de risco)**: enquadramento pleno como **SaMD** sob **RDC nº 657/2022** e **RDC nº 751/2022** (Classe II por Notificação ou Classe III por Registro, conforme parecer formal de enquadramento).
  - Se operar com **Caminho A (estritamente cofre/diário pessoal sem função médica)**: ainda assim exige parecer jurídico formal e validação de enquadramento na ANVISA, pois qualquer funcionalidade de "prevenção" comercializada atrai fiscalização sanitária.
- **Requisitos regulatórios e de qualidade obrigatórios para comercialização como SaMD:**
  1. **Regularização Empresarial:** Constituição de Pessoa Jurídica (CNPJ) no Brasil com **Autorização de Funcionamento de Empresa (AFE)** na ANVISA para atividade de fabricante (ou detentor de registro) de dispositivos médicos e **Responsável Técnico (RT)** habilitado no conselho de classe pertinente.
  2. **Sistema de Gestão da Qualidade (SGQ):** Conformidade com a **RDC nº 665/2022** (BPF de Dispositivos Médicos) e **ISO 13485** (certificação de BPF — CBPF — obrigatória pela ANVISA se o produto for Classe III ou IV).
  3. **Normas Técnicas de Engenharia de Software Médico:**
     - **IEC 62304:** Processos de ciclo de vida de software médico (planejamento, requisitos, arquitetura, verificação, gerenciamento de configuração, resolução de problemas e controle de software de terceiros/SOUP — como Room, SQLCipher, Tink, Compose).
     - **ISO 14971:** Gerenciamento de riscos aplicado a dispositivos médicos (rastreabilidade de cada perigo clínico até controles implementados e verificados).
     - **IEC 82304-1:** Segurança e validação de produto de software de saúde independente (requisitos de uso, instruções de uso, cibersegurança, integridade de dados e validação clínica/de produto).
     - **IEC 62366-1:** Engenharia de usabilidade para dispositivos médicos (mitigação de erros de uso, ex.: digitação de unidade errada ng/mL vs µg/L, leitura equivocada de gráfico por idosos).
  4. **Requisitos Essenciais (RDC nº 848/2024) e Avaliação Clínica:** Dossiê Técnico completo demonstrando segurança, desempenho, evidência clínica (revisão de literatura/diretrizes ou estudo clínico se aplicável) e cibersegurança.
  5. **Pós-Mercado e Controle de Atualizações (RDC nº 657/2022):**
     - Tecnovigilância (notificação de eventos adversos e queixas técnicas via NOTIVISA);
     - Processo formal de controle de mudanças: atualizações que alterem finalidade, algoritmos clínicos ou classe de risco exigem peticionamento prévio à ANVISA; correções de bugs/segurança exigem rastreabilidade documental no SGQ;
     - Instruções de Uso eletrônicas (eIFU) e rotulagem digital em conformidade com a RDC 657/2022 e RDC 751/2022 (identificação do fabricante, versão, número de regularização ANVISA, requisitos mínimos de hardware/SO, procedimentos de atualização).

---

## 4. Fronteiras de Linguagem e Funcionalidade (Mapa de Risco Regulatório)

Esta matriz orienta o time de Produto, UX e Engenharia sobre **exatamente** quais recursos ou escolhas textuais empurram o Prostate Tracker para a classificação de SaMD (e de Classe II para Classe III).

| Dimensão | Zona de Menor Risco Regulatório (Organizador / Educacional) | Zona Cinzenta (Exige Consulta Formal à ANVISA) | Zona de Alto Risco (SaMD Inequívoco — Classe II / III) |
| :--- | :--- | :--- | :--- |
| **Visualização de PSA** | Tabela e gráfico cronológico neutro dos valores digitados pelo usuário, exibindo o intervalo de referência *do próprio laudo* informado pelo usuário. | Gráfico com linha de referência fixa (ex.: 4,0 ng/mL) sem contextualização individualizada. | Semáforo de risco (verde/amarelo/vermelho) atribuindo status clínico ("Alto Risco", "Suspeita Oncológica"). |
| **Cálculos Derivados** | Nenhum cálculo clínico interpretativo (ou apenas variação numérica simples entre dois exames sem juízo de valor). | Exibição de razão PSA Livre/Total como dado bruto acompanhado de explicação puramente enciclopédica. | Cálculo automatizado de **PSA Velocity (`PSAV`)**, **Densidade de PSA (`PSAD`)**, monitoramento do ***nadir* sob 5-ARI** (ou, em eventual v2 oncológica, `PSADT`) gerando alertas clínicos. *(Nota: `PSADT` e ajuste multiplicativo `×2` por 5-ARI são excluídos da v1.)* |
| **Recomendações de Ação** | "Leve este histórico impresso ou em PDF ao seu urologista." / Lembrete agendado manualmente pelo próprio usuário. | "Valores acima de X costumam ser discutidos com o médico." | "Procure um urologista com urgência", "Indicação de ressonância/biópsia", "Repita o exame em 3 meses" (intervalo definido por algoritmo). |
| **Perfil Clínico (V1)** | Registro de notas livres do usuário sobre medicações e histórico familiar para consulta própria. | Questionário de fatores de risco (idade, etnia, histórico familiar) apenas armazenado no resumo PDF. | Motor de regras que altera limiares de alerta conforme idade, histórico familiar, etnia ou uso de 5-ARI. |
| **Linguagem de Interface** | "Registro de Exame", "Histórico", "Anotações", "Resumo para Consulta". | "Acompanhamento Preventivo", "Monitoramento de PSA". | "Diagnóstico", "Rastreamento Inteligente", "Detecção Precoce", "Avaliação de Risco de Câncer". |

---

## 5. Decisões Regulatórias Recomendadas para a Arquitetura Atual

1. **Separação Arquitetural (Modularização de Domínio):** Isolar fisicamente no código-fonte o **módulo de registro/histórico/exportação** do **módulo de motor analítico/preventivo** (feature flag em tempo de compilação / *build flavor*). Assim, caso se decida publicar uma versão gratuita na Google Play (Fase 2) antes de obter regularização ANVISA, é possível compilar uma variante estritamente documental (Caminho A) sem reescrever o app.
2. **Trava Clínica Inviolável na v1:** Manter o bloqueio do motor preventivo para usuários que declarem diagnóstico prévio de câncer de próstata, cirurgia (prostatectomia) ou radioterapia prostática, exibindo explicação clara de que o monitoramento oncológico pós-tratamento exige protocolos médicos específicos.
3. **Rastreabilidade desde o Dia 1:** Manter versionamento rigoroso de requisitos, decisões clínicas, matriz de riscos ([matriz-riscos.md](matriz-riscos.md)) e testes automatizados das fórmulas. Mesmo na Fase Pessoal, isso reduz drasticamente o esforço de adequação à IEC 62304 / ISO 14971 caso o projeto evolua para a Fase Comercial.
