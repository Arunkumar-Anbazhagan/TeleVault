package com.televault.core.common

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BatteryOptimizationHelperTest {

    private val testPackageName = "com.televault.test"
    private lateinit var mockContext: Context
    private lateinit var mockPowerManager: PowerManager

    @Before
    fun setUp() {
        mockContext = mockk(relaxed = true)
        mockPowerManager = mockk(relaxed = true)

        every { mockContext.packageName } returns testPackageName
        every { mockContext.getSystemService(Context.POWER_SERVICE) } returns mockPowerManager
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    @Test
    fun testIsIgnoringBatteryOptimizationsWhenOptimizationActiveReturnsFalse() {
        // When battery optimization is enabled, isIgnoringBatteryOptimizations on PM returns false
        every { mockPowerManager.isIgnoringBatteryOptimizations(testPackageName) } returns false

        val isIgnored = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(mockContext)

        assertFalse(isIgnored)
    }

    @Test
    fun testIsIgnoringBatteryOptimizationsWhenExemptedReturnsTrue() {
        // When app is exempted/whitelisted, isIgnoringBatteryOptimizations returns true
        every { mockPowerManager.isIgnoringBatteryOptimizations(testPackageName) } returns true

        val isIgnored = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(mockContext)

        assertTrue(isIgnored)
    }

    @Test
    fun testIsIgnoringBatteryOptimizationsWhenPowerManagerNullDefaultsToTrue() {
        every { mockContext.getSystemService(Context.POWER_SERVICE) } returns null

        val isIgnored = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(mockContext)

        assertTrue(isIgnored)
    }

    @Test
    fun testCreateExemptionRequestIntent() {
        val mockUri = mockk<Uri>()
        mockkStatic(Uri::class)
        every { Uri.parse("package:$testPackageName") } returns mockUri
        mockkConstructor(Intent::class)
        every { anyConstructed<Intent>().action } returns Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
        every { anyConstructed<Intent>().data } returns mockUri

        val intent = BatteryOptimizationHelper.createExemptionRequestIntent(mockContext)

        assertNotNull(intent)
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, intent.action)
        assertEquals(mockUri, intent.data)
    }

    @Test
    fun testCreateGenericBatterySettingsIntent() {
        mockkConstructor(Intent::class)
        every { anyConstructed<Intent>().action } returns Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS

        val intent = BatteryOptimizationHelper.createGenericBatterySettingsIntent()

        assertNotNull(intent)
        assertEquals(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, intent.action)
    }
}
