package com.diego.dj

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppInstrumentedTest {
    @Test
    fun targetPackageIsTheApplicationPackage() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext

        assertEquals("com.diego.dj", targetContext.packageName)
    }
}
