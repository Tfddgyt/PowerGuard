package com.example.powerguard

import android.app.*
import android.app.admin.DevicePolicyManager
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat

class PowerGuardService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private var blackOverlay: View? = null

    private var pressCount = 0
    private var lastPressTime = 0L
    private val requiredPresses = 5
    private val maxGapMs = 2500L

    private val handler = Handler(Looper.getMainLooper())

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON) {
                val now = System.currentTimeMillis()
                if (now - lastPressTime > maxGapMs) {
                    pressCount = 1
                } else {
                    pressCount++
                }
                lastPressTime = now

                if (pressCount >= requiredPresses) {
                    hideBlackOverlay()
                    pressCount = 0
                } else {
                    showBlackOverlay()
                    handler.postDelayed({
                        if (dpm.isAdminActive(adminComponent)) {
                            dpm.lockNow()
                        }
                    }, 80)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        dpm = getSystemService(DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, AdminReceiver::class.java)

        registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
        startForeground(1, createNotification())
    }

    private fun showBlackOverlay() {
        if (blackOverlay != null) return
        val view = View(this).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            isFocusable = true
            isHapticFeedbackEnabled = false
            setOnTouchListener { _, _ -> true }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else
                WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.OPAQUE
        ).apply { screenBrightness = 0.0f }

        windowManager.addView(view, params)
        blackOverlay = view
    }

    private fun hideBlackOverlay() {
        blackOverlay?.let {
            windowManager.removeView(it)
            blackOverlay = null
        }
    }

    private fun createNotification(): Notification {
        val channelId = "power_guard_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channelId, "PowerGuard", NotificationManager.IMPORTANCE_LOW)
            )
        }
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("PowerGuard شغال")
            .setContentText("اضغط باور 5 مرات ورا بعض لفتح الشاشة")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(screenReceiver)
        hideBlackOverlay()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
