package com.supernova.launcher.baselineprofile

import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// WARNING: the generator uninstalls and reinstalls the launcher on the
// device it runs on, wiping its data; see the module's build file.
//
// Drives the launcher through what every session does first: a cold start
// onto the home screen, the drawer opened and scrolled, and back home. The
// classes and methods that run are what the profile pre-compiles, so a fresh
// install starts on AOT code instead of interpreting its way to the first
// frame.
//
// The phone's home and the TV's are two apps in one: run it with a phone and a
// TV (an emulator will do) attached together, so the profile holds both.
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        assumeFalse(isTv)
        collectPhone()
    }

    @Test
    fun generateTv() {
        assumeTrue(isTv)
        collectTv()
    }

    private fun collectPhone() = rule.collect(
        packageName = PACKAGE,
        includeInStartupProfile = true
    ) {
        // The package's launch intent resolves to the Settings alias; the
        // home screen is what a start should mean here.
        val home = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .setPackage(PACKAGE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivityAndWait(home)
        device.waitForIdle()

        val width = device.displayWidth
        val height = device.displayHeight
        // Swipe up from the lower half of the page: the drawer.
        device.swipe(width / 2, height * 2 / 3, width / 2, height / 5, 20)
        device.wait(Until.hasObject(By.res(PACKAGE, "drawerSheet")), 3_000)
        device.waitForIdle()
        // A couple of scrolls through the app list, then back home.
        repeat(2) {
            device.swipe(width / 2, height * 3 / 4, width / 2, height / 4, 15)
            device.waitForIdle()
        }
        device.pressBack()
        device.waitForIdle()
        device.pressBack()
        device.waitForIdle()
    }

    // The TV's home, past its welcome: along its rows and down them, the apps
    // list opened and scrolled, then the settings.
    private fun collectTv() = rule.collect(
        packageName = PACKAGE,
        includeInStartupProfile = true
    ) {
        startActivityAndWait(
            Intent(Intent.ACTION_MAIN)
                .setClassName(PACKAGE, "com.supernova.launcher.tv.TvActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        device.waitForIdle()
        if (iteration == 0) press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP)
        // To the rail, whose first icon opens the apps list.
        press(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)
        press(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_RIGHT)
        press(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER)
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BACK)
    }

    private fun MacrobenchmarkScope.press(vararg keys: Int) = keys.forEach {
        device.pressKeyCode(it)
        SystemClock.sleep(KEY_MS)
    }

    private val isTv: Boolean
        get() = InstrumentationRegistry.getInstrumentation().context.packageManager
            .hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private companion object {
        const val KEY_MS = 500L
        const val PACKAGE = "fr.vroot.pulsarnova"
    }
}
