package com.tokyvideo.proxy

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

data class SearchResult(val title: String, val url: String, val snippet: String = "", val source: String = "")

object Scraper {
    private const val UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    private const val DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"

    // Diagnostico da ultima busca no Ecosia, para o HttpServer registrar no log.
    // Serve para provar o que o Ecosia devolveu antes de qualquer DDG.
    var lastEcosiaDiag = ""
    var lastDdgDiag = ""
    var lastEcosiaParseDiag = ""

    private fun isBotPage(html: String): Boolean {
        val low = html.lowercase()
        return low.contains("captcha") || low.contains("verify you are") ||
            low.contains("i'm not a robot") || low.contains("i am not a robot") ||
            low.contains("unusual traffic") || low.contains("are you a robot") ||
            low.contains("before you continue") || low.contains("enable javascript")
    }

    // V9 - O teste com "sinaistokyvideo" mostrou o problema: a consulta chegou
    // como UMA palavra colada. O motor tentou adivinhar pedacos e devolveu
    // SiniTV, SiNiSistar, Sina, TikTok etc. Nao era o APK trocando o termo:
    // era o Ecosia/DDG fazendo fuzzy match de um token unico.
    // Correcao conservadora: se um token simples (so letras/numeros) traz
    // "tokyvideo" colado no titulo, separa. Ex.: sinaistokyvideo -> sinais tokyvideo.
    // Tambem separa outros sites de video conhecidos quando vem colados no fim
    // do token (sinaisyoutube -> sinais youtube). Nao mexe em site:tokyvideo.com,
    // URL, aspas ou token com pontuacao, para nao quebrar filtro da consulta.
    fun normalizeQuery(query: String): String {
        val original = query.trim().replace(Regex("\\s+"), " ")
        if (original.isEmpty()) return original
        val plainToken = Regex("^[\\p{L}\\p{N}]+$")
        val suffixSites = listOf("dailymotion", "youtube", "bilibili", "twitch", "vimeo")
        val fixed = mutableListOf<String>()
        for (token in original.split(" ")) {
            if (!plainToken.matches(token)) {
                fixed.add(token)
                continue
            }
            val lower = token.lowercase()
            val tokyIdx = lower.indexOf("tokyvideo")
            if (tokyIdx >= 0 && lower != "tokyvideo") {
                val before = token.substring(0, tokyIdx)
                val site = token.substring(tokyIdx, tokyIdx + "tokyvideo".length)
                val after = token.substring(tokyIdx + "tokyvideo".length)
                if (before.isNotEmpty()) fixed.add(before)
                fixed.add(site)
                if (after.isNotEmpty()) fixed.add(after)
                continue
            }
            var splitDone = false
            for (site in suffixSites) {
                if (lower.endsWith(site) && lower.length > site.length + 2) {
                    fixed.add(token.substring(0, token.length - site.length))
                    fixed.add(token.substring(token.length - site.length))
                    splitDone = true
                    break
                }
            }
            if (!splitDone) fixed.add(token)
        }
        return fixed.joinToString(" ")
    }

    // METODO 1 - Prioridade real para o Ecosia (APK v4).
    // Antes o codigo dizia "Ecosia primeiro", mas o parser do Ecosia era um unico
    // regex generico de <a>. A pagina do Ecosia e quase toda JS: esse regex quase
    // nunca achava resultado real, voltava vazio e o DDG virava o motor de fato.
    // Agora: parser do Ecosia refeito com 3 estrategias, e o DDG so entra depois.
    // V10 - Respeita o motor pedido pelo Roku. Antes o HttpServer recebia
    // engine=ecosia/duckduckgo mas chamava sempre searchAuto: "so Ecosia"
    // podia completar com DDG e "so DDG" podia nem consultar o DDG se o
    // Ecosia dominasse. Agora: ecosia = so Ecosia, duckduckgo = so DDG,
    // qualquer outro valor = combinado com Ecosia primeiro.
    fun search(query: String, engine: String): List<SearchResult> {
        lastEcosiaDiag = ""
        lastDdgDiag = ""
        lastEcosiaParseDiag = ""
        return when (engine.trim().lowercase()) {
            "ecosia" -> searchEcosia(query)
            "duckduckgo", "ddg" -> searchDuckDuckGo(query)
            else -> searchAuto(query)
        }
    }

    fun searchAuto(query: String): List<SearchResult> {
        val ecosia = searchEcosia(query)
        if (ecosia.size >= 5) {
            // Ecosia funcionou: DDG NEM RODA. Nada de misturar e nada de DDG na frente.
            return ecosia
        }
        if (ecosia.isNotEmpty()) {
            // Ecosia trouxe pouco (1-4): Ecosia continua PRIMEIRO, DDG so COMPLETA.
            val ddg = searchDuckDuckGo(query)
            val seen = ecosia.map { it.url }.toMutableSet()
            val out = ecosia.toMutableList()
            for (r in ddg) {
                if (seen.add(r.url)) out.add(r)
                if (out.size >= 20) break
            }
            return out
        }
        // Ecosia zerou (bloqueio, pagina vazia, sem rede): fallback total para o DDG.
        return searchDuckDuckGo(query)
    }

    private fun httpGet(urlStr: String, ua: String = UA): String {
        return try {
            val url = URL(urlStr)
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", ua)
            conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            conn.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8,en;q=0.7")
            val referer = if (url.host.contains("duckduckgo.com")) "https://duckduckgo.com/" else "https://www.ecosia.org/"
            conn.setRequestProperty("Referer", referer)
            conn.setRequestProperty("Upgrade-Insecure-Requests", "1")
            conn.setRequestProperty("Cache-Control", "no-cache")
            conn.connectTimeout = 12000
            conn.readTimeout = 15000
            conn.instanceFollowRedirects = true
            val code = conn.responseCode
            if (code !in 200..299) return ""
            val br = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
            val sb = StringBuilder()
            var line: String?
            while (br.readLine().also { line = it } != null) sb.append(line).append("\n")
            br.close()
            sb.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun cleanTitle(raw: String): String {
        var t = raw.replace(Regex("<[^>]+>"), "")
        t = t.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        return t.trim()
    }

    private val NAV_TITLES = setOf(
        "ecosia", "images", "imagens", "videos", "vídeos", "video", "vídeo",
        "news", "notícias", "noticias", "maps", "mapas", "shopping", "chat",
        "settings", "configurações", "configuracoes", "privacy", "privacidade",
        "about", "sobre", "help", "ajuda", "search", "pesquisar", "login",
        "entrar", "sign up", "cadastre-se", "more", "mais", "all", "todos",
        "web", "ai", "stickers", "home", "início", "inicio"
    )

    private fun isNavTitle(title: String): Boolean {
        val t = title.trim().lowercase()
        if (t.isEmpty()) return true
        if (t in NAV_TITLES) return true
        if (t.contains("ecosia", ignoreCase = true)) return true
        return false
    }

    private fun isStaticAsset(href: String): Boolean {
        val low = href.lowercase().substringBefore("?").substringBefore("#")
        return low.endsWith(".css") || low.endsWith(".js") || low.endsWith(".png") ||
            low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".gif") ||
            low.endsWith(".svg") || low.endsWith(".ico") || low.endsWith(".webp") ||
            low.endsWith(".woff") || low.endsWith(".woff2") || low.endsWith(".json") ||
            low.endsWith(".xml")
    }

    private fun titleNear(html: String, index: Int, window: Int): String {
        val start = maxOf(0, index - window)
        val end = minOf(html.length, index + window)
        val chunk = html.substring(start, end)
        val m = Regex("\"title\"\\s*:\\s*\"([^\"\\\\]{3,150})\"").find(chunk)
        if (m != null) return cleanTitle(m.groupValues[1])
        return ""
    }

    // V5 - Correcao do diagnostico: o Ecosia RESPONDIA, nao era timeout.
    // O que acontecia: o Ecosia devolvia a pagina rapido, mas o regex antigo nao
    // achava nenhum resultado parseavel nela, o codigo caia para o DDG na hora,
    // e os resultados do DDG apareciam instantaneos - como se o DDG fosse o primeiro
    // e o Ecosia tivesse sido ignorado. A prioridade existia so na ordem do codigo,
    // nao no que o usuario via.
    // Agora o Ecosia ganha DUAS tentativas (UA mobile + UA desktop, que servem HTML
    // diferente) antes de qualquer DDG, e o que ele devolveu fica registrado no log.
    // V7 - Junta pagina 2 sem duplicar, com teto. Usado por Ecosia e DDG.
    private fun mergeResults(base: List<SearchResult>, extra: List<SearchResult>, cap: Int = 20): List<SearchResult> {
        if (extra.isEmpty()) return base
        val seen = base.map { it.url }.toMutableSet()
        val out = base.toMutableList()
        for (r in extra) {
            if (seen.add(r.url)) out.add(r)
            if (out.size >= cap) break
        }
        return out
    }

    private fun searchEcosia(query: String): List<SearchResult> {
        val q = URLEncoder.encode(query, "UTF-8")
        val diags = mutableListOf<String>()
        for ((attempt, ua) in listOf(UA, DESKTOP_UA).withIndex()) {
            val html = httpGet("https://www.ecosia.org/search?q=$q", ua)
            if (html.isEmpty()) {
                diags.add("tentativa ${attempt + 1}: sem resposta")
                continue
            }
            var parsed = parseEcosiaHtml(html)
            diags.add("tentativa ${attempt + 1}: html=${html.length} chars, bot=${isBotPage(html)}, resultados=${parsed.size} ($lastEcosiaParseDiag)")
            if (parsed.isNotEmpty()) {
                // V7 - Pagina 2: o Ecosia devolve ~10 por pagina e o APK so buscava
                // a pagina 1. Por isso a TV mostrava EXATAMENTE 10 e nunca aparecia
                // "Carregar mais" (o proxy nao devolvia proxima pagina). E resultados
                // que no celular estao no topo - ex. Tokyvideo especificos - podem
                // estar na pagina 2 da visao do APK, porque a ordenacao/regiao sem
                // cookies e com outro UA e diferente da do navegador do celular.
                // So busca a pagina 2 se a pagina 1 veio cheia (>= 8): se veio pouco,
                // nao ha pagina 2 e nao vale gastar requisicao nem forcar bloqueio.
                if (parsed.size >= 8 && parsed.size < 20) {
                    // p=1 pode ser a pagina 2 (indice comecando em 0) ou a pagina 1
                    // de novo (indice comecando em 1). Se nao trouxer nada novo
                    // depois de deduplicar, tenta p=2.
                    for (p in listOf(1, 2)) {
                        val html2 = httpGet("https://www.ecosia.org/search?q=$q&p=$p", ua)
                        if (html2.isEmpty()) {
                            diags.add("pagina p=$p: sem resposta")
                            break
                        }
                        val before = parsed.size
                        parsed = mergeResults(parsed, parseEcosiaHtml(html2))
                        val added = parsed.size - before
                        diags.add("pagina p=$p: +$added (total ${parsed.size})")
                        if (added > 0) break
                    }
                }
                lastEcosiaDiag = "Ecosia: " + diags.joinToString(" | ")
                return parsed
            }
        }
        lastEcosiaDiag = "Ecosia: " + diags.joinToString(" | ") + " -> DDG vai rodar como fallback"
        return emptyList()
    }

    // V8 - Decodifica o destino de um redirect do Ecosia
    // (https://www.ecosia.org/...?url=https%3A%2F%2Ftokyvideo.com...).
    // So aceita parametro que decodifica para URL http de verdade, para nao
    // confundir o q=termo de uma busca interna com destino.
    private fun decodeRedirectParam(url: String): String? {
        val qIndex = url.indexOf('?')
        if (qIndex < 0) return null
        val query = url.substring(qIndex + 1)
        for (part in query.split("&")) {
            val kv = part.split("=", limit = 2)
            if (kv.size == 2 && kv[0] in listOf("url", "q", "u", "target", "redirect", "dest", "destination")) {
                try {
                    val decoded = URLDecoder.decode(kv[1], "UTF-8")
                    if (decoded.startsWith("http")) return decoded
                } catch (e: Exception) { }
            }
        }
        return null
    }

    private fun parseEcosiaHtml(html: String): List<SearchResult> {
        val out = mutableListOf<SearchResult>()
        val seen = mutableSetOf<String>()
        var discardEcosia = 0
        var discardOther = 0
        var discardDup = 0

        fun add(hrefRaw: String, titleRaw: String): Boolean {
            var href = hrefRaw.trim()
                .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
            // Redirect do tipo /url?q=https://... ou /url?u=...
            if (href.startsWith("/url?")) {
                try {
                    val after = href.substringAfter("?")
                    for (part in after.split("&")) {
                        val kv = part.split("=", limit = 2)
                        if (kv.size == 2 && (kv[0] == "q" || kv[0] == "u" || kv[0] == "url")) {
                            href = URLDecoder.decode(kv[1], "UTF-8")
                            break
                        }
                    }
                } catch (e: Exception) { discardOther++; return false }
            }
            // V8 - href protocol-relative (//www.tokyvideo.com/...): antes era
            // descartado por nao comecar com http, perdendo resultado da pagina 1.
            if (href.startsWith("//")) href = "https:$href"
            // V8 - Redirect completo do Ecosia: antes era descartado por conter
            // ecosia.org. Agora decodifica o destino; so descarta se nao houver
            // destino http fora do Ecosia (link interno de verdade).
            if (href.contains("ecosia.org")) {
                val dest = decodeRedirectParam(href)
                if (dest != null && !dest.contains("ecosia.org")) {
                    href = dest
                } else {
                    discardEcosia++
                    return false
                }
            }
            if (!href.startsWith("http")) { discardOther++; return false }
            // V8 - Removido o filtro generico de "/search": descartava qualquer URL
            // com /search no caminho, inclusive resultado legitimo. Link interno
            // do Ecosia ja foi tratado acima.
            if (isStaticAsset(href)) { discardOther++; return false }
            var title = cleanTitle(titleRaw)
            if (title.length < 3) {
                // URL vinda de JSON embutido: tenta achar o titulo perto dela no HTML
                val idx = html.indexOf(hrefRaw.take(60))
                if (idx >= 0) title = titleNear(html, idx, 600)
            }
            if (title.length < 3) {
                // Ultimo recurso: usa o dominio como titulo, para nao perder o link
                try { title = URL(href).host.removePrefix("www.") } catch (e: Exception) { discardOther++; return false }
            }
            if (isNavTitle(title)) { discardOther++; return false }
            if (!seen.add(href)) { discardDup++; return false }
            out.add(SearchResult(title, href, "", "ecosia"))
            return out.size >= 20
        }

        // Estrategia 1: URLs dentro do JSON embutido ("url":"https://...")
        // V8 - O JSON pode escapar as barras (https:\/\/www.tokyvideo.com\/...)
        // e o regex antigo, que exige https:// literal, nao casava, perdendo
        // resultado da primeira pagina. Desescapa \/ antes de procurar.
        val htmlJson = html.replace("\\/", "/")
        val jsonPat = Regex("\"url\"\\s*:\\s*\"(https?://[^\"\\\\]+)\"")
        for (mm in jsonPat.findAll(htmlJson)) {
            if (add(mm.groupValues[1], titleNear(html, mm.range.first, 600))) break
        }
        val addedJson = out.size
        // Estrategia 1b: URLs codificadas (url=https%3A%2F%2F...)
        if (out.size < 20) {
            val encPat = Regex("url=(https?%3A%2F%2F[^\"&\\s]+)", RegexOption.IGNORE_CASE)
            for (mm in encPat.findAll(html)) {
                try {
                    val decoded = URLDecoder.decode(mm.groupValues[1], "UTF-8")
                    if (add(decoded, titleNear(html, mm.range.first, 600))) break
                } catch (e: Exception) { }
            }
        }
        val addedEnc = out.size - addedJson
        // Estrategia 2: links de resultado (<a href="https://...">Titulo</a>)
        if (out.size < 20) {
            val anchorPat = Regex("<a[^>]+href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
            for (mm in anchorPat.findAll(html)) {
                if (add(mm.groupValues[1], mm.groupValues[2])) break
            }
        }
        val addedAnchor = out.size - addedJson - addedEnc
        lastEcosiaParseDiag = "parse json=$addedJson enc=$addedEnc anchor=$addedAnchor, descartados ecosia=$discardEcosia outro=$discardOther dup=$discardDup"
        return out
    }

    private fun searchDuckDuckGo(query: String): List<SearchResult> {
        val q = URLEncoder.encode(query, "UTF-8")
        val diags = mutableListOf<String>()
        // Tentativa 1: html (a de sempre) + pagina 2 se a pagina 1 vier cheia
        val html = httpGet("https://html.duckduckgo.com/html/?q=$q")
        if (html.isEmpty()) {
            diags.add("html: sem resposta")
        } else {
            var parsed = parseDdgHtml(html)
            diags.add("html: html=${html.length} chars, bot=${isBotPage(html)}, resultados=${parsed.size}")
            if (parsed.isNotEmpty()) {
                if (parsed.size >= 8 && parsed.size < 20) {
                    val html2 = httpGet("https://html.duckduckgo.com/html/?q=$q&s=10")
                    if (html2.isNotEmpty()) {
                        val before = parsed.size
                        parsed = mergeResults(parsed, parseDdgHtml(html2))
                        diags.add("html pagina 2: +${parsed.size - before} (total ${parsed.size})")
                    } else {
                        diags.add("html pagina 2: sem resposta")
                    }
                }
                lastDdgDiag = "DDG: " + diags.joinToString(" | ")
                return parsed
            }
        }
        // Tentativa 2: lite + pagina 2 se a pagina 1 vier cheia
        val lite = httpGet("https://lite.duckduckgo.com/lite/?q=$q")
        if (lite.isEmpty()) {
            diags.add("lite: sem resposta")
        } else {
            var parsed = parseDdgLiteHtml(lite)
            diags.add("lite: html=${lite.length} chars, bot=${isBotPage(lite)}, resultados=${parsed.size}")
            if (parsed.isNotEmpty()) {
                if (parsed.size >= 8 && parsed.size < 20) {
                    val lite2 = httpGet("https://lite.duckduckgo.com/lite/?q=$q&s=10")
                    if (lite2.isNotEmpty()) {
                        val before = parsed.size
                        parsed = mergeResults(parsed, parseDdgLiteHtml(lite2))
                        diags.add("lite pagina 2: +${parsed.size - before} (total ${parsed.size})")
                    } else {
                        diags.add("lite pagina 2: sem resposta")
                    }
                }
                lastDdgDiag = "DDG: " + diags.joinToString(" | ")
                return parsed
            }
        }
        lastDdgDiag = "DDG: " + diags.joinToString(" | ") + " -> 0 resultados"
        return emptyList()
    }

    private fun parseDdgHtml(html: String): List<SearchResult> {
        val out = mutableListOf<SearchResult>()
        val pat = Regex("class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        for (m in pat.findAll(html)) {
            var href = m.groupValues[1]
            val title = cleanTitle(m.groupValues[2])
            if (href.contains("uddg=")) {
                try {
                    val enc = href.substringAfter("uddg=").substringBefore("&")
                    href = URLDecoder.decode(enc, "UTF-8")
                } catch (e: Exception) { }
            }
            if (href.startsWith("//")) href = "https:$href"
            if (!href.startsWith("http")) continue
            if (title.length < 3) continue
            if (out.any { it.url == href }) continue
            out.add(SearchResult(title, href, "", "duckduckgo"))
            if (out.size >= 20) break
        }
        if (out.isEmpty()) {
            val pat2 = Regex("<a[^>]+href=\"([^\"]*uddg=[^\"]+)\"[^>]*>(.*?)</a>")
            for (m in pat2.findAll(html)) {
                var href = m.groupValues[1]
                val title = cleanTitle(m.groupValues[2])
                try {
                    val enc = href.substringAfter("uddg=").substringBefore("&")
                    href = URLDecoder.decode(enc, "UTF-8")
                } catch (e: Exception) { continue }
                if (title.length < 3) continue
                out.add(SearchResult(title, href, "", "duckduckgo"))
                if (out.size >= 20) break
            }
        }
        return out
    }

    private fun parseDdgLiteHtml(html: String): List<SearchResult> {
        val out = mutableListOf<SearchResult>()
        // Lite: <a rel="nofollow" class="result-link" href="...">titulo</a>
        val pat = Regex("class=\"result-link\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>", RegexOption.DOT_MATCHES_ALL)
        for (m in pat.findAll(html)) {
            var href = m.groupValues[1]
            val title = cleanTitle(m.groupValues[2])
            if (href.contains("uddg=")) {
                try {
                    val enc = href.substringAfter("uddg=").substringBefore("&")
                    href = URLDecoder.decode(enc, "UTF-8")
                } catch (e: Exception) { continue }
            }
            if (href.startsWith("//")) href = "https:$href"
            if (!href.startsWith("http")) continue
            if (title.length < 3) continue
            if (href.contains("duckduckgo.com")) continue
            if (out.any { it.url == href }) continue
            out.add(SearchResult(title, href, "", "duckduckgo"))
            if (out.size >= 20) break
        }
        return out
    }

    fun jsonEscape(s: String): String {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ").replace("\t", " ")
    }

    fun resultsToJson(list: List<SearchResult>): String {
        val sb = StringBuilder()
        sb.append("[")
        list.forEachIndexed { idx, r ->
            if (idx > 0) sb.append(",")
            sb.append("{\"title\":\"").append(jsonEscape(r.title)).append("\",\"url\":\"").append(jsonEscape(r.url)).append("\",\"snippet\":\"").append(jsonEscape(r.snippet)).append("\",\"source\":\"").append(jsonEscape(r.source)).append("\"}")
        }
        sb.append("]")
        return sb.toString()
    }
}
