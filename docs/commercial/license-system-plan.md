# Prostate Tracker — Planejamento do Sistema de Licenciamento Comercial

> **STATUS:** Documento de **planejamento arquitetural futuro**. Nenhuma infraestrutura de pagamento in-app, servidor de licenças ou bloqueio/paywall está implementada nesta etapa.

---

## 1. Contexto e Separação de Licenças

- **Licença do código próprio (não comercial):** **PolyForm Noncommercial License 1.0.0** (`SPDX: PolyForm-Noncommercial-1.0.0`, texto oficial em [LICENSE](../../LICENSE), fonte oficial: `https://polyformproject.org/licenses/noncommercial/1.0.0`). Esta é uma licença *source-available* de uso estritamente não comercial — **não** é uma licença aprovada pela OSI.
- **Dependências de terceiros:** permanecem submetidas exclusivamente às suas respectivas licenças originais (ver [NOTICE](../../NOTICE)).
- **Licença comercial separada:** concessão adicional para uso/distribuição comercial, cujas 10 cláusulas contratuais permanecem em rascunho sujeito à aprovação final do proprietário (ver [COMMERCIAL-LICENSE.md](../../COMMERCIAL-LICENSE.md)).

---

## 2. Componentes Planejados (Arquitetura Futura)

### 2.1 Registro de Licença
Estrutura de controle interno (fora do APK) para rastrear cada licença emitida:
- `licenseId`: identificador único e não secreto (ex.: UUID v7 ou código legível prefixado).
- `holderName` / `holderContact`: identificação do titular da licença.
- `licenseTier`: modalidade (`INDIVIDUAL` ou `ENTERPRISE`, a ser definida nas cláusulas pendentes).
- `issuedAt`: data/hora UTC de emissão.
- `status`: `PENDING_PAYMENT`, `ACTIVE`, `REVOKED`, `EXPIRED` (quando aplicável).
- `paymentRecordId`: referência imutável ao registro de pagamento validado.
- `updatePolicy`: regras de elegibilidade a atualizações (conforme decisão contratual pendente).
- `installationLimit`: limite de instalações/dispositivos (quando aprovado).
- `auditHistory`: histórico append-only de emissão, alterações, transferências ou revogações.

### 2.2 Registro de Pagamento (Manual — 49 USDC na Arbitrum One)
Cada pagamento validado on-chain conforme [pagamento-licenca-comercial-usdc.md](../continuity/pagamento-licenca-comercial-usdc.md) deve persistir:
- `txHash`: hash completo da transação confirmada na **Arbitrum One**.
- `logIndex`: índice exato do evento ERC-20 `Transfer` dentro do recibo da transação.
- `network` / `chainId`: `Arbitrum One` / `42161`.
- `tokenContract`: `0xaf88d065e77c8cC2239327C5EDb3A432268e5831` (USDC nativo Circle).
- `recipientAddress`: `0x805579b20bd3ad531e88a06230b1e8873c6eea6f`.
- `validatedAmountRaw`: `49000000` (`49.000000 USDC`, 6 casas decimais).
- `confirmedAt`: data/hora UTC da confirmação on-chain.
- `verificationState`: `UNVERIFIED`, `VERIFIED`, `REJECTED`.
- `approvedBy`: responsável pela conferência manual.
- **Restrição de unicidade obrigatória:** chave composta única `(txHash, logIndex)` para impedir reutilização ou duplicidade do mesmo evento de transferência.

### 2.3 Processo de Emissão (v1 Manual)
1. Comprador entra em contato via `jovemalgoritmo@gmail.com` e confirma termos vigentes.
2. Após a transferência de 49 USDC na Arbitrum One, o comprador envia o `txHash`.
3. O titular executa o checklist manual de 11 passos on-chain e registra `(txHash, logIndex)`.
4. Somente após conferência integral e aprovação dos termos contratuais definitivos, emite-se o documento/registro formal da licença, comunicando ao comprador e gravando o evento na trilha de auditoria.

### 2.4 Opções de Validação Futura (Em Avaliação — Sem Escolha Arbitrária)
Caso no futuro se decida validar autenticidade de licença em software licenciado comercialmente, deverão ser avaliadas opções que preservem a arquitetura *offline-first* e a privacidade do usuário:
- **Licença assinada digitalmente (ex.: Ed25519):** payload legível com `licenseId`, escopo e validade, assinado offline pela chave privada do titular; o verificador utiliza exclusivamente a **chave pública**.
- **Identificador não secreto e proteção contra falsificação:** integridade garantida por assinatura assimétrica, sem depender de segredos embutidos.
- **Revogação controlada:** lista compacta de `licenseId` revogados (CRL/revocation list assinada), consultada opcionalmente sem exigir conexão constante.
- **Funcionamento offline:** verificação local determinística sem bloquear operação offline.
- **Troca de dispositivo e recuperação:** política formal de reemissão/reativação vinculada ao titular, sem acoplar ao hardware clínico do paciente.
- **Proteção de dados do titular:** minimização de dados no artefato de licença (evitar dados sensíveis ou pessoais desnecessários).

---

## 3. Restrições Inegociáveis de Segurança e Arquitetura

1. **Nunca** armazenar chave privada de assinatura ou segredo de emissão no APK ou no repositório Git.
2. **Nunca** utilizar Firebase Analytics como infraestrutura de licenciamento ou rastreamento de titulares.
3. **Nunca** associar licenças comerciais a identificadores clínicos, resultados de PSA, perfis médicos ou `localInstallationDeviceId`.
4. **Não** implementar pagamento in-app, conexão de carteira (MetaMask/WalletConnect), smart contract próprio ou emissão automática nesta etapa.
5. **Não** implementar paywall nem bloquear recursos clínicos ou exportação de dados do usuário em função de licença comercial nesta etapa.
