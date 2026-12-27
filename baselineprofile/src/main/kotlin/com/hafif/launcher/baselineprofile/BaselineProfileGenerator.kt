package com.hafif.launcher.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupAndDrawerScroll() {
        rule.collect(
            packageName = "com.hafif.launcher",
            includeInStartupProfile = true,
        ) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.pkg("com.hafif.launcher")), 5_000)

            val appsBtn = device.wait(Until.findObject(By.descContains("Uygulamalar")), 3_000)
                ?: device.findObject(By.descContains("Apps"))
            appsBtn?.click()
            device.waitForIdle()
            val scrollable = device.wait(Until.findObject(By.scrollable(true)), 3_000)
            if (scrollable != null) {
                scrollable.setGestureMargin(device.displayWidth / 6)
                repeat(2) {
                    scrollable.fling(Direction.DOWN)
                    device.waitForIdle()
                }
                scrollable.fling(Direction.UP)
            }
        }
    }
}
