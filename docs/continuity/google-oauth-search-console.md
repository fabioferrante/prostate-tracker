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
| **1. Publicação no GitHub Pages (`fabioferrante.github.io/prostate-tracker/`)** | **PENDENTE** (aguarda aprovação do proprietário) |
| **2. Verificação de propriedade no Google Search Console (meta-tag)** | **PENDENTE** (meta-tag ainda não gerada/inserida) |
| **3. Aceitação do domínio `fabioferrante.github.io` no Google OAuth Branding** | **PENDENTE** (não declarar aprovado antes de resposta efetiva do Google; fallback simples: remover o logotipo em Branding ou usar domínio próprio) |
