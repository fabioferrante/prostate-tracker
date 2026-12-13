# Prostate Tracker — Relatório de Publicação no GitHub

**Data:** 13/12/2026  
**Diretório local:** `D:\dev\projetos\antigravity\prostate_tracker`

---

## 1. Repositório Descoberto e Publicação Confirmada
- **Repositório:** `prostate-tracker`
- **Proprietário:** `fabioferrante` (conta autenticada via Windows Credential Manager / GitHub API)
- **URL pública confirmada:** `https://github.com/fabioferrante/prostate-tracker`
- **Visibilidade:** Público (`private = false`)
- **Branch publicada:** `main`
- **Estado anterior do remoto:** Vazio (`size = 0`, `0` refs em `git ls-remote`)
- **Estratégia de integração:** `git remote add origin` + `git fetch origin` + `git push -u origin main` (push normal sem `--force`, preservando integralmente o histórico local)
- **SHA publicado (código + T17 + planejamento comercial):** `6a0095254489c32901894b2455f3847e34438ee1`
- **Histórico preservado na branch `main`:**
  1. `6b59f78` — baseline inicial sanitizado (PolyForm 1.0.0, `NOTICE`, `COMMERCIAL-LICENSE.md`, `README.md`, `README.en.md`)
  2. `3592078` — Firebase Analytics opt-in, OAuth produção, USDC manual, evolução inicial da `T17` e auditorias
  3. `6a00952` — `T17` final (ícone oficial + versão dinâmica + Fabio Ferrante + X + GitHub + URL oficial PolyForm), `docs/commercial/license-system-plan.md` e preparação final

## 2. Resultado do Secret Scanning e Exclusões de Segurança
- **Varredura de todo o histórico (`git rev-list --all --objects`, `git log --all -G`, `git grep --cached`):**
  - `0` keystores, chaves privadas, tokens OAuth, client secrets, `google-services.json`, `local.properties`, `keystore.properties`, `.env`, dumps ou backups reais.
  - `0` ocorrências do e-mail comercial vedado em todo o histórico publicado.
- **Arquivos preservados localmente no disco e excluídos do repositório público (`.gitignore`):**
  - `.agents/`, `assets/`, `keystore.properties`, `local.properties`, `app/personal/`, `app/storeNeutral/`, `.gradle/`, `.kotlin/`, `build/`, `.idea/`, `.tmp/`, `*.apk`, `*.aab`, `*.jks`, `*.keystore`, `**/google-services.json`.

## 3. Verificação Pública no GitHub (REST API sem autenticação)
Confirmados acessíveis publicamente em `https://github.com/fabioferrante/prostate-tracker`:
- `README.md` (`5337` bytes)
- `README.en.md` (`4997` bytes)
- `LICENSE` (`4563` bytes — PolyForm Noncommercial License 1.0.0 integral, `SHA-256: FFCCA388...`)
- `NOTICE` (`2870` bytes)
- `COMMERCIAL-LICENSE.md` (`3592` bytes)
- `docs/commercial/license-system-plan.md` (`5437` bytes)

## 4. Atualizações na T17 e Link Oficial PolyForm
- **URL oficial PolyForm validada (`HTTP 200`, título `NonCommercial 1.0.0`):** `https://polyformproject.org/licenses/noncommercial/1.0.0` (sem barra final, aberta por `Intent.ACTION_VIEW` seguro com fallback `LocalUriHandler`).
- **Evolução in-place da `T17AboutTransparencyScreen` (sem nova tela ou rota):**
  - Ícone oficial do aplicativo reutilizado de `R.mipmap.ic_launcher` ao lado de **Prostate Tracker** e da versão dinâmica (`BuildConfig.VERSION_NAME` + `BuildConfig.VERSION_CODE`).
  - Desenvolvedor: **Fabio Ferrante**.
  - Links clicáveis com ícones vetoriais dedicados: **X** (`https://x.com/fabioferrante`) e **GitHub** (`https://github.com/fabioferrante/prostate-tracker`).
  - Licenciamento PolyForm Noncommercial 1.0.0 + aviso de licença comercial em definição + cópia de `jovemalgoritmo@gmail.com`.
  - Paridade PT-BR/EN confirmada: **`457/457` chaves (`Diff = 0`)**.

## 5. Planejamento Comercial e do Sistema de Licenciamento
- `COMMERCIAL-LICENSE.md` preservado como rascunho sujeito à aprovação final com as 10 cláusulas contratuais pendentes explícitas.
- Criado [docs/commercial/license-system-plan.md](../commercial/license-system-plan.md) descrevendo registro de licença, registro de pagamento (`49 USDC` / Arbitrum One `42161` / contrato `0xaf88d065e77c8cC2239327C5EDb3A432268e5831` / carteira `0x805579b20bd3ad531e88a06230b1e8873c6eea6f` / unicidade `(txHash, logIndex)`), emissão manual v1, opções futuras de validação offline assinada e proibições de segurança (sem paywall, sem chave privada no APK, sem vínculo com dados clínicos ou Firebase Analytics).

## 6. Testes e Builds Validados
- `:app:testPersonalDebugUnitTest`: **PASS**
- `:app:testStoreNeutralDebugUnitTest`: **PASS**
- `:app:assemblePersonalDebug`: **BUILD SUCCESSFUL** (`AD_PERMS = 0`)
- `:app:assembleStoreNeutralDebug`: **BUILD SUCCESSFUL** (`AD_PERMS = 0`, **`STORE_NEUTRAL_DEX_HITS = 0`** em `26` arquivos `.dex`)
- `versionCode = 1` e `versionName = "1.0.0-v1"` preservados; **nenhum APK ou GitHub Release foi publicado**.

## 7. Pendências Comerciais e Externas
- **Comerciais:** definição final das 10 cláusulas contratuais pendentes em `COMMERCIAL-LICENSE.md`.
- **Externas:** configuração/validação de Firebase Console (`google-services.json` privado + rede/DebugView), eventual verificação de marca no Google Cloud (GitHub Pages vs. remoção do logo), e homologação física B.3.3 em dispositivos Android reais.
