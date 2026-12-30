package com.gymmr.app.social

import com.gymmr.app.training.Backend
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.DoneSet
import com.gymmr.app.training.Feel
import com.gymmr.app.training.sceneOf
import com.gymmr.app.ui.Scene
import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable

/** What goes between the phone and `server/src/feed.ts`. */

/** How somebody shows up in a list. [me], [follows] and [followsMe] are about whoever is looking. */
@Serializable
data class Card(
    val id: String, val name: String, val handle: String, val photo: String? = null,
    val me: Boolean = false, val follows: Boolean = false, val followsMe: Boolean = false, val barred: Boolean = false,
)

@Serializable
data class Person(
    val id: String, val name: String, val handle: String, val photo: String? = null, val bio: String = "", val gym: String? = null,
    val followers: Int = 0, val following: Int = 0, val posts: Int = 0,
    val me: Boolean = false, val follows: Boolean = false, val followsMe: Boolean = false,
    // Only the person's own has these.
    val shown: Boolean = true, val gymId: String? = null, val agreed: Boolean = true,
) {
    val card get() = Card(id, name, handle, photo, me, follows, followsMe)
}

@Serializable
data class OwnGym(val id: String, val name: String)

/**
 * How things are for whoever is signed in.
 *
 * @param audience who sees posts: `everyone` with a profile, or only people who follow each other (`mutual`).
 * @param rules the version of the rules to say yes to.
 * @param news how many things happened since the last look.
 * @param posted the posts they have up, by the id of the workout.
 * @param reports how many complaints wait, or null for whoever is no admin.
 */
@Serializable
data class Standing(
    val audience: String = "everyone", val rules: String = "", val gyms: List<OwnGym> = emptyList(), val barred: Boolean = false,
    val me: Person? = null, val news: Int = 0, val posted: Map<String, String> = emptyMap(), val reports: Int? = null,
) {
    val on get() = me != null && me.shown && me.agreed && !barred
    val mutual get() = audience == "mutual"
}

/** What one exercise in a post was. @param best whether it went heavier than ever. */
@Serializable
data class Effort(val id: String, val sets: List<Weighed>, val best: Boolean = false)

@Serializable
data class Weighed(val kg: Double, val reps: Int) {
    val set get() = DoneSet(kg, reps, Feel.Good)
}

/** What a workout tells the others. The server makes it, and leaves out everything about health. */
@Serializable
data class Shown(val title: String, val day: String, val minutes: Int = 0, val kilos: Int = 0, val lines: List<Effort> = emptyList()) {
    val date: LocalDate get() = LocalDate.parse(day)
    val sets get() = lines.sumOf { it.sets.size }
    fun scene(catalog: Catalog) = sceneOf(lines.map { it.id to it.sets.size }, catalog)
}

@Serializable
data class Post(
    val id: String, val at: Long = 0, val created: String, val by: Card, val mine: Boolean = false, val workout: Shown,
    val scene: String? = null, val caption: String = "", val photo: String? = null,
    val cheers: Map<String, Int> = emptyMap(), val cheered: String? = null, val comments: Int = 0, val hidden: Boolean = false,
) {
    fun scene(catalog: Catalog): Scene = Scene.entries.find { it.name == scene } ?: workout.scene(catalog)

    /** The same after somebody taps on [kind], or takes back what they had tapped. */
    fun cheeredWith(kind: Cheer?): Post {
        val left = cheers.toMutableMap()
        cheered?.let { left[it] = (left[it] ?: 1) - 1 }
        kind?.let { left[it.id] = (left[it.id] ?: 0) + 1 }
        return copy(cheers = left.filterValues { it > 0 }, cheered = kind?.id)
    }
}

@Serializable
data class Comment(val id: String, val created: String, val by: Card, val text: String, val mine: Boolean = false, val hidden: Boolean = false)

/** Something that somebody did. @param kind `cheer`, `comment` or `follow`. */
@Serializable
data class News(
    val kind: String, val by: Card, val created: String, val fresh: Boolean = false, val post: String? = null,
    val title: String? = null, val cheer: String? = null, val text: String? = null, val follows: Boolean = false,
)

@Serializable
data class Report(
    val kind: String, val id: String, val reasons: Map<String, Int> = emptyMap(), val by: Card? = null, val text: String = "", val photo: String? = null, val hidden: Boolean = false,
)

enum class Reason(val id: String, val label: String) {
    Abuse("abuse", "Ofensa, assédio ou ódio"),
    Sexual("sexual", "Nudez ou conteúdo sexual"),
    Danger("danger", "Incentiva algo perigoso"),
    Spam("spam", "Propaganda ou golpe"),
    Fake("fake", "Se passa por outra pessoa"),
    Other("other", "Outro motivo"),
}

/** @param photo a JPEG in base64, an empty text to take it off, or null to leave it as it is. */
data class About(val name: String, val handle: String, val bio: String, val gym: String?, val photo: String? = null)

/** The part of our server that knows about people. */
class SocialServer(private val backend: Backend) {
    val rulesPage get() = backend.site + "/comunidade"

    suspend fun standing() = read(ROOT, Standing.serializer())

    suspend fun save(about: About, rules: String): Standing {
        val body = if (about.photo == null) backend.json(Same.serializer(), Same(about.name, about.handle, about.bio, about.gym, rules))
        else backend.json(Changed.serializer(), Changed(about.name, about.handle, about.bio, about.gym, rules, about.photo.ifEmpty { null }))
        return backend.decode(Standing.serializer(), backend.text(backend.request("$ROOT/me") { put(body) }))
    }

    suspend fun show(shown: Boolean): Standing =
        backend.decode(Standing.serializer(), backend.text(backend.request("$ROOT/me/shown") { put(backend.json(Visible.serializer(), Visible(shown))) }))

    suspend fun erase(): Standing = backend.decode(Standing.serializer(), backend.text(backend.request("$ROOT/me") { delete() }))

    suspend fun feed(following: Boolean, before: Long?) = read("$ROOT/feed?of=${if (following) "following" else "all"}${before?.let { "&before=$it" }.orEmpty()}", Posts.serializer()).posts
    suspend fun person(id: String, before: Long?) = read("$ROOT/people/$id${before?.let { "?before=$it" }.orEmpty()}", Visit.serializer())
    suspend fun people(words: String) = read("$ROOT/people?q=" + java.net.URLEncoder.encode(words, "UTF-8"), People.serializer()).people
    suspend fun follows(id: String, followers: Boolean) = read("$ROOT/people/$id/${if (followers) "followers" else "following"}", People.serializer()).people
    suspend fun blocked() = read("$ROOT/blocked", People.serializer()).people
    suspend fun news() = read("$ROOT/news", AllNews.serializer()).news
    suspend fun post(id: String) = read("$ROOT/posts/$id", Opened.serializer())
    suspend fun draft(workout: String) = read("$ROOT/drafts/$workout", Draft.serializer()).workout
    suspend fun reports() = read("$ROOT/reports/open", Reports.serializer()).reports
    suspend fun picture(id: String): ByteArray = backend.answer(backend.request("$ROOT/pictures/$id")) { it.body.bytes() }

    suspend fun follow(id: String, on: Boolean) = turn("$ROOT/people/$id/follow", on)
    suspend fun block(id: String, on: Boolean) = turn("$ROOT/people/$id/block", on)
    suspend fun publish(workout: String, caption: String, photo: String?, scene: Scene): Post =
        backend.decode(One.serializer(), backend.text(backend.request("$ROOT/posts") { post(backend.json(NewPost.serializer(), NewPost(workout, caption, photo, scene.name))) })).post

    suspend fun drop(post: String) = backend.text(backend.request("$ROOT/posts/$post") { delete() })
    suspend fun cheer(post: String, kind: Cheer?) = put("$ROOT/posts/$post/cheer", Cheered.serializer(), Cheered(kind?.id))
    suspend fun comment(post: String, text: String): List<Comment> =
        backend.decode(Said.serializer(), backend.text(backend.request("$ROOT/posts/$post/comments") { post(backend.json(Words.serializer(), Words(text))) })).comments

    suspend fun uncomment(id: String) = backend.text(backend.request("$ROOT/comments/$id") { delete() })
    suspend fun report(kind: String, id: String, reason: Reason) =
        backend.text(backend.request("$ROOT/reports") { post(backend.json(Complaint.serializer(), Complaint(kind, id, reason.id))) })

    /** @param how `keep`, `remove` or `bar`. */
    suspend fun settle(report: Report, how: String) = put("$ROOT/reports/open", Settled.serializer(), Settled(report.kind, report.id, how))

    private suspend fun <T> read(path: String, serializer: KSerializer<T>): T = backend.decode(serializer, backend.text(backend.request(path)))
    private suspend fun <T> put(path: String, serializer: KSerializer<T>, value: T) = backend.text(backend.request(path) { put(backend.json(serializer, value)) })
    private suspend fun turn(path: String, on: Boolean) = backend.text(backend.request(path) { if (on) put(backend.json(Empty.serializer(), Empty())) else delete() })

    @Serializable private class Empty
    @Serializable private class Same(val name: String, val handle: String, val bio: String, val gym: String?, val rules: String)
    @Serializable private class Changed(val name: String, val handle: String, val bio: String, val gym: String?, val rules: String, val photo: String?)
    @Serializable private class Visible(val shown: Boolean)
    @Serializable private class Cheered(val kind: String?)
    @Serializable private class Words(val text: String)
    @Serializable private class NewPost(val workout: String, val caption: String, val photo: String?, val scene: String)
    @Serializable private class Complaint(val kind: String, val id: String, val reason: String)
    @Serializable private class Settled(val kind: String, val id: String, val how: String)
    @Serializable private class Posts(val posts: List<Post> = emptyList())
    @Serializable private class People(val people: List<Card> = emptyList())
    @Serializable private class AllNews(val news: List<News> = emptyList())
    @Serializable private class Reports(val reports: List<Report> = emptyList())
    @Serializable private class Draft(val workout: Shown)
    @Serializable private class One(val post: Post)
    @Serializable private class Said(val comments: List<Comment> = emptyList())
    @Serializable class Visit(val profile: Person, val posts: List<Post> = emptyList())
    @Serializable class Opened(val post: Post, val comments: List<Comment> = emptyList())

    private companion object {
        const val ROOT = "/v1/social"
    }
}
