# Prostate Tracker — Guia Operacional: GitHub Pages, Google Search Console e Branding OAuth

> **STATUS:** Preparação local concluída. **Nenhuma página foi publicada automaticamente e nenhuma configuração externa foi alterada.**

---

## 1. URLs Pretendidas e Domínio

| Recurso | URL Pretendida (GitHub Pages `/docs` na branch `main`) |
| :--- | :--- |
| **Domínio utilizado** | `fabioferrante.github.io` |
| **Página inicial** | `https://fabioferrante.github.io/prostate-tracker/` |
| **Política de Privacidade** | `https://fabioferrante.github.io/prostate-tracker/privacy.html` |
| **Termos de Uso** | `https://fabioferrante.github.io/prostate-tracker/terms.html` |

*(Arquivo `docs/.nojekyll` incluído para servir os arquivos HTML/CSS/PNG diretamente sem processamento Jekyll.)*

---

## 2. Publicação no GitHub Pages (Somente Após Aprovação do Proprietário)

1. Revisar e aprovar o conteúdo de `docs/index.html`, `docs/privacy.html` e `docs/terms.html` (especialmente o rascunho dos Termos de Uso).
2. Autorizar commit e push na branch `main` de `fabioferrante/prostate-tracker`.
3. No GitHub (`https://github.com/fabioferrante/prostate-tracker/settings/pages`):
   - **Source:** `Deploy from a branch`
   - **Branch:** `main` · **Folder:** `/docs` → **Save**.
4. Confirmar acesso público anônimo (aba anônima) às 3 URLs acima retornando `HTTP 200`.

---

## 3. Verificação no Google Search Console (Meta-Tag)

1. Acessar [Google Search Console](https://search.google.com/search-console) logado na **mesma conta Google** proprietária do projeto `prostate-tracker` no Google Cloud Console.
2. Clicar em **Adicionar propriedade → Prefixo do URL** e informar exatamente:
   - `https://fabioferrante.github.io/prostate-tracker/`
3. Escolher o método de verificação **Tag HTML** (`<meta name="google-site-verification" content="..." />`).
4. Inserir a meta-tag real no local reservado em `docs/index.html` (linha 8, comentário `GOOGLE_SITE_VERIFICATION_META_TAG`), fazer commit/push e aguardar a atualização do GitHub Pages (~1–2 min).
5. Voltar ao Search Console e clicar em **Verificar**.

---

## 4. Cadastro no Google Cloud Console — Branding OAuth

Somente após o passo 3 ficar verde no Search Console:
1. Acessar `https://console.cloud.google.com/auth/branding?project=prostate-tracker`.
2. Atualizar os campos:
   - **Página inicial do aplicativo:** `https://fabioferrante.github.io/prostate-tracker/`
   - **Link da Política de Privacidade:** `https://fabioferrante.github.io/prostate-tracker/privacy.html`
   - **Link dos Termos de Serviço:** `https://fabioferrante.github.io/prostate-tracker/terms.html`
   - **Domínios autorizados:** substituir `github.com` por `fabioferrante.github.io`
   - **E-mail de suporte / contato do desenvolvedor:** `jovemalgoritmo@gmail.com` (se aprovado pelo proprietário)
3. Salvar e acionar **Verificar marca** (se desejar manter o logotipo).

---

## 5. Registro Separado de Validação (Não Assumir Aprovação Prévia)

> **Atenção:** A verificação bem-sucedida no Google Search Console **NÃO garante** automaticamente que a equipe de *Trust & Safety* do Google OAuth aprovará o domínio compartilhado `github.io`.

| Etapa Externa | Status Atual |
| :--- | :--- |
| **1. Publicação no GitHub Pages (`fabioferrante.github.io/prostate-tracker/`)** | **CONCLUÍDO** (`HTTP 200` confirmado em `index.html`, `privacy.html`, `terms.html` e `assets/app-icon.png`) |
| **2. Verificação de propriedade no Google Search Console (meta-tag)** | **VERIFICADA** (`Tag HTML` em `https://fabioferrante.github.io/prostate-tracker/`, meta-tag em `docs/index.html`) |
| **3. Cadastro das URLs e domínio `fabioferrante.github.io` no Google Cloud Branding** | **SALVO COM SUCESSO** (`github.com` removido; botão *Verificar marca* habilitado) |
| **4. Aprovação final da marca na Central de Verificação do Google OAuth** | **APROVADA E PUBLICADA (15/12/2026)** via domínio próprio `prostatetracker.linkzivo.com` / `linkzivo.com` — ver Seção 8 |

---

## 6. Registro da 1ª Tentativa de Verificação de Marca (13/12/2026)

- **Ação executada:** clique exclusivo em **Verificar marca** em `Google Cloud Console → Branding` (`prostate-tracker`), sem alterar escopos, clientes OAuth, credenciais, logotipo ou código Android.
- **Resultado:** **Recusada na verificação automática** (nenhum número de protocolo gerado).
- **Mensagens literais exibidas pelo Google:**
  - Status: *"Sua marca não está aparecendo para os usuários. Resolva os problemas a seguir e verifique novamente."*
  - Problemas encontrados:
    - *"O site do URL da sua página inicial `"https://fabioferrante.github.io/prostate-tracker/"` não está registrado para você."*
    - *"Verifique a propriedade da sua página inicial e aguarde 24 horas antes de tentar novamente para que nossos sistemas sejam atualizados."*
- **Prazo indicado pelo Google:** aguardar **24 horas** após a verificação no Google Search Console (`13/12/2026`) para sincronização interna antes de acionar **Corrigi os problemas → Pedir nova verificação da sua marca**.
- **Pendências / Próximas opções (dependem de autorização):**
  1. Após 24h, clicar em **Corrigi os problemas** para nova checagem automática.
  2. Caso o erro persista após 24h mesmo com `https://fabioferrante.github.io/prostate-tracker/` verificado, avaliar: (a) verificar também a propriedade raiz `https://fabioferrante.github.io/` no Search Console, (b) remover o logotipo na aba *Branding* (caminho simples, pois `drive.appdata` é escopo não confidencial) ou (c) usar domínio próprio verificável via DNS TXT.

---

## 7. Registro da 2ª Tentativa de Verificação de Marca (>41h após Search Console — 15/12/2026)

- **Search Console confirmado antes da tentativa (`15/12/2026`):** propriedade `https://fabioferrante.github.io/prostate-tracker/` permanece com status **`Você é um proprietário verificado`** via **`Tag HTML`** (mesma conta proprietária do projeto `prostate-tracker`).
- **Ação executada:** em `Google Cloud Console → Branding`, selecionada exclusivamente a opção **`Corrigi os problemas` → `Continuar`**, sem alterar URLs, domínio autorizado (`fabioferrante.github.io`), logotipo, escopos, clientes OAuth, credenciais ou Firebase.
- **Resultado:** **RECUSADA NOVAMENTE (imediata)** — a mesma mensagem literal persistiu:
  - Status: *"Sua marca não está aparecendo para os usuários. Resolva os problemas a seguir e verifique novamente."*
  - Detalhe: *"O site do URL da sua página inicial `"https://fabioferrante.github.io/prostate-tracker/"` não está registrado para você. Verifique a propriedade da sua página inicial e aguarde 24 horas antes de tentar novamente para que nossos sistemas sejam atualizados."*
- **Interrupção respeitada:** execução interrompida imediatamente sem acionar apelação nem alterar configurações.
- **Diagnóstico técnico:** após mais de 41 horas com o prefixo `/prostate-tracker/` verificado no Search Console, fica comprovado que não se trata apenas de latência de 24h. A causa mais provável é que o verificador de marca do Google Auth Platform exige a verificação da **origem raiz** cadastrada em *Domínios autorizados* (`https://fabioferrante.github.io/`) — ou rejeita domínios compartilhados `github.io`.
- **Opções aguardando decisão do proprietário:**
  1. **Opção A (grátis — testar raiz `https://fabioferrante.github.io/`):** criar repositório `fabioferrante/fabioferrante.github.io` com `index.html` contendo meta-tag do Search Console para a origem raiz `https://fabioferrante.github.io/`, verificar no Search Console e reenviar.
  2. **Opção B (forma simples — imediata):** remover o logotipo na aba *Branding* (como `drive.appdata` é escopo não confidencial, o aviso de verificação de marca deixa de ser exigido).
  3. **Opção C (definitiva com logotipo):** usar domínio próprio (`.com` / `.com.br`) apontado ao GitHub Pages via `CNAME` e verificado via DNS TXT no Search Console.

---

## 8. Opção C Concluída — Domínio Próprio e Marca Verificada/Publicada (15/12/2026)

- **Domínio escolhido:** subdomínio `prostatetracker.linkzivo.com` sob `linkzivo.com` (preservando o domínio raiz `linkzivo.com` livre para o projeto Linkzivo).
- **DNS no Porkbun (`linkzivo.com`, preservando os 7 registros originais):**
  - `CNAME` `prostatetracker.linkzivo.com` → `fabioferrante.github.io` (TTL `600`)
  - `TXT` `linkzivo.com` → registro oficial `google-site-verification` do Google Search Console (TTL `600`)
- **GitHub Pages:** `docs/CNAME` publicado em `origin/main` (`f253a3f`), certificado SSL/TLS Let's Encrypt **`approved`**, `Enforce HTTPS = true` e `HTTPS 200` confirmado em:
  - `https://prostatetracker.linkzivo.com/`
  - `https://prostatetracker.linkzivo.com/privacy.html`
  - `https://prostatetracker.linkzivo.com/terms.html`
- **Google Search Console:** propriedade de **Domínio** `linkzivo.com` verificada na 1ª tentativa via DNS (`Provedor do nome de domínio`).
- **Google Cloud Console — Branding (`prostate-tracker`):**
  - Atualizadas as 3 URLs para `https://prostatetracker.linkzivo.com/...` e domínio autorizado para `linkzivo.com` (`fabioferrante.github.io` removido).
  - Verificação automática **APROVADA instantaneamente** e publicada via **`Publicar branding`**.
  - **Mensagem literal final do Google:** *"Sua marca foi verificada e está aparecendo para os usuários."*
  - *(Escopos `drive.appdata`, clientes OAuth Android, credenciais, logotipo e Firebase permaneceram intactos.)*
