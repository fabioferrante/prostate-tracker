# Prostate Tracker — Processo Manual de Aquisição de Licença Comercial (49 USDC)

**Natureza do documento:** Guia técnico e operacional do processo manual de pagamento e verificação de licença comercial do software **Prostate Tracker**.

> **Esclarecimento essencial:** O pagamento de **49 USDC** refere-se **exclusivamente à aquisição de uma licença comercial do software** (em complemento à licença não comercial PolyForm Noncommercial 1.0.0). Ele **NÃO** representa pagamento dentro do aplicativo Android, paywall, assinatura obrigatória, cobrança por exame ou desbloqueio de funcionalidades clínicas. O aplicativo Android não integra carteiras cripto, MetaMask, WalletConnect, smart contracts próprios nem solicita seed phrases ou chaves privadas.

---

## 1. Dados Comerciais Oficiais (Verificados)

| Campo | Valor Oficial |
| :--- | :--- |
| **Valor exato** | **49 USDC** (`49.000000` — 6 casas decimais = `49000000` unidades base ERC-20) |
| **Rede** | **Arbitrum One** |
| **Chain ID** | `42161` |
| **Token** | **USDC nativo** (Circle — **não** aceitar USDC.e bridged `0xFF970A...`) |
| **Contrato oficial do token** | `0xaf88d065e77c8cC2239327C5EDb3A432268e5831` |
| **Carteira destinatária** | `0x805579b20bd3ad531e88a06230b1e8873c6eea6f` |
| **Contato comercial** | `jovemalgoritmo@gmail.com` |

### Verificação do Contrato e da Rede
- Contrato `0xaf88d065e77c8cC2239327C5EDb3A432268e5831` confirmado como **Native USDC** emitido pela Circle na rede **Arbitrum One** (`Chain ID: 42161`), padrão ERC-20 com `decimals = 6` (fontes: documentação oficial Circle Developers e Arbiscan).
- **Atenção:** transferências em outra rede (ex.: Ethereum Mainnet, Polygon, Base) ou utilizando token diferente (ex.: `USDC.e` bridged) **não** atendem aos parâmetros acima.

---

## 2. Procedimento para o Comprador

1. Antes de transferir qualquer valor, entrar em contato com `jovemalgoritmo@gmail.com` para confirmar a vigência dos termos finais da licença comercial (ver cláusulas pendentes em [COMMERCIAL-LICENSE.md](../../COMMERCIAL-LICENSE.md)).
2. Efetuar a transferência exata de **49 USDC nativos** na rede **Arbitrum One (`Chain ID: 42161`)** para o endereço destinatário `0x805579b20bd3ad531e88a06230b1e8873c6eea6f`, confirmando previamente o contrato `0xaf88d065e77c8cC2239327C5EDb3A432268e5831`.
3. Enviar para `jovemalgoritmo@gmail.com` o **TXID (`transaction hash`)** completo da transação, juntamente com os dados cadastrais necessários para emissão formal da licença.

---

## 3. Procedimento Manual de Validação (Obrigatório — 11 Passos)

**Regra de integridade:** nunca aprovar uma licença comercial com base apenas em captura de tela, comprovante de carteira ou mensagem do comprador. A validação deve ser feita diretamente nos dados on-chain da Arbitrum One:

1. Receber o **TXID** (`txHash`) informado pelo comprador em `jovemalgoritmo@gmail.com`.
2. Consultar a transação confirmada na rede **Arbitrum One** (via explorador oficial Arbiscan ou RPC da Arbitrum One) e confirmar `status = Success` e finalidade/confirmações suficientes.
3. Confirmar que a rede consultada é **Arbitrum One** (`Chain ID = 42161`).
4. Confirmar que o contrato emissor do evento é exatamente `0xaf88d065e77c8cC2239327C5EDb3A432268e5831` (USDC nativo da Circle).
5. Inspecionar os logs da transação e localizar o evento ERC-20 `Transfer(address indexed from, address indexed to, uint256 value)`.
6. Confirmar que o campo `to` do evento `Transfer` corresponde exatamente a `0x805579b20bd3ad531e88a06230b1e8873c6eea6f` (comparação case-insensitive em checksum/lowercase).
7. Confirmar que o campo `value` é exatamente `49000000` (equivalente a **49.000000 USDC**, considerando `decimals = 6`).
8. Registrar o **`txHash`** completo no controle interno de licenças emitidas.
9. Registrar o **`logIndex`** específico do evento `Transfer` validado (identificando univocamente a transferência mesmo em transações multicall/batch).
10. Verificar no registro interno que o par `(txHash, logIndex)` **nunca foi utilizado anteriormente**, impedindo reutilização ou duplicidade do mesmo pagamento.
11. Somente após todos os passos anteriores estarem conformes e os termos comerciais definidos, registrar a aprovação manual e emitir formalmente a licença comercial ao comprador.

---

## 4. Limitações do Processo Manual e Pendências Contratuais

- O processo é inteiramente manual e assíncrono, não havendo ativação instantânea ou automatizada no aplicativo.
- Os termos contratuais definitivos (individual vs. empresarial, número de instalações, prazo, atualizações, suporte, redistribuição, modificações, obras derivadas, transferência e política de cancelamento/reembolso) permanecem **pendentes de definição pelo proprietário**, conforme listado em [COMMERCIAL-LICENSE.md](../../COMMERCIAL-LICENSE.md).
- Não há movimentação automatizada de fundos nem execução de transferências pelo software.
