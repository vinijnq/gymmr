package com.gymmr.app.rank

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Sex
import com.gymmr.app.training.Catalog
import com.gymmr.app.ui.painting
import kotlin.coroutines.EmptyCoroutineContext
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
    fun theBoard() {
        show { BoardScreen(SampleRank.Board, Among.Everyone, gym = true, shown = true, ranked = true, onAmong = {}, onShow = {}, onBack = {}) }
        snap("rank-board")
    }
}

object SampleRank {
    private fun muscle(muscle: Muscle, division: Division, step: Int, progress: Float, by: Feat, next: Feat?) = MuscleRank(muscle, Standing(division, step, progress), by, next)

    val Middle = Rank(
        Standing(Division.Platinum, 2, 0.62f), 0,
        listOf(
            muscle(Muscle.Chest, Division.Diamond, 3, 0.4f, Feat("bench-press", 62.0, 8, "2026-03-09"), Feat("bench-press", 64.0, 8)),
            muscle(Muscle.Quads, Division.Platinum, 1, 0.7f, Feat("squat", 80.0, 8, "2026-03-11"), Feat("squat", 84.0, 8)),
            muscle(Muscle.Glutes, Division.Platinum, 1, 0.7f, Feat("squat", 80.0, 8, "2026-03-11"), Feat("squat", 84.0, 8)),
            muscle(Muscle.Triceps, Division.Platinum, 2, 0.3f, Feat("tricep-pushdown", 27.5, 12, "2026-03-09"), Feat("tricep-pushdown", 30.0, 12)),
            muscle(Muscle.Back, Division.Gold, 1, 0.5f, Feat("lat-pulldown", 55.0, 10, "2026-03-10"), Feat("lat-pulldown", 57.5, 10)),
            muscle(Muscle.Hamstrings, Division.Gold, 2, 0.8f, Feat("leg-curl", 40.0, 12, "2026-03-11"), Feat("leg-curl", 42.5, 12)),
            muscle(Muscle.Biceps, Division.Gold, 3, 0.2f, Feat("barbell-curl", 26.0, 10, "2026-03-10"), Feat("barbell-curl", 28.0, 10)),
            muscle(Muscle.Shoulders, Division.Silver, 1, 0.6f, Feat("lateral-raise", 7.0, 12, "2026-03-09"), Feat("lateral-raise", 8.0, 12)),
            muscle(Muscle.Calves, Division.Bronze, 1, 0.5f, Feat("dumbbell-calf-raise", 18.0, 15, "2026-03-11"), Feat("dumbbell-calf-raise", 20.0, 15)),
            MuscleRank(Muscle.Abs, once = true), MuscleRank(Muscle.Traps), MuscleRank(Muscle.LowerBack, hurts = true),
        ),
        shown = true,
        marks = Division.entries.drop(1).mapIndexed { at, division -> listOf(26, 35, 45, 55, 65, 75, 98, 123)[at].toDouble().let { Mark(division, it, it * 1.5, it * 1.7) } },
    )

    val Board = listOf(
        Climber(1, "Rafa Moura", Standing(Division.Legend, 3)), Climber(2, "Bia Lopes", Standing(Division.Diamond, 1)), Climber(3, "Caio", Standing(Division.Diamond, 3)),
        Climber(4, "Vinícius", Standing(Division.Platinum, 2), me = true), Climber(5, "Duda Reis", Standing(Division.Platinum, 3)),
        Climber(6, "Léo", Standing(Division.Gold, 1)), Climber(7, "Nanda", Standing(Division.Gold, 2)), Climber(8, "Téo", Standing(Division.Silver, 2)), Climber(9, "Igor", Standing(Division.Bronze, 1)),
    )
}
