package com.televault.core.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

object BatteryOptimizationHelper {

    /**
     * Checks whether the application is currently exempted from battery optimizations.
     * Returns true if battery optimizations are ignored (unrestricted background execution),
     * or false if battery optimizations are active.
     */
    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }

    /**
     * Creates an Intent to prompt the user directly to whitelist this app from battery optimizations.
     * Uses Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS with a package URI.
     */
    fun createExemptionRequestIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:${context.packageName}")
        )
    }

    /**
     * Creates a fallback Intent to open the generic Battery Optimization settings list
     * in case the direct exemption prompt cannot be opened.
     */
    fun createGenericBatterySettingsIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }
}
