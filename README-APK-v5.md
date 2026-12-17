# APK v5 - Correcao do diagnostico: o Ecosia RESPONDIA

## O que o usuario corrigiu (e estava certo)

Na v4 eu escrevi que o Ecosia "nao respondia / voltava vazio". Nao era isso.
O Ecosia RESPONDIA - devolvia a pagina rapido. O problema era outro:

1. O regex antigo nao achava nenhum resultado parseavel na pagina que o Ecosia
   devolvia.
2. O codigo caia para o DuckDuckGo na hora.
3. O DDG devolve sua pagina pequena e rapida, entao os resultados do DDG
   apareciam instantaneos - como se o DDG fosse a primeira opcao e o Ecosia
   tivesse sido ignorado.

A prioridade existia so na ordem do codigo, nao no que aparecia na tela.

## O que mudou (Scraper.kt, v5)

- O Ecosia agora ganha DUAS tentativas antes de qualquer DDG:
  tentativa 1 com UA mobile (a de sempre) e tentativa 2 com UA desktop.
  O Ecosia serve HTML diferente para cada UA, entao a segunda tentativa pode
  trazer resultados que a primeira nao trouxe.
- Cada tentativa registra no log: tamanho do HTML, se parece pagina de robo
  (captcha / "verify you are" / "unusual traffic" / "enable javascript") e
  quantos resultados parseaveis ela rendeu. Exemplo:
  `Ecosia: tentativa 1: html=184231 chars, bot=false, resultados=0 |
  tentativa 2: html=312540 chars, bot=false, resultados=14`
- Se as duas tentativas zerarem, o log mostra isso abertamente e o DDG roda
  como fallback - rotulado como fallback, nao como primeira opcao.
- Regras de prioridade da v4 mantidas: Ecosia >= 5 -> SO Ecosia (DDG nem roda).
  Ecosia 1-4 -> Ecosia primeiro, DDG so completa. Ecosia 0 -> fallback DDG.
- Parser do Ecosia da v4 mantido (JSON embutido, URL codificada, links de
  resultado com redirect /url?q=, filtros rigidos).

## Como conferir

1. Instale o APK v5 (versionCode 5 / 1.4) por cima do v4. Roku Build 18
   continua valendo, sem mudanca.
2. Busque com Motor: Proxy Ecosia/DDG.
3. No log do app do celular, procure a linha `Ecosia: tentativa...`:
   - Se a tentativa 2 trouxer resultados, o status na TV mostra "Proxy Ecosia".
   - Se as duas zerarem e `bot=true`, o Ecosia esta servindo pagina de robo
     para o seu IP/rede - ai o DDG esta salvando a busca de verdade, e o
     status mostra "Proxy DDG (Ecosia sem resultados)".
   - Se `bot=false` e 0 resultados nas duas, o HTML do Ecosia mudou de novo -
     copie a linha do log e me mande, que eu ajusto o parser para o HTML novo.
