# APK v10 - JSON sem source = APK antigo respondendo; motor agora e respeitado

## A pista no JSON do usuario

O JSON colado pelo usuario nao tinha o campo `source` nos objetos.
Esse campo existe da APK v4 em diante. Sem `source`, quem respondeu foi
APK v3 ou anterior (ou o JSON foi editado antes de colar).

Isso importa porque o parser do Ecosia da v3 era um regex generico de
qualquer link <a> da pagina. A pagina do Ecosia e quase toda JS; os links
presentes no HTML inicial podem ser anuncios, relacionados, tendencias e
outros modulos, nao os resultados organicos. O parser pegava esses links,
voltava nao-vazio com resultados de fragmento (SiniTV, SiNiSistar, Sina,
TikTok) e o DDG nem rodava. O resultado especifico do Tokyvideo, que esta
nos organicos que o navegador mostra, nao entrava.

Ou seja: separado ou junto, o padrao de fragmentos e compativel com o
parser antigo. As correcoes de parser (v4/v5/v8), pagina 2 (v7) e
normalizacao de consulta colada (v9) nao estavam ativas se o APK instalado
era o antigo.

## Como confirmar a versao instalada

- Android: Configuracoes > Apps > app do proxy > versao. A v10 e 1.9.
- Pelo navegador: abrir http://IP_DO_CELULAR:8080/ping
  A v10 responde {"ok":true,"service":"tokyvideo-proxy","version":"1.9","versionCode":10}
  APK antigo responde sem version.
- No /search, cada objeto precisa trazer "source":"ecosia" ou
  "source":"duckduckgo". Sem source = APK antigo.

Se instalar a v10 por cima e o /ping continuar sem version, o servico antigo
ainda esta rodando ou outro APK esta respondendo na porta: force a parada do
app, abra a v10 e teste o /ping de novo.

## Correcao adicional da v10: engine respeitado

O Roku ja mandava engine=ecosia / duckduckgo / ecosia_ddg, mas o APK ignorava
e chamava sempre o combinado. Agora:
- engine=ecosia: somente Ecosia, sem completar com DDG.
- engine=duckduckgo: somente DuckDuckGo, sem Ecosia antes.
- engine=ecosia_ddg/auto: Ecosia primeiro, DDG so completa/fallback.
O log mostra "somente Ecosia" / "somente DuckDuckGo" /
"Ecosia PRIMEIRO, DDG so completa" conforme o pedido.

## Teste depois de instalar a v10

1. /ping mostrando version 1.9.
2. Buscar `sinais tokyvideo` e tambem `sinaistokyvideo`.
3. Conferir se os objetos trazem source e se os fragmentos somem.
4. Se ainda vier fragmento com source presente, mandar o primeiro objeto
   completo e as linhas SEARCH/Ecosia/DDG do log: ai o problema esta no
   conjunto que o motor devolve para o cliente do APK, e o proximo passo e
   buscar pelo WebView.
