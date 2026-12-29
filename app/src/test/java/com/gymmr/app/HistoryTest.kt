package com.gymmr.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.gymmr.app.training.Book
import com.gymmr.app.training.CORRECTED
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Doing
import com.gymmr.app.training.HistoryScreen
import com.gymmr.app.training.Kept
import com.gymmr.app.training.LocalSprites
import com.gymmr.app.training.Look
import com.gymmr.app.training.Sample
import com.gymmr.app.training.Sprites
import com.gymmr.app.training.Story
import com.gymmr.app.training.StoryPainter
import com.gymmr.app.training.records
import com.gymmr.app.training.scene
import com.gymmr.app.ui.painting
import java.io.File
import kotlin.coroutines.EmptyCoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Looking back on workouts, putting them right and showing them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "pt-rBR-w411dp-h891dp-420dpi")
class HistoryTest {
    init {
        painting = EmptyCoroutineContext
    }

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private var book by mutableStateOf(Sample.book(doneToday = true))
    private val catalog by lazy { Catalog.of(compose.activity) }

    private fun snap(name: String) = compose.onNode(isRoot()).captureRoboImage("src/test/screenshots/$name.png")

    private fun open(start: String? = null, doing: Doing = Doing.See) {
        Sample.drawStandIns(compose.activity)
        compose.setContent {
            CompositionLocalProvider(LocalSprites provides Sprites(File(compose.activity.noBackupFilesDir, "exercises"), null)) {
                HistoryScreen(book, catalog, Sample.Day, { book = book.with(it) }, {}, start, doing, onPost = {})
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun anOldWorkoutIsPutRight() {
        open()
        snap("history")
        compose.onNodeWithText("Perna completa").performClick()
        snap("history-workout")
        compose.onNodeWithContentDescription("Editar treino").performClick()
        snap("history-edit")
        compose.onNodeWithText("Agachamento livre").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Mais carga").performClick()
        snap("history-edit-sets")
        compose.onNodeWithText("Pronto").performScrollTo().performClick()
        compose.onNodeWithText("Salvar alterações").performClick()
        val log = book.logs.first { it.id == "b2" }
        assertEquals(listOf(82.0, 80.0, 80.0, 80.0), log.entries.first().sets.map { it.kg })
        assertTrue(CORRECTED in log.changes)
        assertEquals("It goes to the server", listOf(log), book.unsent)
        assertEquals("And what comes back does not undo it", log, book.with(Kept(logs = Sample.book(doneToday = true).logs)).logs.first { it.id == "b2" })
    }

    @Test
    fun theStoryIsPaintedAndShown() {
        open("b2", Doing.Share)
        snap("history-share")
        val log = book.logs.first { it.id == "b2" }
        for (look in Look.entries) StoryPainter(compose.activity).paint(Story.of(log, book.records(catalog)[log.id].orEmpty(), catalog), look, log.scene(catalog))
            .captureRoboImage("src/test/screenshots/story-${look.name.lowercase()}.png")
    }

    @Test
    fun whatIsTooOldForTheServerStays() {
        val all = Sample.history().logs
        assertEquals(all.size, Book(logs = all).with(Kept(logs = all.takeLast(3))).logs.size)
    }
}
