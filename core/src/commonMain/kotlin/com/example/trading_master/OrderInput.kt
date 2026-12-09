package com.example.trading_master

enum class EntryBasis { CAPITAL, NOTIONAL }
data class EntryQuote(val margin: Double, val notional: Double, val fee: Double, val remaining: Double) {
    val debit get() = margin + fee
}

/** Dollar input boundary; the persisted IDR ledger remains compatible with existing wallets. */
fun quoteEntry(state: TradingState, input: Double, percent: Boolean, basis: EntryBasis, leverage: Int): EntryQuote {
    require(input.isFinite() && input > 0) { "Nominal harus lebih dari nol." }
    require(leverage in 1..125) { "Leverage harus bilangan bulat 1–125x." }
    require(!percent || input <= 100) { "Persentase harus lebih dari 0 sampai 100%." }
    val requested = if (percent) state.available * input / 100 else input * state.fx
    val margin = if (basis == EntryBasis.CAPITAL) requested else requested / leverage
    val notional = margin * leverage
    val fee = notional * state.entryFeeRate / 100
    require(margin.isFinite() && notional.isFinite() && fee.isFinite()) { "Nominal terlalu besar." }
    return EntryQuote(margin, notional, fee, state.available - margin - fee)
}

fun maximumEntry(state: TradingState, basis: EntryBasis, leverage: Int): Double {
    require(leverage in 1..125)
    val margin = state.available / (1 + leverage * state.entryFeeRate / 100)
    return (if (basis == EntryBasis.CAPITAL) margin else margin * leverage) / state.fx
}

/** Invert Position.roi, including both fees; targetPercent is signed net ROI. */
fun roiPrice(position: Position, targetPercent: Double): Double {
    require(targetPercent.isFinite() && targetPercent > -100) { "ROI harus lebih besar dari −100%." }
    val target = (position.margin + position.entryFee) * targetPercent / 100
    val exposure = position.quantity * position.fx
    val direction = if (position.side == Side.LONG) 1 else -1
    val price = (target + position.entryFee + direction * position.entry * exposure) /
        (exposure * (direction - position.closeFeeRate / 100))
    require(price.isFinite() && price > 0) { "Target ROI tidak menghasilkan harga SOL yang valid." }
    return price
}

data class ExitLevels(val tp: Double?, val sl: Double?)
fun resolveLevels(position: Position, roiMode: Boolean, tp: Double?, sl: Double?): ExitLevels {
    if (!roiMode) return ExitLevels(tp, sl)
    require(tp == null || tp.isFinite() && tp > 0) { "Target profit harus persen positif." }
    require(sl == null || sl.isFinite() && sl > 0 && sl < 100) { "Batas rugi harus lebih dari 0 dan kurang dari 100%." }
    return ExitLevels(tp?.let { roiPrice(position, it) }, sl?.let { roiPrice(position, -it) })
}

fun previewPosition(state: TradingState, quote: EntryQuote, side: Side, leverage: Int) = Position(
    0, side, state.price, quote.margin, leverage, quote.notional / state.fx / state.price,
    quote.fee, state.closeFeeRate, state.fx, 0
)

/** Currency input helpers do not round-trip through Double, preserving long values and decimal commas. */
fun rupiahRaw(input: String): String? {
    val raw = input.replace(".", "").replace(" ", "").removePrefix("Rp")
    return raw.takeIf { it.length <= 22 && it.count { c -> c == ',' } <= 1 && it.all { c -> c.isDigit() || c == ',' } }
}
fun groupRupiah(raw: String): String {
    val whole = raw.substringBefore(',')
    val grouped = whole.reversed().chunked(3).joinToString(".").reversed()
    return grouped + if (',' in raw) "," + raw.substringAfter(',') else ""
}
fun parseRupiah(input: String): Double = rupiahRaw(input)?.replace(',', '.')?.toDoubleOrNull()
    ?.takeIf { it.isFinite() } ?: error("Masukkan nominal Rupiah yang valid.")
