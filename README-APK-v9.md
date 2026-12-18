# APK v9 - Consulta colada: sinaistokyvideo vira sinais tokyvideo

## O teste do usuario

Termo enviado: `sinaistokyvideo`

JSON devolvido com resultados como SiniTV, SiNiSistar2 no GitHub, TikTok,
Sina Video, JuzaPhoto e so depois um generico Series - TokyVideo.

## Causa

A consulta chegou como UMA palavra colada. O APK nao trocou o termo nem
procurou silabas parecidas por conta propria: quem fez isso foi o motor de
busca, tentando adivinhar pedacos de um token unico que nao existe como
palavra. Ele casou Sini/Sina/TikTok e perdeu o sentido pretendido:
`sinais` + `tokyvideo`.

No navegador anonimo, se o termo foi digitado com espaco
(`sinais tokyvideo`) ou o Ecosia corrigiu/segmentou melhor naquela interface,
o resultado especifico aparece. No APK, a consulta colada ia literal para o
motor e voltava fuzzy.

## Correcao (Scraper.kt + HttpServer.kt, v9)

- Nova `normalizeQuery()` aplicada antes da busca.
- Se um token simples, so com letras/numeros, traz `tokyvideo` colado no
  titulo, separa: `sinaistokyvideo` -> `sinais tokyvideo`;
  `tokyvideosinais` -> `tokyvideo sinais`;
  `sinaistokyvideoep1` -> `sinais tokyvideo ep1`.
- Tambem separa site de video conhecido colado no fim do token:
  `sinaisyoutube` -> `sinais youtube`, `filmedailymotion` -> `filme dailymotion`.
- Nao mexe em `site:tokyvideo.com`, URL, aspas ou token com pontuacao, para
  nao quebrar os filtros de sites que o Roku monta.
- O log mostra o ajuste:
  `SEARCH q=sinaistokyvideo -> consulta ajustada: sinais tokyvideo ...`

## Como conferir

Instale a v9 e repita o mesmo teste com `sinaistokyvideo`. O log tem que
mostrar a consulta ajustada e o JSON/Roku nao deve mais trazer SiniTV,
SiNiSistar, Sina e TikTok como resultados principais. Se mesmo com
`sinais tokyvideo` o resultado especifico nao vier, ai voltamos para a
hipotese de conjunto diferente por cliente e o proximo passo e buscar pelo
WebView.
