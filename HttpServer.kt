package com.tokyvideo.proxy

import android.content.Context
import android.content.Intent
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

class ProxyHttpServer(private val context: Context, private val port: Int = 8080) : Thread() {
    @Volatile private var running = true
    private var serverSocket: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    var onLog: ((String) -> Unit)? = null

    private fun log(msg: String) { onLog?.invoke(msg) }

    override fun run() {
        try {
            serverSocket = ServerSocket(port)
            log("Servidor na porta $port")
            while (running) {
                val socket = serverSocket?.accept() ?: break
                pool.execute { handle(socket) }
            }
        } catch (e: Exception) {
            log("Erro servidor: ${e.message}")
        }
    }

    fun stopServer() {
        running = false
        try { serverSocket?.close() } catch (e: Exception) {}
    }

    private fun parseQuery(qs: String?): Map<String, String> {
        val map = mutableMapOf<String, String>()
        if (qs.isNullOrBlank()) return map
        for (part in qs.split("&")) {
            val kv = part.split("=", limit = 2)
            if (kv.size == 2) {
                try { map[URLDecoder.decode(kv[0], "UTF-8")] = URLDecoder.decode(kv[1], "UTF-8") } catch (e: Exception) {}
            }
        }
        return map
    }

    private fun handle(socket: Socket) {
        try {
            socket.soTimeout = 20000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val out = BufferedWriter(OutputStreamWriter(socket.getOutputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0]
            val fullPath = parts[1]
            val path = fullPath.substringBefore("?")
            val qs = if (fullPath.contains("?")) fullPath.substringAfter("?") else ""
            val params = parseQuery(qs).toMutableMap()
            var line: String?
            var contentLength = 0
            while (reader.readLine().also { line = it } != null && line!!.isNotEmpty()) {
                if (line!!.lowercase().startsWith("content-length:")) {
                    contentLength = line!!.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }
            var body = ""
            if (method == "POST" && contentLength > 0) {
                val buf = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val r = reader.read(buf, read, contentLength - read)
                    if (r <= 0) break
                    read += r
                }
                body = String(buf, 0, read)
                val bodyParams = parseQuery(body)
                for ((k, v) in bodyParams) if (!params.containsKey(k)) params[k] = v
            }

            val json: String
            when (path) {
                "/", "/ping" -> {
                    json = "{\"ok\":true,\"service\":\"tokyvideo-proxy\",\"version\":\"1.9\",\"versionCode\":10}"
                }
                "/search" -> {
                    val rawQ = params["q"] ?: ""
                    val q = Scraper.normalizeQuery(rawQ)
                    val engine = params["engine"] ?: "auto"
                    val adjustment = if (q != rawQ) " -> consulta ajustada: $q" else ""
                    val engineNote = when (engine.trim().lowercase()) {
                        "ecosia" -> "somente Ecosia"
                        "duckduckgo", "ddg" -> "somente DuckDuckGo"
                        else -> "Ecosia PRIMEIRO, DDG so completa"
                    }
                    log("SEARCH q=$rawQ$adjustment engine=$engine mode=${params["mode"] ?: ""} - $engineNote")
                    val results = if (q.isBlank()) emptyList() else Scraper.search(q, engine)
                    json = Scraper.resultsToJson(results)
                    val ecosiaCount = results.count { it.source == "ecosia" }
                    val ddgCount = results.count { it.source == "duckduckgo" }
                    if (Scraper.lastEcosiaDiag.isNotEmpty()) log(Scraper.lastEcosiaDiag)
                    if (Scraper.lastDdgDiag.isNotEmpty()) log(Scraper.lastDdgDiag)
                    log("SEARCH retornou ${results.size} resultados (Ecosia $ecosiaCount, DDG $ddgCount)")
                }
                "/pick" -> {
                    val q = params["q"] ?: ""
                    var id = params["id"] ?: ""
                    if (id.isBlank()) id = System.currentTimeMillis().toString()
                    PickStore.createJob(id, q)
                    log("PICK id=$id q=$q - aguardando escolha")
                    val intent = Intent(context, PickActivity::class.java).apply {
                        putExtra("pick_id", id)
                        putExtra("query", q)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    // startActivity fora da main thread + app em 2o plano e bloqueado no Android 10+.
                    // Tenta na main thread e SEMPRE posta notificacao: se o sistema bloquear a abertura,
                    // o usuario toca na notificacao e a tela abre.
                    try {
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            try { context.startActivity(intent) } catch (e: Exception) { log("Falha abrir PickActivity: ${e.message}") }
                            ProxyService.showPickNotification(context, id, q)
                        }
                    } catch (e: Exception) { log("Falha abrir PickActivity: ${e.message}") }
                    json = "{\"ok\":true,\"id\":\"${Scraper.jsonEscape(id)}\",\"status\":\"waiting\"}"
                }
                "/pick-result" -> {
                    val id = params["id"] ?: ""
                    val job = PickStore.get(id)
                    if (job == null) {
                        json = "{\"status\":\"not_found\"}"
                    } else if (job.status == "picked") {
                        json = "{\"status\":\"picked\",\"url\":\"${Scraper.jsonEscape(job.url ?: "")}\"}"
                    } else {
                        json = "{\"status\":\"waiting\"}"
                    }
                }
                else -> {
                    json = "{\"ok\":false,\"error\":\"not_found\"}"
                }
            }

            val bytes = json.toByteArray(Charsets.UTF_8)
            val resp = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nAccess-Control-Allow-Origin: *\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n$json"
            out.write(resp)
            out.flush()
            socket.close()
        } catch (e: Exception) {
            try { socket.close() } catch (_: Exception) {}
        }
    }
}
