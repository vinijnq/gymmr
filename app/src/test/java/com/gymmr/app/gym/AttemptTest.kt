package com.gymmr.app.gym

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class AttemptTest {
    private fun start() = Attempt(RuntimeEnvironment.getApplication())

    @Test
    fun aModelThatShowedKeepsTheDoorOpen() {
        start().run { begin(); survived() }
        assertTrue(start().allowed)
    }

    @Test
    fun goingDownWhileDrawingLeavesOnlyThePictures() {
        start().begin()
        assertFalse(start().allowed)
    }
}
