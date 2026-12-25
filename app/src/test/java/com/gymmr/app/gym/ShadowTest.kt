package com.gymmr.app.gym

import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ShadowTest {
    @Test
    fun everyModelHasItsShadow() {
        val assets = RuntimeEnvironment.getApplication().assets
        Equipment.entries.forEach { assertNotNull(it.name, assets.shadow(it)) }
    }
}
