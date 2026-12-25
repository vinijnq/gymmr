package com.gymmr.app.gym

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.gymmr.app.ui.Swipe
import com.gymmr.app.ui.swiped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GymTest {
    @Test
    fun unsureDoesNotCountAsHavingIt() {
        val gym = Gym().with(Equipment.LegPress, Has.Yes).with(Equipment.Bench, Has.Unsure).with(Equipment.LegCurl, Has.No)
        assertEquals(listOf(Equipment.LegPress), gym.available)
        assertEquals(Equipment.entries - Equipment.LegPress - Equipment.LegCurl, gym.toCheck)
    }

    @Test
    fun whereADragGoesDecidesTheAnswer() {
        val card = Size(1000f, 1000f)
        assertEquals(Swipe.Right, swiped(Offset(400f, 50f), card))
        assertEquals(Swipe.Left, swiped(Offset(-400f, 50f), card))
        assertEquals(Swipe.Up, swiped(Offset(100f, -400f), card))
        assertNull(swiped(Offset(100f, -80f), card))
        assertNull(swiped(Offset(0f, 500f), card))
    }
}
