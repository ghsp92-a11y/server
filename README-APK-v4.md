# APK v4 - Metodo 1 com prioridade REAL para o Ecosia

## O que estava acontecendo

O codigo dizia "Ecosia primeiro", mas o parser do Ecosia era um unico regex
generico de `<a>`. A pagina do Ecosia e quase toda JS: esse regex quase nunca
achava resultado real, voltava vazio e o DuckDuckGo virava o motor de fato.
Na pratica, o Metodo 1 era DuckDuckGo com outro nome.

## O que mudou (Scraper.kt)

- `searchEcosia()` refeito com 3 estrategias, em ordem:
  1. URLs dentro do JSON embutido da pagina (`"url":"https://..."`),
     com titulo buscado perto da URL no HTML.
  2. URLs codificadas (`url=https%3A%2F%2F...`).
  3. Links de resultado `<a href="https://...">Titulo</a>`, incluindo
     redirect `/url?q=...` / `/url?u=...`.
- Filtros mais rigidos: fora `ecosia.org`, fora `/search`, fora CSS/JS/imagens,
  fora titulos de navegacao (Imagens, Videos, Noticias, Mapas, etc.).
- `searchAuto()` agora com prioridade de verdade:
  - Ecosia >= 5 resultados -> retorna SO Ecosia. O DDG nem roda.
  - Ecosia 1-4 -> Ecosia PRIMEIRO, DDG so COMPLETA ate 20 (sem duplicata).
  - Ecosia 0 -> fallback total para o DDG (como antes).
- Cada resultado agora carrega `source: "ecosia" | "duckduckgo"` e o JSON
  devolve `{"title","url","snippet","source"}`. O Roku Build 18 le esse campo
  e mostra de qual motor veio cada leva.
- Headers do Ecosia melhorados (Referer, Accept, no-cache).

## Log no app (para conferir)

A tela do APK agora mostra, a cada busca:
`SEARCH retornou X resultados (Ecosia Y, DDG Z)`
Se o Ecosia estiver funcionando, Y domina e Z = 0.
Se aparecer `Ecosia 0, DDG 20`, o Ecosia esta bloqueando/zerando e o DDG
esta salvando a busca - ai vale testar de novo depois.

## Como instalar

- Precisa do Roku Build 18 junto (ele le o campo `source` e mostra
  "Proxy Ecosia" / "Proxy Ecosia + DDG" / "Proxy DDG" no status).
- APK v4 = versionCode 4 / 1.3. Instale por cima do v3, nao precisa
  desinstalar. Metodo 2 (Escolher no celular) sem mudanca.
