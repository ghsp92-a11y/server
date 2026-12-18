# APK v7 - Pagina 2: sai dos 10 exatos para ~20, e acha o que estava na pagina 2

## As duas observacoes do usuario

1. "Mostra exatamente 10 resultados e nao aparece a opcao de carregar mais."
2. "Mesmo desmarcando todos os sites, o mesmo termo devolve resultados
   diferentes. Resultados especificos do Tokyvideo que estao nos primeiros
   no celular, o app nao encontra."

## Causa

Ecosia e DDG devolvem ~10 resultados por pagina e o APK so buscava a PAGINA 1.
Por isso exatamente 10. E o "Carregar mais" do Roku so aparece quando a task
devolve proxima pagina - o proxy nunca devolvia, entao o botao nunca aparecia
no Ecosia/DDG (so no Yahoo/Bing).

Quanto aos Tokyvideo que somem: mesmo com a consulta pura (nenhum site), a
visao do APK nao e a do navegador do celular. Sem cookies/historico, com outro
User-Agent e sem a localizacao do navegador, a ordenacao do Ecosia muda.
Resultado que no celular esta no topo pode estar na PAGINA 2 da visao do APK -
e como o APK so lia a pagina 1, ele simplesmente nao existia para o app.
Nao e o filtro de sites (os filtros do parser nao descartam Tokyvideo) e nao
e outro motor: e a mesma busca, outra pagina.

## O que mudou (Scraper.kt, v7)

- **Ecosia busca a pagina 2** e junta com a pagina 1, deduplicando, teto 20.
  Como o parametro `p` do Ecosia pode comecar em 0 ou em 1, o codigo tenta
  `p=1` e, se nao trouxer nada novo depois de deduplicar, tenta `p=2`.
- **DDG busca a pagina 2** (`&s=10`) tanto no `html` quanto no `lite`, junta e
  deduplica, teto 20.
- **So busca a pagina 2 se a pagina 1 veio cheia (>= 8).** Se veio pouco, nao
  ha pagina 2 e nao vale gastar requisicao nem forcar o bloqueio.
- Diagnostico mostra a pagina 2 no log, ex.:
  `Ecosia: tentativa 1: ... resultados=10 | pagina p=1: +9 (total 19)`
  `DDG: html: ... resultados=10 | html pagina 2: +10 (total 20)`
- Prioridade Ecosia primeiro (v4), 2 tentativas de UA (v5), lite + diagnostico
  (v6) mantidos. Roku sem mudanca: ele ja mostra tudo que recebe, em linhas de
  10. Agora vem ~20 de uma vez, sem precisar de botao.

## Trade-off: bloqueio

Pagina 2 e uma requisicao a mais por busca (so quando a pagina 1 vem cheia).
Depois do bloqueio recente, vale nao martelar a mesma busca varias vezes
seguidas. Se voltar a dar [] com bot=true no log, e o bloqueio de novo - ai
esperar / trocar de rede, como antes.

## Ainda sem "Carregar mais" no proxy

A v7 traz ~20 de uma vez em vez de paginar pelo botao. Se um dia quiser pagina
3+ pelo "Carregar mais", ai e Roku + APK juntos (o Roku pedir a proxima pagina
ao APK). Por enquanto, 20 de uma vez resolve os 10 exatos e traz o que estava
escondido na pagina 2.
