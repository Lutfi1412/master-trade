package com.example.trading_master

import kotlinx.serialization.json.*
import kotlin.math.floor

object SignalFeed {
    fun timeWib(ts: Long): String {
        if (ts <= 0) return "--:--:--"
        val seconds = (ts / 1000 + 7 * 3600) % 86400
        return listOf(seconds / 3600, seconds / 60 % 60, seconds % 60).joinToString(":") { it.toString().padStart(2, '0') }
    }
    private fun number(o: JsonObject, key: String) = o[key]?.jsonPrimitive?.doubleOrNull?.takeIf { it.isFinite() }
    fun stream(text: String): SignalTrade? = runCatching {
        val o = Json.parseToJsonElement(text).jsonObject
        val p = number(o, "p") ?: return null
        val q = number(o, "q") ?: return null
        val ts = o["T"]?.jsonPrimitive?.longOrNull ?: o["E"]?.jsonPrimitive?.longOrNull ?: return null
        val maker = o["m"]?.jsonPrimitive?.booleanOrNull ?: return null
        if (p <= 0 || q <= 0) return null
        SignalTrade(p, floor(p * q * 100 + .5) / 100, ts, if (maker) "SELL" else "BUY")
    }.getOrNull()
    fun seed(text: String): List<SignalTrade> = Json.parseToJsonElement(text).jsonArray.map { item ->
        val o = item.jsonObject
        val p = number(o, "price") ?: error("Harga REST tidak valid")
        val q = number(o, "quoteQty") ?: error("Nilai REST tidak valid")
        require(p > 0 && q >= 0)
        SignalTrade(p, floor(q * 100 + .5) / 100, o.getValue("time").jsonPrimitive.long,
            if (o.getValue("isBuyerMaker").jsonPrimitive.boolean) "SELL" else "BUY")
    }.asReversed()
    fun snapshot(text: String): Map<SignalPair, List<SignalTrade>> {
        val root = Json.parseToJsonElement(text).jsonObject
        val result = mutableMapOf<SignalPair, List<SignalTrade>>()
        for ((symbol, value) in root) for (market in SignalMarket.entries) {
            val array = value.jsonObject[market.key] as? JsonArray ?: continue
            result[SignalPair(symbol, market)] = array.map { item ->
                val o = item.jsonObject
                val p = number(o, "price") ?: error("Harga snapshot tidak valid")
                val q = number(o, "qty") ?: error("Nilai snapshot tidak valid")
                val side = o.getValue("status").jsonPrimitive.content
                require(p > 0 && q >= 0 && side in listOf("BUY", "SELL"))
                SignalTrade(p, q, o["ts"]?.jsonPrimitive?.longOrNull ?: 0, side, o["time"]?.jsonPrimitive?.content ?: "")
            }
        }
        return result
    }
    fun streamUrl(pair: SignalPair) = if (pair.market == SignalMarket.SPOT) "wss://stream.binance.com:9443/ws/${pair.symbol.lowercase()}@trade"
        else "wss://fstream.binance.com/market/ws/${pair.symbol.lowercase()}@aggTrade"
    fun restUrl(pair: SignalPair, limit: Int) = if (pair.market == SignalMarket.SPOT) "https://api.binance.com/api/v3/trades?symbol=${pair.symbol}&limit=$limit"
        else "https://fapi.binance.com/fapi/v1/trades?symbol=${pair.symbol}&limit=$limit"
}

/** WebSocket opens first; seed merges only pending trades newer than REST's newest timestamp. */
class SignalBuffer(private val limit: Int) {
    private var seeded = false
    private var items = emptyList<SignalTrade>()
    private val pending = mutableListOf<SignalTrade>()
    fun push(trade: SignalTrade) {
        if (!seeded) { if (pending.size < 5000) pending += trade }
        else items = (listOf(trade) + items).take(limit)
    }
    fun seed(trades: List<SignalTrade>) {
        val newest = trades.firstOrNull()?.ts ?: Long.MIN_VALUE
        items = (pending.filter { it.ts > newest }.asReversed() + trades).take(limit)
        pending.clear(); seeded = true
    }
    fun snapshot() = items
}
