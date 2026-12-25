package com.gymmr.app.body

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.ui.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class BodyTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun bodies() = listOf(Sex.Male, Sex.Female).map { Body.of(compose.activity, it) }

    @Test
    fun everyMuscleHasAPlaceOnBothBodies() = bodies().forEach { body ->
        val drawn = (body.front.pieces + body.back.pieces).mapNotNull { it.part.muscle }.toSet()
        assertEquals(Muscle.entries.toSet(), drawn)
        // Both sides of each, because a pain is only ever on one of them.
        (body.front.pieces + body.back.pieces).filter { it.part.sided }.groupBy { it.part }.forEach { (part, pieces) ->
            assertEquals("$part", Side.entries.toSet(), pieces.map { it.side }.toSet())
        }
    }

    @Test
    fun rightIsRightFromTheFrontAndFromBehind() = bodies().forEach { body ->
        assertTrue(body.front.pieces.filter { it.side == Side.Right }.all { it.bounds.center.x < 0 })
        assertTrue(body.back.pieces.filter { it.side == Side.Right }.all { it.bounds.center.x > 0 })
    }

    @Test
    fun tapsFindTheMuscleUnderThem() = bodies().forEach { body ->
        fun Figure.hit(point: Offset, joints: Boolean = false) = at(point, 40f, joints) { part, _ -> part.one != null }
        listOf(body.front, body.back).forEach { figure ->
            figure.pieces.filter { it.part.one != null && it.distance(it.bounds.center) == 0f }.forEach {
                assertEquals(it.part to it.side, figure.hit(it.bounds.center))
            }
            figure.joints.forEach { assertEquals(it.part to it.side, figure.hit(it.at, joints = true)) }
            assertNull(figure.hit(Offset(-figure.reach, 0f)))
        }
    }

    /** What a ranking will need: a color of its own for each muscle, on the same figure. */
    @Test
    fun eachMuscleTakesItsOwnColor() {
        compose.setContent {
            Column(Modifier.background(Color(Scene.Dusk.front)).padding(12.dp)) {
                listOf(Sex.Male, Sex.Female).forEach { sex ->
                    BodyMap(sex, 390.dp, paint = { part, _ -> part.muscle?.let { Color.hsv(it.ordinal * 360f / Muscle.entries.size, 0.55f, 0.95f) } })
                }
            }
        }
        compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/body-each-muscle.png")
    }
}
