package com.example.trading_master

import android.app.*
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.*

/** User-started foreground lifetime for the shared runtime while the activity is backgrounded. */
class SimulationService : Service() {
    private var wakeLock: PowerManager.WakeLock? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private val renew = object : Runnable {
        override fun run() {
            wakeLock?.let { lock ->
                // Renew before timeout without a release/acquire gap that permits CPU sleep.
                lock.acquire(10 * 60 * 1000L)
            }
            handler.postDelayed(this, 9 * 60 * 1000L)
        }
    }
    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("simulation", "Simulasi trading aktif", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, SimulationService::class.java).setAction("STOP"), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "simulation")
            .setSmallIcon(android.R.drawable.ic_menu_sort_by_size).setContentTitle("Tradingmaster · simulasi ON")
            .setContentText("Memantau simulasi SOL, TP/SL, dan signal BTC/SOL di latar belakang.")
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Matikan & close semua", stop).build()).build()
        startForeground(1, notification)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tradingmaster:simulation")
        wakeLock?.setReferenceCounted(false)
        renew.run()
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            TradingRuntime.stop("DIHENTIKAN DARI NOTIFIKASI")
            stopSelf()
            return START_NOT_STICKY
        }
        if (!getSharedPreferences("monitoring-service", MODE_PRIVATE).getBoolean("enabled", false)) {
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            try {
                TradingRuntime.boot()
                if (TradingRuntime.blocked) {
                    TradingRuntime.stop("PEMULIHAN GAGAL")
                    stopSelf()
                } else if (!TradingRuntime.state.running) TradingRuntime.resumeMonitoring()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.e("SimulationService", "Pemulihan pemantauan gagal", e)
                stopSelf()
            }
        }
        return START_STICKY
    }
    override fun onDestroy() {
        handler.removeCallbacks(renew)
        scope.cancel()
        if (wakeLock?.isHeld == true) wakeLock?.release()
        // Unexpected destruction must not overwrite the user's ON preference.
        // Android may restart this sticky service; explicit OFF already calls stop().
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
