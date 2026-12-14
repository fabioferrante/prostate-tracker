# Prostate Tracker — Auditoria do Site Institucional e Páginas para Google OAuth

**Data:** 13/12/2026  
**Diretório local:** `D:\dev\projetos\antigravity\prostate_tracker`  
**Status:** Preparação local concluída e auditada. **Nenhuma página foi publicada automaticamente (`git push` / GitHub Pages / Google Cloud aguardam aprovação do proprietário).**

---

## 1. Evidências da Auditoria Pré-Redação (Código Real)

Antes da redação das páginas, foram inspecionados diretamente no código-fonte:
- **Google Identity & OAuth:** `play-services-auth:21.3.0`, `AuthorizationClient.authorize(...)` em `MainActivity.kt`, escopo exclusivo `https://www.googleapis.com/auth/drive.appdata` (`SyncModels.kt:1091`), sem Firebase Authentication.
- **Google Drive `appDataFolder` (`DriveSyncOrchestrator.kt`):**
  - `vault_header.json` (L777) — cabeçalho criptográfico Dual-Wrap.
  - `sync_manifest.json.enc` (L778) — manifesto cifrado.
  - Snapshot cifrado ponta a ponta (`FILE_ROLE_SNAPSHOT`, AES-256-GCM, `VaultBackupBundle` schema v3) contendo perfil, exames, interferências e agenda, excluindo `localInstallationDeviceId`.
  - Tokens de acesso OAuth obtidos sob demanda em memória, sem gravação em disco.
- **Criptografia local:** Room v4 + SQLCipher (AES-256) + Android Keystore + Jetpack DataStore com Google Tink AEAD + `allowBackup="false"` + `FLAG_SECURE` + bloqueio biométrico.
- **Firebase Analytics opt-in:** desativado por padrão (`AppPreferences.analyticsOptInEnabled = false`, 6 `<meta-data>` em `false` no Manifest, `AD_PERMS = 0`, whitelist fechada `pt_screen_open`, `pt_theme_changed`, `pt_language_changed`, `pt_export_pdf`, revogação com `resetAnalyticsData()`, sem `User ID` e sem dados clínicos ou conta Google).
- **Flavors:** `personal` (`.personal`, inclui `:core:clinical-engine`) vs. `storeNeutral` (`.neutral`, `STORE_NEUTRAL_DEX_HITS = 0`, sem motor clínico).
- **Identidade visual (`PtColors.kt`):** grafite (`#0E1117`, `#141822`, `#191D29`, `#212636`), roxo profundo (`#2B224D`, `#6C4DF6`) e lavanda (`#B5A3FF`, `#F3EEFF`); ícone oficial reutilizado de `app/src/main/ic_launcher-playstore.png` (`docs/assets/app-icon.png`).

---

## 2. Arquivos Criados e Modificados

### Criados
- `docs/.nojekyll`
- `docs/assets/app-icon.png` (cópia do ícone oficial sem alterar `app/`)
- `docs/assets/site.css` (CSS próprio responsivo com paleta oficial grafite/roxo/lavanda, zero fontes externas)
- `docs/assets/i18n.js` (alternância local PT-BR / EN sem rastreadores ou requisições externas)
- `docs/index.html` (Página inicial com local reservado `GOOGLE_SITE_VERIFICATION_META_TAG`)
- `docs/privacy.html` (Política de Privacidade alinhada ao código e à Google API Services User Data Policy)
- `docs/terms.html` (Termos de Uso marcados explicitamente como rascunho pendente de aprovação)
- `docs/continuity/google-oauth-search-console.md` (procedimento Search Console e Google Cloud Branding)
- `docs/continuity/auditoria-site-oauth.md` (este relatório)

### Modificados
- `.gitignore`: ajustada a regra `assets/` → `/assets/` para continuar excluindo os mockups locais da raiz (`/assets/`, preservados no disco) enquanto permite versionar `docs/assets/` para o GitHub Pages.

### Intocados (Preservação de Escopo)
- `0` arquivos alterados em `app/`, `core/`, `*.gradle.kts`, `LICENSE`, `NOTICE`, `COMMERCIAL-LICENSE.md` e `docs/compliance/lgpd.md`.

---

## 3. Resultados da Validação Local

| Verificação | Resultado | Evidência |
| :--- | :---: | :--- |
| **Links internos relativos (`./...`)** | **PASS** | `35/35` links internos verificados (`index.html`: 13, `privacy.html`: 10, `terms.html`: 12), **`TOTAL_BROKEN_LINKS = 0`** |
| **Paridade PT-BR / EN** | **PASS** | `index.html`: `24/24`, `privacy.html`: `29/29`, `terms.html`: `22/22` blocos `data-lang` equilibrados |
| **Zero rastreadores / scripts externos / segredos** | **PASS** | `TRACKER_OR_SECRET_HITS = 0` (sem GA, GTM, Google Fonts externo, CDNs, chaves privadas ou e-mail vedado) |
| **Local reservado para meta-tag Search Console** | **PASS** | `GOOGLE_SITE_VERIFICATION_META_TAG` presente em `docs/index.html` (sem valor inventado) |
| **Marcação de rascunho nos Termos de Uso** | **PASS** | Badge e aviso explícito de pendência de aprovação em `docs/terms.html`; `0` cláusulas comerciais inventadas |
| **Responsividade desktop e celular** | **PASS** | Layout fluido (`max-width: 980px`, `grid-2`) + `@media (max-width: 760px)` para coluna única e tabelas empilhadas em `docs/assets/site.css` |
| **Acesso público sem autenticação** | **PASS** | 100% HTML/CSS/JS estático sem backend, login ou cookies de sessão |

---

## 4. URLs Pretendidas (Após Publicação Autorizada)
- Página inicial: `https://fabioferrante.github.io/prostate-tracker/`
- Política de Privacidade: `https://fabioferrante.github.io/prostate-tracker/privacy.html`
- Termos de Uso: `https://fabioferrante.github.io/prostate-tracker/terms.html`

## 5. Pendências que Dependem do Proprietário
1. Revisar e aprovar o texto das 3 páginas (em especial `docs/terms.html`, marcado como rascunho).
2. Autorizar `git commit` + `git push` para `origin/main` e ativação do GitHub Pages (`Branch: main`, `Folder: /docs`).
3. Após o site ficar no ar, cadastrar `https://fabioferrante.github.io/prostate-tracker/` no Google Search Console, obter a meta-tag real e autorizar inserção em `docs/index.html`.
4. Atualizar o Google Cloud Console → *Branding* e acompanhar separadamente a verificação no Search Console e a aceitação do domínio `fabioferrante.github.io` no Google OAuth.

---

## 6. Diagnóstico Final do `.gitignore` e dos Dois `exit code 1` — **PASS**

### 6.1 Diagnóstico dos Dois Comandos Anteriores
1. **`Verify docs/assets tracked and root /assets ignored`** (`exit code 1`):
   - **Comando:** `git status --short --branch; Write-Output "ROOT_ASSETS_IGNORED=$(git check-ignore -q assets && echo True || echo False)"`
   - **Causa real:** erro de sintaxe de shell no Windows PowerShell 5.1 (`O token '&&' não é um separador de instruções válido nesta versão`). Foi um erro de script, **não** uma falha de `.gitignore` ou do Git.
2. **`Verify git ignore rules for root assets vs docs/assets`** (`exit code 1`):
   - **Comando:** `git status --short --branch; git check-ignore -v assets; git check-ignore -v docs/assets/site.css`
   - **Causa real:** **comportamento esperado e documentado do Git** (`git check-ignore` retorna `exit code 0` quando o caminho **é** ignorado e `exit code 1` quando o caminho **NÃO é** ignorado). Como o último comando testou `docs/assets/site.css` (que **não** deve ser ignorado), o `exit code 1` comprovou justamente que o arquivo está liberado para versionamento.

### 6.2 Validação Individual dos Caminhos (READ-ONLY)
| Caminho | `git check-ignore -v` | Status em `git status --short --ignored -uall` | Diagnóstico |
| :--- | :--- | :--- | :---: |
| `/assets/` (`20` arquivos no disco) | `EXIT=0` (`.gitignore:36:/assets/`) | `!! assets/...` (ignorado) | **PASS** |
| `.agents/` (`3` arquivos no disco) | `EXIT=0` (`.gitignore:35:.agents/`) | `!! .agents/...` (ignorado) | **PASS** |
| `docs/assets/site.css` | `EXIT=1` (não ignorado) | `?? docs/assets/site.css` (untracked, elegível para commit) | **PASS** |
| `docs/assets/i18n.js` | `EXIT=1` (não ignorado) | `?? docs/assets/i18n.js` (untracked, elegível para commit) | **PASS** |
| `docs/assets/app-icon.png` | `EXIT=1` (não ignorado) | `?? docs/assets/app-icon.png` (untracked, elegível para commit) | **PASS** |

- `git ls-files --others --exclude-standard docs/assets`: listou os 3 arquivos (`app-icon.png`, `i18n.js`, `site.css`), confirmando que estão **untracked (não ignorados)** e prontos para versionamento.
- `git check-attr --all docs/assets/site.css docs/assets/i18n.js docs/assets/app-icon.png`: vazio (sem atributos especiais restritivos).
- **Integridade do repositório:** branch `main...origin/main` (`https://github.com/fabioferrante/prostate-tracker.git`), 4 commits íntegros (`6b59f78` → `3592078` → `6a00952` → `c8b652e`), working tree contendo exclusivamente `.gitignore` (`M`) e os artefatos do site institucional em `docs/` (`??`), zero alterações fora do escopo e zero credenciais nos arquivos candidatos à publicação.
- **Resultado final:** **PASS** — nenhuma correção necessária no `.gitignore` ou no repositório.

