package com.rotate180

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat

/**
 * Foreground Service that keeps the screen rotation locked at 180°.
 *
 * It uses two methods concurrently for absolute reliability:
 *  1. Writes System Settings (USER_ROTATION / ACCELEROMETER_ROTATION)
 *  2. Creates an invisible overlay window with SCREEN_ORIENTATION_REVERSE_PORTRAIT
 *     to force Android to rotate the active screen display system-wide (e.g. YouTube).
 */
class RotationService : Service() {

    companion object {
        const val CHANNEL_ID = "rotation_channel"
        const val NOTIFICATION_ID = 180
        const val ACTION_STOP = "com.rotate180.ACTION_STOP"

        @Volatile
        var isActive: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, RotationService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                // Direct settings fallback if service fails
                RotationManager.rotateTo180(context)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RotationService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var overlayView: View? = null

    /**
     * Watches USER_ROTATION — if anything flips it away from 180°, we push it back.
     */
    private val rotationObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            enforceRotation()
        }
    }

    /**
     * Watches ACCELEROMETER_ROTATION — if auto-rotate gets turned back on, we disable it.
     */
    private val accelObserver = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            enforceRotation()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            RotationManager.resetRotation(this)
            removeOverlay()
            isActive = false
            stopSelf()
            return START_NOT_STICKY
        }

        // Apply rotation via Settings API
        RotationManager.rotateTo180(this)
        isActive = true

        // Apply rotation via WindowManager Overlay (bulletproof method for modern Android)
        showOverlay()

        // Show persistent notification
        try {
            startForeground(NOTIFICATION_ID, buildNotification())
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Register observers
        try {
            contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.USER_ROTATION),
                false,
                rotationObserver
            )
            contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                false,
                accelObserver
            )
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return START_STICKY
    }

    override fun onDestroy() {
        isActive = false
        removeOverlay()
        try {
            contentResolver.unregisterContentObserver(rotationObserver)
            contentResolver.unregisterContentObserver(accelObserver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Shows an invisible, 0x0 overlay window that requests a reverse portrait layout.
     * This forces the entire Android display to rotate 180° system-wide.
     */
    private fun showOverlay() {
        if (!RotationManager.hasOverlayPermission(this)) return
        if (overlayView != null) return

        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            overlayView = View(this)

            val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val params = WindowManager.LayoutParams(
                0, 0,
                layoutFlag,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.LEFT
                screenOrientation = ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT // 9 = 180 deg
            }

            windowManager?.addView(overlayView, params)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun removeOverlay() {
        try {
            if (windowManager != null && overlayView != null) {
                windowManager?.removeView(overlayView)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            overlayView = null
            windowManager = null
        }
    }

    private fun enforceRotation() {
        try {
            val currentRotation = Settings.System.getInt(
                contentResolver,
                Settings.System.USER_ROTATION,
                Surface.ROTATION_0
            )
            val autoRotate = Settings.System.getInt(
                contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                0
            )

            if (currentRotation != Surface.ROTATION_180 || autoRotate != 0) {
                RotationManager.rotateTo180(this)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Screen Rotation",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when the screen is rotated 180°"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, RotationService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Screen rotated 180°")
            .setContentText("Tap to open • Rotation is locked")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Reset to Normal",
                stopPending
            )
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
