package com.example.trading_master

import kotlin.test.Test
import kotlin.test.assertEquals

class SignalHourlyChartTest {
    @Test fun hourlyCountsRespectBoundariesAndIgnoreSystemEvents() {
        fun log(id: Long, ts: Long, side: String, type: String = "SIGNAL") =
            SignalLog(id = id, ts = ts, title = "test", side = side, type = type)
        val h = SIGNAL_HOUR_MS
        val result = signalHours(listOf(
            log(1, h - 1, "BUY"), log(2, h, "SELL"), log(3, h + 1, "BUY"),
            log(4, h + 2, "SELL"), log(5, h + 3, "BUY", "SYSTEM"),
            log(6, h + 4, ""), log(7, 100_000 * h, "SELL")
        ).reversed())
        assertEquals(listOf(SignalHour(0, 1, 0), SignalHour(h, 1, 2), SignalHour(100_000 * h, 0, 1)), result)
    }
}
