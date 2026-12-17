package com.tokyvideo.proxy

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.text.format.Formatter
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private lateinit var tvIp: TextView
    private lateinit var tvLog: TextView
    private lateinit var btnToggle: Button
    private lateinit var btnTestGoogle: Button
    private lateinit var btnClear: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        tvIp = findViewById(R.id.tvIp)
        tvLog = findViewById(R.id.tvLog)
        btnToggle = findViewById(R.id.btnToggle)
        btnTestGoogle = findViewById(R.id.btnTestGoogle)
        btnClear = findViewById(R.id.btnClear)

        tvIp.text = "IP: ${getIp()} : 8080\nNo Roku, configure esse IP em Configurar IP do celular"

        LogBus.listener = { msg ->
            runOnUiThread {
                tvLog.append("\n" + msg)
            }
        }

        btnToggle.setOnClickListener {
            if (ProxyService.isRunning) {
                stopService(Intent(this, ProxyService::class.java))
                btnToggle.text = "Iniciar servidor"
                Toast.makeText(this, "Servidor parado", Toast.LENGTH_SHORT).show()
            } else {
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                }
                startService(Intent(this, ProxyService::class.java))
                btnToggle.text = "Parar servidor"
                Toast.makeText(this, "Servidor iniciado na porta 8080", Toast.LENGTH_SHORT).show()
            }
        }
        btnTestGoogle.setOnClickListener {
            val intent = Intent(this, PickActivity::class.java)
            intent.putExtra("pick_id", "teste-${System.currentTimeMillis()}")
            intent.putExtra("query", "tokyvideo")
            startActivity(intent)
        }
        btnClear.setOnClickListener { tvLog.text = "Log:" }

        if (!ProxyService.isRunning) {
            startService(Intent(this, ProxyService::class.java))
            btnToggle.text = "Parar servidor"
        }
    }

    private fun getIp(): String {
        return try {
            val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
            Formatter.formatIpAddress(wm.connectionInfo.ipAddress)
        } catch (e: Exception) { "192.168.0.?" }
    }
}
