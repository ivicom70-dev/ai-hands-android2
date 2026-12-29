package com.aihands.app

import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Bundle
import android.provider.Settings
import android.text.format.Formatter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import fi.iki.elonen.NanoHTTPD
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private var server: LocalServer? = null
    private lateinit var logView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val ip = getLocalIp()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
        }

        val title = TextView(this).apply {
            text = "🤖 AI-Руки (Сервер активен)"
            textSize = 22f
        }

        val ipView = TextView(this).apply {
            text = "\nВведи этот адрес в panel.html:\nhttp://$ip:8080\n"
            textSize = 18f
        }

        val btnAccessibility = Button(this).apply {
            text = "Включить Спецвозможности (Accessibility)"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        logView = TextView(this).apply {
            text = "\nОжидание команд с ПК..."
            textSize = 14f
        }

        layout.addView(title)
        layout.addView(ipView)
        layout.addView(btnAccessibility)
        layout.addView(logView)
        setContentView(layout)

        startLocalServer()
    }

    private fun startLocalServer() {
        server = LocalServer(8080) { msg ->
            runOnUiThread { logView.text = "\nПоследнее действие:\n$msg" }
        }
        try {
            server?.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
        } catch (e: Exception) {
            logView.text = "Ошибка запуска сервера: ${e.message}"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        server?.stop()
    }

    @Suppress("DEPRECATION")
    private fun getLocalIp(): String {
        val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
        return Formatter.formatIpAddress(wm.connectionInfo.ipAddress)
    }

    class LocalServer(port: Int, private val onLog: (String) -> Unit) : NanoHTTPD(port) {
        override fun serve(session: IHTTPSession): Response {
            // CORS-заголовки, чтобы panel.html мог стучаться с ПК
            if (session.method == Method.OPTIONS) {
                return withCors(newFixedLengthResponse(Response.Status.OK, "text/plain", ""))
            }

            if (session.uri == "/ping") {
                val active = AgentAccessibilityService.instance != null
                onLog("PING (Accessibility: $active)")
                return withCors(newFixedLengthResponse(Response.Status.OK, "text/plain", "OK (Accessibility: $active)"))
            }

            if (session.uri == "/action" && session.method == Method.POST) {
                val files = mutableMapOf<String, String>()
                session.parseBody(files)
                val body = files["postData"] ?: "{}"

                val service = AgentAccessibilityService.instance
                    ?: return withCors(newFixedLengthResponse(
                        Response.Status.INTERNAL_ERROR,
                        "text/plain",
                        "ERROR: Включи Спецвозможности для AI-Руки на телефоне!"
                    ))

                val result = try {
                    val json = JSONObject(body)
                    service.executeCommand(json)
                } catch (e: Exception) {
                    "ERROR: ${e.message}"
                }
                onLog("$result\n$body")
                return withCors(newFixedLengthResponse(Response.Status.OK, "text/plain", result))
            }

            return withCors(newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found"))
        }

        private fun withCors(res: Response): Response {
            res.addHeader("Access-Control-Allow-Origin", "*")
            res.addHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            res.addHeader("Access-Control-Allow-Headers", "Content-Type")
            return res
        }
    }
}
