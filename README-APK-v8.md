# APK v8 - Parser do Ecosia perdia resultado da primeira pagina

## O experimento do usuario

Aba anonima no Ecosia + navegador novo sem conta: sem cookies, sem historico,
sem conta. Mesmo termo, nenhum site marcado. Ainda assim, resultados
especificos do Tokyvideo que estao na PRIMEIRA pagina no navegador nao
apareciam no app. O usuario nao disse que o app oculta o Tokyvideo em geral -
disse que nao mostra resultados especificos da primeira pagina.

Isso elimina cookies/conta/ordenacao personalizada e aponta para o parser:
o resultado esta no HTML que o APK recebe, mas o parser nao extrai ou descarta.

## Os 4 buracos no parseEcosiaHtml

1. **JSON com barra escapada**: o JSON embutido pode trazer
   `"url":"https:\/\/www.tokyvideo.com\/..."` e o regex antigo exigia
   `https://` literal. Nao casava, resultado perdido.
   Correcao: desescapa `\/` para `/` antes da estrategia do JSON.
2. **Link protocol-relative** (`//www.tokyvideo.com/...`): o `add()` descartava
   tudo que nao comecava com `http`. Correcao: completa com `https:`.
3. **Redirect completo do Ecosia**
   (`https://www.ecosia.org/...?url=https%3A%2F%2Ftokyvideo.com...`):
   descartado por conter `ecosia.org`. Correcao: decodifica o destino do
   parametro (url/q/u/target/redirect/dest) quando ele e uma URL http fora do
   Ecosia; so descarta link interno de verdade.
4. **Filtro generico de `/search`**: descartava qualquer URL com `/search` no
   caminho, inclusive resultado legitimo. Correcao: removido - link interno do
   Ecosia ja e tratado pelo item 3.

## Diagnostico novo no log

A linha do Ecosia agora mostra de onde veio cada resultado e o que foi
descartado, ex.:

  Ecosia: tentativa 1: html=..., bot=false, resultados=14
  (parse json=9 enc=2 anchor=3, descartados ecosia=12 outro=5 dup=4)
  | pagina p=1: +6 (total 20)

Para conferir com o termo do usuario: busque o mesmo termo, veja se os
Tokyvideo especificos da primeira pagina agora aparecem, e olhe o parse no log.
Se ainda faltar algum, o numero de descartados ajuda a ver se algo continua
sendo jogado fora.

## Mantido

Pagina 2 (v7), lite + diagnostico DDG (v6), 2 tentativas de UA (v5),
prioridade Ecosia (v4). Roku sem mudanca.
