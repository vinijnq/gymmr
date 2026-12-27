package com.gymmr.app.coach

import com.gymmr.app.athlete.BigLift
import com.gymmr.app.athlete.Fields
import com.gymmr.app.athlete.Goal
import com.gymmr.app.athlete.Lift
import com.gymmr.app.athlete.Muscle
import com.gymmr.app.athlete.Profile
import com.gymmr.app.athlete.Tone
import com.gymmr.app.body.BodyPart
import com.gymmr.app.body.Side
import com.gymmr.app.onboarding.Exercises
import com.gymmr.app.onboarding.manner
import com.gymmr.app.onboarding.sample
import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The server keeps the recordings of what the app is known to say, and knows it by its exact words. So the words that
 * live in the app are written down for it in `server/bank/app.json`, and this notices when they changed.
 */
class BankTest {
    private val file = File("../server/bank/app.json")

    /** What the coach may open a conversation with, for everybody the screens can describe. */
    private fun openers(): List<String> {
        fun about(field: com.gymmr.app.athlete.Field<*>, profiles: List<Profile>) =
            // Half of a question that goes in pairs may be settled already.
            profiles.flatMap { profile -> listOf(profile, profile.with(Fields.WhyNow, "Saúde"), profile.with(Fields.QuitBefore, emptyList()), profile.with(Fields.DidNotWork, emptyList())) }
                .mapNotNull { profile -> plan(profile).find { field in it.fields }?.opener }
        val pains = BodyPart.entries.filter { it.one != null }.flatMap { part -> if (part.sided) Side.entries.map(part::name) else listOf(part.name(null)) }
        val hates = Muscle.entries.flatMap { muscle ->
            Exercises.map { Profile().with(Fields.Priority, listOf(muscle)).with(Fields.Hates, listOf(it.name)) }
        }
        val strong = Profile().with(Fields.Experience, 24.0).with(Fields.Weight, 100.0).with(Fields.Goals, listOf(Goal.GetStronger))
            .with(Fields.CurrentLifts, listOf(Lift(BigLift.BenchPress, 40.0, 8)))
        val chat = Fields.Chat.map { it.id }.toSet()
        val hurt = Profile().with(Fields.Injuries, listOf("Joelho, dói correndo")).with(Fields.Avoids, emptyList())
        return about(Fields.WhyNow, listOf(Profile(), Profile().with(Fields.Experience, 6.0))) +
            about(Fields.Avoids, pains.map { Profile().with(Fields.Injuries, listOf(it)) } + hates) +
            about(Fields.QuitBefore, ((3..24) + listOf(30, 36, 48, 60)).map { Profile().with(Fields.Paused, it.toDouble()) }) +
            about(Fields.QuitBefore, (5..7).map { Profile().with(Fields.TimesPerWeek, it.toDouble()).with(Fields.Experience, 0.0) }) +
            about(Fields.Sports, (6..12).map { Profile().with(Fields.Sleep, it / 2.0) }) +
            about(Fields.DidNotWork, listOf(strong)) +
            about(Fields.Worked, listOf(12, 18, 24, 36, 48, 60, 72, 84, 96, 120, 180, 240).map { Profile().with(Fields.Experience, it.toDouble()) }) +
            listOf(Profile(), hurt).flatMap { plan(it) + plan(it, asked = chat) }.map { it.opener } +
            Fields.Asked.map { it.question }
    }

    @Test
    fun theServerKnowsEveryFixedLine() {
        val lines = (listOf(CoachVoice.SPOKEN_SAMPLE) + Tone.entries.map { it.manner + it.sample } + openers().map(Feeling::curious)).distinct()
        lines.forEach { assertEquals("Loses something on the way to the voice", it, Feeling.spoken(it)) }
        val written = Json { prettyPrint = true }.encodeToString(lines) + "\n"
        if (System.getenv("UPDATE_BANK") != null) file.writeText(written)
        assertEquals("Lines changed. Run UPDATE_BANK=1 ./gradlew testDebugUnitTest --tests '*BankTest'", written, file.readText())
    }
}
