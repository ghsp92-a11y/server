# Tokyvideo Proxy APK v2 - 2 metodos

## Metodo 1 - Ecosia + DuckDuckGo (lista automatica)
- Endpoint: GET /search?q=TERMO&engine=ecosia_ddg&mode=auto
- Scraper.searchAuto(): tenta Ecosia primeiro, se vier vazio cai para DuckDuckGo HTML.
- Retorno: array JSON [{title, url}] - compativel com Roku Build 13 e 14.
- O Roku 14 tambem aceita {results: [...]} mas o APK v2 devolve array direto.

## Metodo 2 - Escolher no celular (Google)
- Roku manda: GET /pick?q=TERMO&id=ID
- APK abre PickActivity com WebView em google.com/search?q=TERMO
- Usuario toca num resultado, PickActivity limpa redirect /url?q=... e salva via PickStore.complete()
- Roku faz polling: GET /pick-result?id=ID -> {"status":"waiting"} ou {"status":"picked","url":"..."}
- Se o ID nao existir: {"status":"not_found"}

## Outros
- GET /ping -> {"ok":true}
- Porta 8080, servidor NanoHTTPD proprio (ProxyHttpServer)
- Abra este projeto no Android Studio, compile e instale por cima do APK antigo.
