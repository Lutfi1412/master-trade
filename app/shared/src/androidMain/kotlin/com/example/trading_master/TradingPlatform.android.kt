package com.example.trading_master

import android.content.Context
import android.content.Intent
import android.net.http.HttpResponseCache.install
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AndroidTrading {
    lateinit var context: Context
    var background: (Boolean) -> Unit = {}
    var export: (String, String) -> Unit = { _, _ -> error("Activity tidak tersedia untuk ekspor.") }
}
actual fun platformIsWeb() = false
actual fun platformExport(name: String, content: String) = AndroidTrading.export(name, content)
actual fun platformLoad(): String? = AndroidTrading.context
    .getSharedPreferences("tradingmaster", Context.MODE_PRIVATE).getString("ledger-v1", null)
actual fun platformSave(value: String) {
    check(AndroidTrading.context.getSharedPreferences("tradingmaster", Context.MODE_PRIVATE)
        .edit().putString("ledger-v1", value).commit()) { "Gagal menulis data perangkat." }
}
actual fun platformNow(): Long = System.currentTimeMillis()
actual fun platformTime(value: Long, date: Boolean): String =
    SimpleDateFormat(if (date) "dd MMM yyyy HH:mm:ss" else "HH:mm", Locale.forLanguageTag("id-ID")).format(Date(value))
actual fun platformHttpClient() = HttpClient(OkHttp) { install(WebSockets) }
actual fun platformBackground(running: Boolean) = AndroidTrading.background(running)
actual suspend fun platformInstallLifecycle(onExit: () -> Unit) = true
