package com.example.trading_master

import android.app.Application
import android.content.Intent

/** Initialize storage and service control even when Android restarts without an Activity. */
class TradingApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidTrading.context = applicationContext
        AndroidTrading.background = { running ->
            val preferences = getSharedPreferences("monitoring-service", MODE_PRIVATE)
            check(preferences.edit().putBoolean("enabled", running).commit()) {
                "Gagal menyimpan status layanan."
            }
            val intent = Intent(this, SimulationService::class.java)
            if (running) startForegroundService(intent) else stopService(intent)
        }
    }
}
