package com.gymmr.app.social

import android.util.Log as Console
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gymmr.app.training.OldServer
import com.gymmr.app.training.Refused
import com.gymmr.app.ui.Scene
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where somebody is, on top of the feed. */
sealed interface Place {
    data object Edit : Place
    data object Search : Place
    data object News : Place
    data object Blocked : Place
    data object Reports : Place
    data class Somebody(val id: String) : Place
    data class Follows(val id: String, val followers: Boolean) : Place
    data class Opened(val id: String) : Place

    /** @param workout the one to post, or null to pick one. */
    data class Write(val workout: String?) : Place
}

/** A list that comes in pages. @param over whether there is no more of it. */
data class Stream(val ids: List<String> = emptyList(), val loading: Boolean = false, val loaded: Boolean = false, val over: Boolean = false, val hitch: String? = null)

/**
 * What this phone knows about the others. Only in memory: it is theirs, and gone from here once it is gone there.
 *
 * @param sync sends the workouts that the server has not got yet.
 */
class Social(private val server: SocialServer?, private val scope: CoroutineScope, private val sync: suspend () -> Unit = {}) {
    var standing by mutableStateOf<Standing?>(null)
    var hitch by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
        private set

    /** Every post seen so far, so that a tap on one shows wherever else it is. */
    val posts = mutableStateMapOf<String, Post>()
    val people = mutableStateMapOf<String, Person>()
    val streams = mutableStateMapOf<String, Stream>()
    val comments = mutableStateMapOf<String, List<Comment>>()

    /** Lists of people, by what they are: the words that were looked up, or whose followers. */
    val lists = mutableStateMapOf<String, List<Card>>()
    var news by mutableStateOf<List<News>?>(null)
    var reports by mutableStateOf<List<Report>?>(null)
    val pictures = Pictures(server)

    /** The way here, the last one being where they are. */
    val trail = mutableStateListOf<Place>()
    val rulesPage get() = server?.rulesPage
    val mutual get() = standing?.mutual == true
    val admin get() = standing?.reports != null
    private var searching: Job? = null
    private val read = mutableMapOf<String, Long>()

    /** Whether they came from another part of the app, which is where they go back to. */
    var visiting = false
        private set

    /** The same as [open], from outside of the feed. */
    fun visit(place: Place) {
        open(place)
        visiting = true
    }

    fun open(place: Place) {
        hitch = null
        if (trail.isEmpty()) visiting = false
        if (trail.lastOrNull() != place) trail += place
    }

    fun back() {
        hitch = null
        trail.removeLastOrNull()
    }

    fun check() = work { standing = it.standing() }

    /** Tells the server something. Whatever goes wrong ends up in words on the screen. */
    private fun work(loud: Boolean = true, onFail: () -> Unit = {}, block: suspend (SocialServer) -> Unit): Job = scope.launch {
        try {
            if (loud) hitch = null
            block(server ?: throw OldServer())
        } catch (e: IOException) {
            Console.i(TAG, "It did not work out: ${e.message}")
            if (loud) hitch = words(e)
            onFail()
            if (e is Refused && e.why in Closed) runCatching { standing = server?.standing() }
        }
    }

    /** One at a time, for what must not happen twice. */
    private fun once(block: suspend (SocialServer) -> Unit) {
        if (busy) return
        busy = true
        work(block = block).invokeOnCompletion { busy = false }
    }

    private fun words(e: IOException) = when {
        e is OldServer -> "O servidor ainda não tem o feed. Ele vai ser atualizado, tente mais tarde."
        e is Refused -> Reasons[e.why] ?: "Não deu certo. Tente de novo."
        else -> "Sem conexão com o servidor. Verifique a internet e tente de novo."
    }

    // --- The person's own profile ---

    fun save(about: About, onDone: () -> Unit) = once { server ->
        val standing = standing ?: server.standing()
        this.standing = server.save(about, standing.rules)
        this.standing?.me?.let { people[it.id] = it }
        forgetOthers()
        onDone()
    }

    fun show(shown: Boolean) = once { server ->
        standing = server.show(shown)
        forgetOthers()
        if (!shown) trail.clear()
    }

    /** Takes the profile and everything they posted off the server. The workouts stay. */
    fun erase() = once { server ->
        standing = server.erase()
        forgetOthers()
        trail.clear()
    }

    private fun forgetOthers() {
        streams.clear()
        posts.clear()
        lists.clear()
        comments.clear()
        news = null
    }

    // --- Lists of posts ---

    private suspend fun page(server: SocialServer, key: String, before: Long?): List<Post> = when (key) {
        ALL, FOLLOWING -> server.feed(key == FOLLOWING, before)
        else -> server.person(key, before).also { people[key] = it.profile }.posts
    }

    /** @param key [ALL], [FOLLOWING] or the id of somebody. */
    fun load(key: String, again: Boolean = false) {
        val now = streams[key] ?: Stream()
        if (now.loading || (now.over && !again)) return
        if (again || !now.loaded) read[key] = System.currentTimeMillis()
        streams[key] = now.copy(loading = true, hitch = null)
        scope.launch {
            try {
                val before = if (again) null else now.ids.lastOrNull()?.let { posts[it]?.at }
                val got = page(server ?: throw OldServer(), key, before)
                got.forEach { posts[it.id] = it }
                val ids = got.map { it.id }
                streams[key] = Stream(if (again) ids else (now.ids + ids).distinct(), loaded = true, over = ids.isEmpty())
            } catch (e: IOException) {
                Console.i(TAG, "No posts: ${e.message}")
                streams[key] = now.copy(loading = false, loaded = true, hitch = words(e))
                if (e is Refused && e.why in Closed) check()
            }
        }
    }

    /** Coming back to a list after a while reads it again from the top. */
    fun freshen(key: String) {
        if (streams[key]?.loaded == true && System.currentTimeMillis() - (read[key] ?: 0) > STALE_MILLIS) load(key, again = true)
    }

    // --- Posts ---

    fun draft(workout: String, onDraft: (Shown) -> Unit) = work { server ->
        // It may have ended a moment ago, or without a connection.
        val shown = try {
            server.draft(workout)
        } catch (e: Refused) {
            if (e.why != "no_workout") throw e
            sync()
            server.draft(workout)
        }
        onDraft(shown)
    }

    /** It ends on the post itself, already up. */
    fun publish(workout: String, caption: String, photo: String?, scene: Scene) = once { server ->
        val post = server.publish(workout, caption, photo, scene)
        posts[post.id] = post
        listOfNotNull(ALL, FOLLOWING, standing?.me?.id).forEach { key -> streams[key]?.let { streams[key] = it.copy(ids = listOf(post.id) + it.ids) } }
        standing = standing?.let { it.copy(posted = it.posted + (workout to post.id), me = it.me?.copy(posts = it.me.posts + 1)) }
        trail.clear()
        trail += Place.Opened(post.id)
    }

    fun read(post: String) = work { server ->
        val got = server.post(post)
        posts[post] = got.post
        comments[post] = got.comments
    }

    fun drop(post: String) = once { server ->
        server.drop(post)
        gone(listOf(post))
        standing = standing?.let { it.copy(posted = it.posted.filterValues { id -> id != post }, me = it.me?.copy(posts = (it.me.posts - 1).coerceAtLeast(0))) }
        if (trail.lastOrNull() == Place.Opened(post)) back()
    }

    private fun gone(ids: Collection<String>) {
        streams.keys.toList().forEach { key -> streams[key] = streams.getValue(key).let { it.copy(ids = it.ids - ids.toSet()) } }
        ids.forEach(posts::remove)
    }

    /** It shows at once, and goes back if the server never got it. */
    fun cheer(id: String, kind: Cheer?) {
        val before = posts[id] ?: return
        posts[id] = before.cheeredWith(kind)
        work(onFail = { posts[id]?.let { posts[id] = it.copy(cheers = before.cheers, cheered = before.cheered) } }) { it.cheer(id, kind) }
    }

    fun comment(post: String, text: String, onDone: () -> Unit) = once { server ->
        val all = server.comment(post, text)
        comments[post] = all
        posts[post]?.let { posts[post] = it.copy(comments = all.size) }
        onDone()
    }

    fun uncomment(post: String, id: String) = once { server ->
        server.uncomment(id)
        val left = comments[post].orEmpty().filter { it.id != id }
        comments[post] = left
        posts[post]?.let { posts[post] = it.copy(comments = left.size) }
    }

    // --- People ---

    fun search(words: String) {
        searching?.cancel()
        searching = work { lists[words] = it.people(words) }
    }

    fun follows(id: String, followers: Boolean) = work { lists[key(id, followers)] = it.follows(id, followers) }
    fun key(id: String, followers: Boolean) = "$id ${if (followers) "followers" else "following"}"
    fun blocked() = work { lists[BLOCKED] = it.blocked() }

    fun follow(id: String, on: Boolean) {
        fun mark(on: Boolean) {
            people[id]?.let { if (it.follows != on) people[id] = it.copy(follows = on, followers = it.followers + if (on) 1 else -1) }
            lists.keys.toList().forEach { key -> lists[key] = lists.getValue(key).map { if (it.id == id) it.copy(follows = on) else it } }
            news = news?.map { if (it.by.id == id) it.copy(follows = on) else it }
        }
        mark(on)
        work(onFail = { mark(!on) }) { server ->
            server.follow(id, on)
            // What there is to see has changed.
            streams.remove(FOLLOWING)
            if (mutual) { streams.remove(ALL); streams.remove(id) }
        }
    }

    fun block(id: String, on: Boolean) = once { server ->
        server.block(id, on)
        if (on) {
            gone(posts.values.filter { it.by.id == id }.map { it.id })
            comments.keys.toList().forEach { key -> comments[key] = comments.getValue(key).filter { it.by.id != id } }
            lists.keys.toList().forEach { key -> lists[key] = lists.getValue(key).filter { it.id != id } }
            news = news?.filter { it.by.id != id }
            people.remove(id)
            trail.removeAll { it == Place.Somebody(id) || (it is Place.Follows && it.id == id) || (it is Place.Opened && it.id !in posts) }
        } else {
            lists[BLOCKED] = lists[BLOCKED].orEmpty().filter { it.id != id }
            streams.clear()
        }
    }

    fun readNews() = work { server ->
        news = server.news()
        standing = standing?.copy(news = 0)
    }

    // --- What is not right ---

    fun report(kind: String, id: String, reason: Reason, onDone: () -> Unit) = once { server ->
        server.report(kind, id, reason)
        onDone()
    }

    fun readReports() = work { reports = it.reports() }

    fun settle(report: Report, how: String) = once { server ->
        server.settle(report, how)
        reports = reports?.minus(report)
        standing = standing?.copy(reports = reports?.size)
        if (how != "keep") {
            streams.clear()
            posts.remove(report.id)
        }
    }

    companion object {
        const val ALL = "all"
        const val FOLLOWING = "following"
        const val BLOCKED = "blocked"
        private const val TAG = "Social"
        private const val STALE_MILLIS = 60_000L
        private val Closed = setOf("off", "barred", "rules")
        private val Reasons = mapOf(
            "taken" to "Esse @ já é de outra pessoa.",
            "handle" to "Esse @ não serve. Use de 3 a 20 letras sem acento, números, ponto ou traço embaixo.",
            "name" to "Esse nome não serve. Use de 1 a 40 letras.",
            "picture" to "Não consegui ler essa foto. Escolha outra.",
            "full" to "O gymmr não tem mais lugar para fotos agora. Dá pra seguir sem ela.",
            "gone" to "Isso não está mais aqui.",
            "posted" to "Esse treino já está no feed.",
            "empty" to "Esse treino não tem nenhuma série feita para mostrar.",
            "no_workout" to "Esse treino ainda não chegou no servidor. Espere um pouco e tente de novo.",
            "quota" to "Chegou no limite de hoje. Amanhã dá de novo.",
            "barred" to "Seu perfil foi tirado do feed por quebrar as regras.",
            "off" to "Ligue seu perfil para ver o feed.",
            "rules" to "As regras do feed mudaram. Leia e aceite para continuar.",
        )
    }
}
