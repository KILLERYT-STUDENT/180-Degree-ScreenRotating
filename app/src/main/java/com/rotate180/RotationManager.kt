package com.rotate180

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Surface

/**
 * Handles all system-level screen rotation logic.
 *
 * Uses Settings.System API to:
 * - Disable auto-rotation (accelerometer)
 * - Set a fixed user rotation to 180° or back to 0°
 *
 * This affects the ENTIRE system, not just this app.
 */
object RotationManager {

    /**
     * Check if the app has permission to write system settings.
     */
    fun hasWriteSettingsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            // Below API 23, WRITE_SETTINGS is a normal permission (granted at install)
            true
        }
    }

    /**
     * Open the system settings screen where the user can grant WRITE_SETTINGS permission.
     */
    fun requestWriteSettingsPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Check if the app has permission to draw overlay windows (Display over other apps).
     */
    fun hasOverlayPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    /**
     * Open system settings for the user to grant Overlay permission.
     */
    fun requestOverlayPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Check if the screen is currently rotated to 180°.
     */
    fun isRotated180(context: Context): Boolean {
        val currentRotation = Settings.System.getInt(
            context.contentResolver,
            Settings.System.USER_ROTATION,
            Surface.ROTATION_0
        )
        return currentRotation == Surface.ROTATION_180
    }

    /**
     * Rotate the screen 180° system-wide.
     *
     * Steps:
     * 1. Disable accelerometer-based auto-rotation
     * 2. Set fixed user rotation to 180°
     */
    fun rotateTo180(context: Context): Boolean {
        if (!hasWriteSettingsPermission(context)) return false

        try {
            // Step 1: Disable auto-rotation
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                0  // 0 = OFF (use fixed rotation)
            )

            // Step 2: Set rotation to 180°
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.USER_ROTATION,
                Surface.ROTATION_180  // = 2
            )
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }

    /**
     * Reset the screen rotation back to normal (0°) and re-enable auto-rotation.
     */
    fun resetRotation(context: Context): Boolean {
        if (!hasWriteSettingsPermission(context)) return false

        try {
            // Step 1: Set rotation back to 0°
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.USER_ROTATION,
                Surface.ROTATION_0  // = 0
            )

            // Step 2: Re-enable auto-rotation
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1  // 1 = ON (use accelerometer)
            )
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }

    /**
     * Toggle rotation: if currently 180°, reset; otherwise, rotate to 180°.
     */
    fun toggleRotation(context: Context): Boolean {
        return if (isRotated180(context)) {
            resetRotation(context)
        } else {
            rotateTo180(context)
        }
    }
}
