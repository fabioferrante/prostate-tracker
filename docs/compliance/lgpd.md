# Conformidade LGPD, ANPD e Políticas de Privacidade — Prostate Tracker

**Data de referência:** 05/12/2026  
**Legislação de referência:** Lei nº 13.709/2018 (LGPD), Resoluções CD/ANPD nº 2/2022, nº 15/2024 e nº 18/2024, e Google Play Health Apps & Data Safety Policies.

---

## 1. Aplicabilidade da LGPD por Fase do Projeto

| Fase | Incidência da LGPD | Fundamentação Jurídica |
| :--- | :--- | :--- |
| **Fase Pessoal** (uso exclusivo do desenvolvedor e núcleo familiar doméstico, sem fim econômico) | **Não aplicável legalmente** (porém adotada por *Privacy by Design*) | **Art. 4º, inciso I da LGPD:** a lei não se aplica ao tratamento de dados pessoais realizado por pessoa natural para fins exclusivamente particulares e não econômicos. |
| **Fase de Distribuição Pública** (gratuita na Google Play / terceiros) | **Aplicação integral** | A disponibilização do software ao público rompe a esfera exclusivamente particular; o desenvolvedor passa a figurar como agente de tratamento (ao menos quanto à arquitetura, telemetria, conta e eventuais incidentes). |
| **Fase Comercial** (assinatura, freemium, B2B/B2C) | **Aplicação integral + maior rigor regulatório** | Exploração econômica com tratamento de **dados pessoais sensíveis de saúde** (Art. 5º, II) frequentemente envolvendo **idosos** (público vulnerável), afastando dispensas simplificadas. |

> **Decisão arquitetural estruturante (Local-First + E2EE Zero-Knowledge):** O Prostate Tracker **não possui servidor backend próprio** para armazenar dados clínicos. Todos os dados residem criptografados no dispositivo do titular e, opcionalmente, cifrados ponta-a-ponta (E2EE) na pasta privada (`appDataFolder`) do Google Drive pertencente ao próprio usuário. Essa arquitetura minimiza drasticamente a exposição jurídica e o impacto de eventuais incidentes, mas **não elimina** as obrigações de transparência, consentimento, segurança do software (Art. 46) e direitos do titular nas Fases Pública e Comercial.

---

## 2. Mapeamento de Dados Pessoais e Sensíveis (Inventário)

Todos os dados clínicos coletados no Prostate Tracker enquadram-se como **dados pessoais sensíveis referentes à saúde** (LGPD, Art. 5º, inciso II).

| Categoria | Exemplos de Dados no App | Classificação LGPD | Armazenamento | Envio a Terceiros / IA |
| :--- | :--- | :--- | :--- | :--- |
| **Identificação e Perfil** | Nome/apelido, data de nascimento/idade, etnia (se opcionalmente informada para contexto epidemiológico). | Dado pessoal (etnia = **sensível**, Art. 5º, II). | Local (SQLCipher) + Drive E2EE (opcional). | **Nunca** sem ação explícita. |
| **Biomarcadores Laboratoriais** | PSA Total, PSA Livre, relação Livre/Total, data do exame, laboratório, método/ensaio, unidade, observações. | **Dado pessoal sensível de saúde** (Art. 5º, II). | Local (SQLCipher) + Drive E2EE (opcional). | **Nunca**. |
| **Contexto Clínico e Confundidores** | Histórico familiar de câncer de próstata, diagnóstico prévio (gate v1), uso de medicações (ex.: finasterida, dutasterida), sintomas urinários, volume prostático, eventos confundidores (prostatite, ITU, toque retal, ciclismo, ejaculação recente). | **Dado pessoal sensível de saúde** (Art. 5º, II). | Local (SQLCipher) + Drive E2EE (opcional). | **Nunca**. |
| **Anexos de Laudos** | PDFs ou fotos de exames laboratoriais anexados pelo usuário. | **Dado pessoal sensível de saúde** (Art. 5º, II). | Diretório privado criptografado (Tink) + Drive E2EE (opcional). | **Nunca**. |
| **Autenticação e Conta Google** | E-mail Google (OAuth/Identity), token de acesso restrito ao `drive.appdata`. | Dado pessoal comum / credencial. | DataStore criptografado (Tink) — apenas se Sync ativado. | Apenas Google Identity / Drive API. |
| **Biometria** | Impressão digital / reconhecimento facial. | **NÃO coletado nem armazenado pelo app.** | Gerenciado exclusivamente pelo TEE/StrongBox do SO via `BiometricPrompt`. | **Nunca**. |
| **Telemetria / Crash Logs** | Diagnósticos técnicos (se habilitados em fases futuras). | Dado técnico (deve ser 100% sanitizado de PHI/PII). | Desabilitado por padrão na v1. | **Proibido** enviar qualquer dado clínico. |

---

## 3. Bases Legais (Art. 11 da LGPD) e Vedações

### 3.1. Por que o Consentimento (Art. 11, I) é a única base legal válida para o app
- **Consentimento específico e destacado (Art. 11, inciso I):** Base legal primária e obrigatória para coleta, armazenamento local, processamento de histórico e ativação opcional de sincronização em nuvem. Deve ser fornecido pelo titular de forma livre, informada, inequívoca e para finalidades determinadas.
- **Por que "Legítimo Interesse" NÃO se aplica:** A LGPD **não prevê** o legítimo interesse (Art. 7º, IX) como base legal para dados pessoais sensíveis (Art. 11).
- **Por que "Tutela da Saúde" (Art. 11, II, 'f') NÃO se aplica:** A lei restringe expressamente a tutela da saúde a procedimentos realizados exclusivamente por **profissionais de saúde, serviços de saúde ou autoridade sanitária**. Um aplicativo independente operado pelo próprio paciente não pode invocar tutela da saúde.

### 3.2. Consentimento Granular (Arquitetura de Opt-in)
O aplicativo deve separar os consentimentos em controles independentes (nunca pré-marcados):
1. **Consentimento Principal (Obrigatório para uso):** Armazenamento e organização local dos dados de saúde no dispositivo, com ciência de que o app não substitui avaliação médica.
2. **Consentimento de Sincronização em Nuvem (Opcional — Opt-in):** Conexão com a conta Google para backup cifrado (E2EE) em `appDataFolder`, com ciência explícita do risco de perda irrecuperável em caso de esquecimento simultâneo da passphrase e da chave de recuperação.
3. **Consentimento de Recursos Futuros / IA Externa (Bloqueado na v1 — Opt-in estrito se existir no futuro):** Nenhum dado clínico pode ser enviado a APIs externas, modelos de IA generativa ou serviços de análise sem novo consentimento expresso, destacado, revogável e com pseudonimização prévia.

### 3.3. Vedação de Vantagem Econômica (Art. 11, § 4º)
A LGPD **proíbe expressamente** a comunicação ou o uso compartilhado entre controladores de dados pessoais sensíveis referentes à saúde com objetivo de obter vantagem econômica. Consequências obrigatórias para o Prostate Tracker:
- **Zero SDKs de publicidade (AdMob, Meta Pixel, etc.)** no aplicativo;
- **Zero venda, compartilhamento ou enriquecimento de perfis** com seguradoras, planos de saúde, laboratórios ou farmácias;
- Monetização futura (Fase Comercial), se houver, deve ocorrer exclusivamente via assinatura/licença paga pelo usuário ou licenciamento de software, jamais por monetização de dados.

---

## 4. Direitos do Titular (Art. 18 da LGPD) e Implementação no Produto

| Direito (Art. 18) | Como o Prostate Tracker atende nativamente |
| :--- | :--- |
| **Confirmação e Acesso (I e II)** | O titular visualiza integralmente todos os seus registros, metadados e anexos diretamente no aplicativo, offline. |
| **Correção (III)** | Edição livre de qualquer exame, data, unidade, medicação ou nota, com trilha de data da última modificação. |
| **Anonimização, bloqueio ou eliminação (IV e VI)** | Função **"Excluir Todos os Dados"** acessível nas Configurações, executando: (1) eliminação segura do banco SQLCipher e anexos locais; (2) revogação e destruição das chaves no Android Keystore; (3) exclusão remota explícita dos blobs no Google Drive `appDataFolder` (se conectado) + revogação do token OAuth. |
| **Portabilidade / Exportação Consciente (V)** | Exportação sob demanda em formato aberto estruturado (**JSON/CSV** para portabilidade técnica) e **PDF legível** para entrega ao urologista. **Exportação consciente:** antes de gerar/compartilhar o arquivo, o app exibe alerta claro informando que o arquivo exportado **não estará protegido pela criptografia interna do aplicativo** e que o compartilhamento (ex.: WhatsApp, e-mail) ocorre sob responsabilidade do titular. |
| **Informação sobre compartilhamento (VII)** | Tela "Privacidade e Dados" detalhando exatamente que nenhum dado sai do dispositivo, exceto blobs cifrados E2EE para o próprio Google Drive quando ativado. |
| **Revogação do Consentimento (IX)** | O usuário pode desativar o backup em nuvem a qualquer momento (com opção de apagar ou manter a cópia remota) ou encerrar o uso e apagar todos os dados locais sem fricção. |

---

## 5. Política de Retenção e Ciclo de Vida dos Dados

- **Dados Locais:** Retidos exclusivamente enquanto o usuário mantiver o aplicativo instalado e não acionar a exclusão. O app não impõe expiração automática sobre o histórico longitudinal, pois a série histórica de PSA ao longo de anos/décadas tem valor clínico direto para o paciente.
- **Dados no Google Drive (`appDataFolder`):** Mantidos sob controle da conta Google do usuário enquanto a sincronização estiver ativa. Se o usuário desinstalar o app sem acionar "Excluir dados da nuvem", os arquivos cifrados permanecem no `appDataFolder` do Google Drive até que o usuário os remova via configurações do Google Drive (*Gerenciar aplicativos*) ou reconecte o app. Essa regra deve constar claramente na Política de Privacidade.
- **Arquivos Temporários de Exportação:** Arquivos PDF/CSV criados no cache interno para compartilhamento via `FileProvider` devem ser removidos automaticamente após o término da sessão de compartilhamento ou na inicialização seguinte do app (retenção máxima < 24h em cache privado).

---

## 6. Segurança, Governança e Resoluções da ANPD

### 6.1. Segurança e Sigilo (Art. 46 da LGPD)
O controlador deve adotar medidas técnicas e administrativas aptas a proteger os dados pessoais de acessos não autorizados e de situações acidentais ou ilícitas. No Prostate Tracker, o cumprimento técnico do Art. 46 é especificado em [seguranca.md](../architecture/seguranca.md) (SQLCipher, Keystore/StrongBox, Tink, BiometricPrompt com `CryptoObject`, `FLAG_SECURE`, E2EE no Drive e `allowBackup="false"`).

### 6.2. Comunicação de Incidentes de Segurança (Art. 48 + Resolução CD/ANPD nº 15/2024)
- **Regra geral (RCIS — Res. CD/ANPD nº 15/2024):** Incidentes confirmados que possam acarretar **risco ou dano relevante** aos titulares devem ser comunicados à ANPD e aos titulares em até **3 dias úteis** contados da ciência do incidente.
- **Critério de risco relevante no Prostate Tracker:** A resolução considera indicadores diretos de risco relevante o envolvimento de **dados pessoais sensíveis** (saúde) e de **idosos** (público frequente do acompanhamento de PSA).
- **Impacto da arquitetura Zero-Knowledge:** Como o desenvolvedor não mantém servidor com dados dos usuários, um ataque à infraestrutura do desenvolvedor não expõe prontuários. Contudo, uma **vulnerabilidade crítica no aplicativo** (ex.: vazamento de dados clínicos em logs enviados a terceiros, falha criptográfica explorada em massa ou comprometimento da cadeia de suprimentos/build) configura incidente reportável nas Fases Pública e Comercial.
- **Obrigação documental:** Manter registro de incidentes por no mínimo **5 anos** (conforme Res. CD/ANPD nº 15/2024).

### 6.3. Encarregado pelo Tratamento de Dados (DPO — Resolução CD/ANPD nº 18/2024) e Agentes de Pequeno Porte (Resolução CD/ANPD nº 2/2022)
- **Armadilha de conformidade:** A Resolução CD/ANPD nº 2/2022 dispensa agentes de pequeno porte (ME/EPP/startups) da indicação obrigatória de Encarregado (DPO) e concede prazo em dobro para comunicação de incidentes — **EXCETO quando o agente realiza tratamento de alto risco** (Art. 4º da Res. CD/ANPD nº 2/2022).
- **Avaliação para o Prostate Tracker:** Nas Fases Pública (em escala) e Comercial, o tratamento reúne critérios de **alto risco** (dados sensíveis de saúde + público vulnerável/idosos + potencial larga escala). Portanto, **NÃO se deve contar com a dispensa de agente de pequeno porte**. Ao entrar em Fase Comercial (ou distribuição pública em escala), recomenda-se:
  1. Nomear formalmente um **Encarregado (DPO)** (pessoa física ou jurídica externa, prevenindo conflito de interesses conforme Res. CD/ANPD nº 18/2024);
  2. Publicar identidade e canal direto de contato do Encarregado no app e na Política de Privacidade;
  3. Manter **Relatório de Impacto à Proteção de Dados Pessoais (RIPD / DPIA)** atualizado (Art. 38 da LGPD).

---

## 7. Política Específica para Google Drive (`appDataFolder`)

1. **Escopo mínimo (Princípio da Necessidade — Art. 6º, III):** Solicitar exclusivamente `https://www.googleapis.com/auth/drive.appdata`. O app **nunca** solicita acesso a arquivos comuns do Drive do usuário (`drive`, `drive.readonly` ou `drive.file`).
2. **Isolamento e Criptografia:** Os dados enviados ao `appDataFolder` são ocultos da interface normal do Google Drive e chegam aos servidores do Google já **criptografados ponta-a-ponta (E2EE)** com chaves controladas exclusivamente pelo usuário. O Google atua como provedor de armazenamento de blobs opacos contratado pelo próprio usuário, sem capacidade técnica de ler o conteúdo clínico.
3. **Transferência Internacional de Dados (Art. 33 da LGPD):** A infraestrutura do Google Drive pode armazenar dados fora do Brasil. O usuário deve ser informado de forma clara na Política de Privacidade antes de habilitar a sincronização (consentimento específico e destacado — Art. 33, VIII, além das cláusulas contratuais do Google).

---

## 8. Requisitos da Google Play (Health Apps Policy & Data Safety)

Para qualquer publicação na Google Play (Fase Pública ou Comercial), o projeto deve cumprir cumulativamente:

1. **Health Apps Declaration (`Policy > App content > Health Apps`):**
   - Declarar com absoluta veracidade as categorias aplicáveis (ex.: *Healthcare Services and Management* / *Disease Prevention* ou *Medical Reference*, evitando marcar *Medical Device Apps* ou *Clinical Decision Support* se o app for publicado no Caminho A sem regularização ANVISA — e alinhando 100% o conteúdo do app à categoria declarada).
   - **Auditoria do *Merged Manifest*:** Garantir que nenhuma dependência de terceiros injete permissões sensíveis de saúde (ex.: `ACTIVITY_RECOGNITION`, Health Connect) sem necessidade e sem declaração correspondente.
2. **Data Safety Form:**
   - Declarar se há coleta/transmissão de dados (caso o sync com Drive seja apenas entre o app e a conta pessoal do usuário via API oficial, verificar as orientações vigentes do Play Console para declaração de backup em nuvem do usuário, informando criptografia em trânsito e opção de exclusão de dados).
   - Garantir que o formulário coincida 100% com o comportamento real do APK/AAB (zero SDKs ocultos).
3. **Política de Privacidade Pública:**
   - URL pública, permanente, em página HTML navegável (não PDF, sem geofencing), acessível tanto na ficha da loja quanto dentro do aplicativo.
   - Deve detalhar em linguagem simples (acessível a idosos): quais dados são tratados, finalidade, armazenamento local criptografado, funcionamento do E2EE no Google Drive, ausência de compartilhamento comercial/IA, direitos do titular e canal de contato/DPO.
4. **Disclaimers obrigatórios na loja e no app:**
   - Caso publicado fora do regime de dispositivo médico (Caminho A), exibir de forma proeminente na ficha da loja e no onboarding que o aplicativo não é um dispositivo médico, não realiza diagnóstico nem substitui acompanhamento urológico.
