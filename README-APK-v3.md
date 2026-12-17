# APK v3 - Correcao Escolher no celular (Google)

## O que travava
- Google nao usa mais /url?q=, faz redirect via HTTP/JS que o shouldOverrideUrlLoading antigo nao via. O toque abria o site DENTRO do WebView e o Roku ficava esperando.
- Link target=_blank sem WebChromeClient nao abria nada.
- UA padrao do WebView faz o Google servir pagina de navegador nao suportado / captcha.
- Android 10+ bloqueia abrir Activity em 2o plano: sem notificacao, o usuario nem sabia que tinha que tocar.

## O que mudou
- PickActivity reescrito: intercepta por shouldOverrideUrlLoading + onPageStarted + doUpdateVisitedHistory + onPageFinished.
- Entende /url?sa=...&url=..., /url?q=, /url?u= via Uri.getQueryParameter (com decode duplo).
- WebChromeClient com onCreateWindow para target=_blank.
- UA de Chrome mobile, cookies + third-party, zoom, multi-janela.
- Botoes USAR ESTA PAGINA (fallback garantido) e Cancelar. Back volta no WebView.
- singleTop + onNewIntent: novo /pick reusa a tela, nao empilha.
- HttpServer: abre a tela na main thread + posta notificacao 'Toque para escolher no Google' como fallback se o Android bloquear.
- versionCode 3 / 1.2.

## Precisa da Build 15 do Roku junto (polling sem sobreposicao + timeout 2 min).

---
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
