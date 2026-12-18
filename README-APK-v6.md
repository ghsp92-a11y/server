# APK v6 - Bloqueio: DDG ganha endpoint lite + diagnostico dos 2 motores

## O teste que resolveu

O usuario testou 1 unico site e nenhum site - e deu [] nos dois, na Build 19
e na 20. Com 1 site a consulta e simples (`busca site:tokyvideo.com`) e sem
site e a busca pura. Se fosse o tamanho da consulta, 1 site funcionaria.
Nao funcionou. Logo, nao e a consulta: Ecosia e DDG estao devolvendo 0 mesmo
para consulta simples = bloqueio (pagina de robo / IP sinalizado).

Provavel sequencia: as consultas pesadas de 17 sites sinalizaram o IP, e agora
ate consulta simples pega bloqueio. A Build 20 (Roku) continua valida - ela
resolve o problema da consulta grande - mas nao resolve bloqueio, que e no
APK/motores.

## O que mudou (Scraper.kt, v6)

- **DDG ganha 2a tentativa no endpoint lite** (`lite.duckduckgo.com/lite/`):
  pagina bem mais leve, costuma passar quando o `html` esta bloqueado. Parser
  proprio para `class="result-link"` com decodificacao de `uddg=` (igual ao html).
- **Diagnostico do DDG** igual ao do Ecosia: cada tentativa registra no log
  tamanho do HTML, se parece pagina de robo e quantos resultados rendeu.
  Exemplo: `DDG: html: html=42310 chars, bot=true, resultados=0 |
  lite: html=18920 chars, bot=false, resultados=12`
- **Referer por host**: antes era sempre `ecosia.org`, ate nas requisicoes para
  o DDG - o que pode ajudar a sinalizar como robo. Agora DDG manda Referer do
  DDG e Ecosia manda Referer do Ecosia.
- Ecosia 2 tentativas (v5), prioridade (v4) e parser mantidos.

## Como conferir se e bloqueio

1. Instale o APK v6 (versionCode 6 / 1.5) por cima do v5. Roku Build 20
   continua valendo, sem mudanca.
2. Busque e olhe o log no app do celular. Procure as linhas `Ecosia:` e `DDG:`:
   - `bot=true` nos dois = bloqueio nos dois motores para o seu IP/rede.
   - `sem resposta` = rede/HTTP falhando, nao o parser.
   - `bot=false` e 0 resultados nos dois = HTML mudou de novo, copie as linhas
     e mande que eu ajusto o parser.
3. Teste no navegador do celular: abra `ecosia.org` e `duckduckgo.com`.
   Se aparecer verificacao de robo/captcha, e bloqueio confirmado.

## Como desbloquear (lado do usuario)

- **Reinicie o roteador** (troca o IP) ou **troque de rede** (Wi-Fi <-> dados
  moveis) e teste de novo. IP novo costuma destravar na hora.
- Ou espere: bloqueio por excesso de requisicoes costuma expirar sozinho.
- Evite repetir a mesma busca muitas vezes seguidas enquanto estiver bloqueado
  - cada tentativa conta como requisicao e pode prolongar o bloqueio.
