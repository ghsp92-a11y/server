package com.tokyvideo.proxy

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.net.URLDecoder

class PickActivity : AppCompatActivity() {
    private lateinit var webView: WebView
    private lateinit var tvInfo: TextView
    private lateinit var btnUsePage: Button
    private lateinit var btnCancel: Button
    private var pickId: String = ""
    private var query: String = ""
    private var alreadySent = false
    private var lastSeenUrl: String = ""

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pick)
        webView = findViewById(R.id.webView)
        tvInfo = findViewById(R.id.tvInfo)
        btnUsePage = findViewById(R.id.btnUsePage)
        btnCancel = findViewById(R.id.btnCancel)

        pickId = intent.getStringExtra("pick_id") ?: PickStore.pendingPickId ?: "manual"
        query = intent.getStringExtra("query") ?: PickStore.pendingQuery ?: ""
        alreadySent = false
        tvInfo.text = "Busca: $query\nToque em um resultado para enviar para a TV.\nSe o toque nao enviar, toque em USAR ESTA PAGINA."

        btnUsePage.setOnClickListener {
            val u = webView.url ?: lastSeenUrl
            if (u.isNullOrBlank()) {
                Toast.makeText(this, "Ainda nao abriu nenhuma pagina", Toast.LENGTH_SHORT).show()
            } else {
                // Se ainda estiver no Google, nao envia o Google em si
                if (isGoogleSearchUrl(u) || isGoogleRedirectUrl(u)) {
                    val real = extractGoogleRedirect(u)
                    if (real != null) sendPick(real)
                    else Toast.makeText(this, "Ainda esta na pagina do Google. Toque num resultado primeiro.", Toast.LENGTH_SHORT).show()
                } else {
                    sendPick(u)
                }
            }
        }
        btnCancel.setOnClickListener {
            Toast.makeText(this, "Escolha cancelada", Toast.LENGTH_SHORT).show()
            finish()
        }

        val cm = CookieManager.getInstance()
        cm.setAcceptCookie(true)
        cm.setAcceptThirdPartyCookies(webView, true)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.loadWithOverviewMode = true
        webView.settings.useWideViewPort = true
        webView.settings.setSupportZoom(true)
        webView.settings.builtInZoomControls = true
        webView.settings.displayZoomControls = false
        // Links com target=_blank do Google abrem nova janela: precisa disso, senao o toque nao faz nada
        webView.settings.setSupportMultipleWindows(true)
        webView.settings.javaScriptCanOpenWindowsAutomatically = true
        // UA de Chrome mobile: sem isso o Google serve pagina de "navegador nao suportado" / captcha no WebView
        webView.settings.userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

        webView.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                // Google abre resultado em nova janela: cria um WebView temporario e repassa a URL para o mesmo fluxo de pick
                val temp = WebView(this@PickActivity)
                temp.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                        val u = req?.url?.toString() ?: return false
                        return handleUrl(u)
                    }
                    override fun onPageStarted(v: WebView?, u: String?, fav: android.graphics.Bitmap?) {
                        if (u != null) handleUrl(u)
                        super.onPageStarted(v, u, fav)
                    }
                }
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                transport?.webView = temp
                resultMsg?.sendToTarget()
                return true
            }
        }

        webView.webViewClient = object : WebViewClient() {
            // 1) Clique / navegacao explicita
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url?.toString() ?: return false
                return handleUrl(url)
            }
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                return handleUrl(url)
            }
            // 2) Redirect HTTP 302 e navegacao por JS: shouldOverride NAO e chamado nesses casos,
            // mas onPageStarted / doUpdateVisitedHistory SIM. Sem eles o toque so navegava dentro do WebView.
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (url != null) handleUrl(url)
                super.onPageStarted(view, url, favicon)
            }
            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (url != null) handleUrl(url)
                super.doUpdateVisitedHistory(view, url, isReload)
            }
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url != null) {
                    lastSeenUrl = url
                    // Ultima chance: se a pagina final ja e o destino (redirect ja aconteceu), envia
                    handleUrl(url)
                }
            }
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    tvInfo.text = "Erro ao carregar o Google: ${error?.description ?: "sem conexao"}\nToque em Cancelar e tente de novo na TV."
                }
                super.onReceivedError(view, request, error)
            }
        }
        loadGoogle()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTop: novo /pick reusa esta tela em vez de empilhar varias
        val nid = intent.getStringExtra("pick_id")
        val nq = intent.getStringExtra("query")
        if (!nid.isNullOrBlank()) pickId = nid
        if (nq != null) query = nq
        alreadySent = false
        tvInfo.text = "Busca: $query\nToque em um resultado para enviar para a TV."
        loadGoogle()
    }

    private fun loadGoogle() {
        val encoded = try { java.net.URLEncoder.encode(query, "UTF-8") } catch (e: Exception) { query }
        webView.loadUrl("https://www.google.com/search?q=$encoded")
    }

    private fun isGoogleSearchUrl(url: String): Boolean {
        return try {
            val u = Uri.parse(url)
            val host = u.host ?: ""
            (host.contains("google.")) && (u.path?.contains("/search") == true)
        } catch (e: Exception) { url.contains("google.com/search") }
    }
    private fun isGoogleRedirectUrl(url: String): Boolean {
        return try {
            val u = Uri.parse(url)
            val host = u.host ?: ""
            host.contains("google.") && (u.path == "/url" || u.path?.endsWith("/url") == true)
        } catch (e: Exception) { url.contains("/url?") }
    }
    private fun isGoogleSystemUrl(url: String): Boolean {
        val low = url.lowercase()
        return low.contains("consent.google.") || low.contains("accounts.google.") ||
            low.contains("google.com/sorry") || low.contains("google.com/recaptcha") ||
            low.contains("google.com/search") || isGoogleRedirectUrl(url) ||
            low.contains("policies.google.") || low.contains("support.google.")
    }

    private fun extractGoogleRedirect(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            // Formatos atuais: /url?sa=t&url=https%3A...  /url?q=https%3A...  /url?u=https%3A...
            var raw: String? = uri.getQueryParameter("url")
            if (raw.isNullOrBlank()) raw = uri.getQueryParameter("q")
            if (raw.isNullOrBlank()) raw = uri.getQueryParameter("u")
            if (raw.isNullOrBlank()) return null
            var decoded = try { URLDecoder.decode(raw, "UTF-8") } catch (e: Exception) { raw }
            // As vezes vem duplamente codificado
            if (decoded.contains("%3A") || decoded.contains("%2F")) {
                try { decoded = URLDecoder.decode(decoded, "UTF-8") } catch (e: Exception) {}
            }
            if (decoded.startsWith("http")) decoded else null
        } catch (e: Exception) { null }
    }

    /**
     * Retorna true se a URL foi consumida como pick (nao deixa o WebView navegar).
     * Retorna false se o WebView deve continuar carregando (pagina do Google / consentimento).
     */
    private fun handleUrl(url: String): Boolean {
        if (alreadySent) return true
        if (url.isBlank()) return false
        lastSeenUrl = url
        // Pagina de busca do Google: deixa carregar
        if (isGoogleSearchUrl(url)) return false
        // Redirect do Google: extrai o destino real
        if (isGoogleRedirectUrl(url)) {
            val real = extractGoogleRedirect(url)
            if (real != null) {
                sendPick(real)
                return true
            }
            // Sem parametro url/q: deixa o WebView seguir o redirect, o destino vai cair em onPageStarted/doUpdateVisitedHistory
            return false
        }
        // Consentimento / login / captcha / politicas: deixa carregar, nao e pick
        if (isGoogleSystemUrl(url)) return false
        // Qualquer outro http(s) ja e o destino escolhido
        if (url.startsWith("http")) {
            sendPick(url)
            return true
        }
        return false
    }

    private fun sendPick(realUrl: String) {
        if (alreadySent) return
        if (realUrl.contains("google.")) return
        if (!realUrl.startsWith("http")) return
        alreadySent = true
        PickStore.complete(pickId, realUrl)
        if (pickId.startsWith("teste-")) {
            PickStore.lastPickedUrl = realUrl
        }
        Toast.makeText(this, "Enviado para a TV", Toast.LENGTH_LONG).show()
        tvInfo.text = "Enviado!\n$realUrl\nPode voltar para a TV."
        webView.postDelayed({ finish() }, 900)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        try { webView.onPause() } catch (e: Exception) {}
    }
    override fun onResume() {
        super.onResume()
        try { webView.onResume() } catch (e: Exception) {}
    }
    override fun onDestroy() {
        try {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        } catch (e: Exception) {}
        super.onDestroy()
    }
}
