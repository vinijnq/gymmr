package com.gymmr.app.rank

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.training.Catalog
import com.gymmr.app.ui.painting
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The divisions, the way somebody in the middle of the climb sees them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class RankScreensTest {
    init {
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun snap(name: String) = compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")
    private fun show(content: @Composable () -> Unit) {
        compose.setContent(content)
        compose.waitForIdle()
    }

    @Test
    fun whereSomebodyIs() {
        show { RankScreen(SampleRank.Middle, Sex.Male, Catalog.of(compose.activity), "4º lugar entre 9 pessoas", {}, {}, {}) }
        snap("rank")
        compose.onNodeWithText("Músculo por músculo").performScrollTo()
        compose.onNodeWithText("Panturrilha").performScrollTo()
        snap("rank-muscles")
        compose.onNodeWithText("Peito").performScrollTo().performClick()
        snap("rank-muscle")
    }

    @Test
    fun theWholeMountain() {
        show { ClimbScreen(SampleRank.Middle) {} }
        snap("rank-climb")
        compose.onNodeWithText("Deus").performScrollTo()
        snap("rank-climb-top")
    }

    @Test
    fun goingUp() {
        show { RiseScreen(listOf(Rise(Standing(Division.Diamond, 3), Muscle.Back), Rise(Standing(Division.Platinum, 2)), Rise(Standing(Division.Gold, 3), Muscle.Biceps)), {}) {} }
        snap("rank-up")
    }

    @Test
    fun theWayIn() {
        show {
            Column(Modifier.background(Color(0xFF160C26)).padding(20.dp), Arrangement.spacedBy(16.dp)) {
                RankCard(SampleRank.Middle) {}
                RankCard(Rank(missing = 5)) {}
            }
        }
        snap("rank-card")
    }

    @Test
    fun beforeThereIsADivision() {
        show { RankScreen(Rank(missing = 5, muscles = listOf(MuscleRank(Muscle.Chest, once = true), MuscleRank(Muscle.Back), MuscleRank(Muscle.Quads))), Sex.Female, Catalog.of(compose.activity), null, {}, {}, {}) }
        snap("rank-start")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun largeTextOnASmallPhone() {
        show { RankScreen(SampleRank.Middle, Sex.Male, Catalog.of(compose.activity), "4º lugar entre 9 pessoas", {}, {}, {}) }
        snap("large-text-rank")
        compose.onNodeWithText("Ombros").performScrollTo()
        snap("large-text-rank-muscles")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun theMountainWithLargeText() {
        show { ClimbScreen(SampleRank.Middle) {} }
        snap("large-text-rank-climb")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w320dp-h568dp-320dpi", fontScale = 1.5f)
    fun goingUpWithLargeText() {
        show { RiseScreen(listOf(Rise(Standing(Division.Legend, 3)), Rise(Standing(Division.Diamond, 3), Muscle.Back)), {}) {} }
        snap("large-text-rank-up")
    }

    @Test
    fun theBoardFromOutside() {
        show { BoardScreen(null, Among.Everyone, gym = false, shown = false, ranked = true, seen = Seen.Missing, onAmong = {}, onShow = {}, onPerson = {}, onBack = {}) }
        snap("rank-board-invite")
    }

    @Test
    fun theBoard() {
        show { BoardScreen(SampleRank.Board, Among.Everyone, gym = true, shown = true, ranked = true, seen = Seen.On, onAmong = {}, onShow = {}, onPerson = {}, onBack = {}) }
        snap("rank-board")
    }
}

class ClimbTest {
    private val chest = MuscleRank(Muscle.Chest, Standing(Division.Gold, 1, 0.9f))

    @Test
    fun onlyGoingUpIsNews() {
        val first = Climb().with(Rank(Standing(Division.Gold, 1), muscles = listOf(chest)))
        assertEquals("The first time it is only the division", listOf(Rise(Standing(Division.Gold, 1))), first.rises)
        val seen = first.copy(rises = emptyList())
        val same = seen.with(Rank(Standing(Division.Gold, 1, 0.5f), muscles = listOf(chest.copy(standing = Standing(Division.Gold, 1, 1f)))))
        assertEquals(emptyList<Rise>(), same.rises)
        val up = Rise(Standing(Division.Platinum, 3), Muscle.Chest)
        val better = seen.with(Rank(Standing(Division.Gold, 1, 0.5f), muscles = listOf(chest.copy(standing = up.standing))))
        assertEquals(listOf(up), better.rises)
        assertEquals("It waits to be seen", listOf(up), better.with(better.rank!!).rises)
        assertEquals("Putting a workout right is no news", emptyList<Rise>(), seen.with(Rank(Standing(Division.Silver, 1), muscles = emptyList())).rises)
    }

    @Test
    fun everyStepLeadsToTheTop() {
        val all = generateSequence(Standing(Division.Bronze, 3)) { it.next }.toList()
        assertEquals(8 * 3 + 1, all.size)
        assertEquals(Division.God, all.last().division)
        assertEquals(all.map { it.altitude }.sorted(), all.map { it.altitude })
    }
}

object SampleRank {
    private fun muscle(muscle: Muscle, division: Division, step: Int, progress: Float, by: Feat, next: Feat?) = MuscleRank(muscle, Standing(division, step, progress), by, next)

    /** Somebody of 78 kilos, with what the server says about these very sets. */
    val Middle = Rank(
        Standing(Division.Platinum, 2, 0.62f), 0,
        listOf(
            muscle(Muscle.Chest, Division.Platinum, 1, 0.76f, Feat("bench-press", 62.0, 8, "2026-03-09"), Feat("bench-press", 64.0, 8)),
            muscle(Muscle.Back, Division.Diamond, 3, 0.23f, Feat("lat-pulldown", 55.0, 10, "2026-03-10"), Feat("lat-pulldown", 60.0, 10)),
            muscle(Muscle.Quads, Division.Platinum, 3, 0.97f, Feat("squat", 80.0, 8, "2026-03-11"), Feat("squat", 82.0, 8)),
            muscle(Muscle.Glutes, Division.Platinum, 3, 0.97f, Feat("squat", 80.0, 8, "2026-03-11"), Feat("squat", 82.0, 8)),
            muscle(Muscle.Triceps, Division.Platinum, 3, 0.56f, Feat("tricep-pushdown", 27.5, 12, "2026-03-09"), Feat("tricep-pushdown", 30.0, 12)),
            muscle(Muscle.Hamstrings, Division.Platinum, 2, 0.03f, Feat("leg-curl", 40.0, 12, "2026-03-11"), Feat("leg-curl", 45.0, 12)),
            muscle(Muscle.Biceps, Division.Gold, 1, 0.64f, Feat("barbell-curl", 26.0, 10, "2026-03-10"), Feat("barbell-curl", 28.0, 10)),
            muscle(Muscle.Shoulders, Division.Silver, 1, 0.3f, Feat("lateral-raise", 5.0, 12, "2026-03-09"), Feat("lateral-raise", 6.0, 12)),
            muscle(Muscle.Calves, Division.Gold, 1, 0.64f, Feat("dumbbell-calf-raise", 22.0, 15, "2026-03-11"), Feat("dumbbell-calf-raise", 25.0, 12)),
            MuscleRank(Muscle.Abs, once = true), MuscleRank(Muscle.Traps), MuscleRank(Muscle.LowerBack, hurts = true),
        ),
        shown = true,
        marks = listOf(30 to 42, 40 to 58, 52 to 76, 64 to 92, 74 to 110, 98 to 144, 122 to 178, 142 to 206).zip(listOf(50, 70, 90, 110, 130, 170, 208, 242)).mapIndexed { at, (two, pull) ->
            Mark(Division.entries[at + 1], two.first.toDouble(), two.second.toDouble(), pull.toDouble())
        },
    )

    val Board = listOf(
        Climber(1, "id1", "Rafa Moura", "rafa.moura", Division.Legend, 3), Climber(2, "id2", "Bia Lopes", "bia.lopes", Division.Diamond, 1), Climber(3, "id3", "Caio", "caio", Division.Diamond, 3),
        Climber(4, "id4", "Vinícius", "vinicius", Division.Platinum, 2, me = true), Climber(5, "id5", "Duda Reis", "duda.reis", Division.Platinum, 3),
        Climber(6, "id6", "Léo", "leo", Division.Gold, 1), Climber(7, "id7", "Nanda", "nanda", Division.Gold, 2), Climber(8, "id8", "Téo", "teo", Division.Silver, 2), Climber(9, "id9", "Igor", "igor", Division.Bronze, 1),
    )
}
