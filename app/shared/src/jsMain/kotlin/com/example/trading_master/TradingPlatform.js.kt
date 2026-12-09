@file:Suppress("UnsafeCastFromDynamic")
package com.example.trading_master

import io.ktor.client.HttpClient
import io.ktor.client.engine.js.Js
import io.ktor.client.plugins.websocket.WebSockets
import kotlin.js.Date
import kotlin.js.Promise
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private val storage: dynamic get() = js("window.localStorage")
actual fun platformIsWeb() = true
actual fun platformExport(name: String, content: String) {
    val window: dynamic = js("window")
    val document: dynamic = js("document")
    val parts: dynamic = arrayOf(content)
    val options: dynamic = js("({type: 'text/plain;charset=utf-8'})")
    val blob: dynamic = js("new Blob(parts, options)")
    val url = window.URL.createObjectURL(blob)
    val link = document.createElement("a")
    link.href = url; link.download = name
    document.body.appendChild(link); link.click(); link.remove()
    window.setTimeout({ window.URL.revokeObjectURL(url) }, 1000)
}
actual fun platformLoad(): String? = storage.getItem("tradingmaster-ledger-v1") as String?
actual fun platformSave(value: String) { storage.setItem("tradingmaster-ledger-v1", value) }
actual fun platformNow(): Long = Date.now().toLong()
actual fun platformTime(value: Long, date: Boolean): String {
    val d = Date(value.toDouble())
    val clock = "${d.getHours().toString().padStart(2, '0')}:${d.getMinutes().toString().padStart(2, '0')}"
    return if (date) "${d.getDate()}/${d.getMonth() + 1}/${d.getFullYear()} $clock" else clock
}
actual fun platformHttpClient() = HttpClient(Js) { install(WebSockets) }
actual fun platformBackground(running: Boolean) {}
actual suspend fun platformInstallLifecycle(onExit: () -> Unit): Boolean = suspendCoroutine { continuation ->
    val window: dynamic = js("window")
    val locks: dynamic = js("navigator.locks")
    if (locks == null) {
        continuation.resume(false)
    } else {
        var resumed = false
        try {
            val options: dynamic = js("({ifAvailable: true})")
            val callback: (dynamic) -> Promise<Unit> = { lock ->
                if (lock == null) {
                    resumed = true
                    continuation.resume(false)
                    Promise.resolve(Unit)
                } else {
                    // Browser-owned exclusive lock survives timer throttling and releases on crashes.
                    val held = Promise<Unit> { resolve, _ ->
                        window.addEventListener("pagehide", { _: dynamic ->
                            onExit()
                            resolve(Unit)
                        })
                        window.addEventListener("pageshow", { event: dynamic ->
                            if (event.persisted == true) window.location.reload()
                        })
                    }
                    resumed = true
                    continuation.resume(true)
                    held
                }
            }
            locks.request("tradingmaster-wallet-v1", options, callback).catch { _: dynamic ->
                if (!resumed) { resumed = true; continuation.resume(false) }
            }
        } catch (e: Exception) {
            if (!resumed) continuation.resume(false)
        }
    }
}
