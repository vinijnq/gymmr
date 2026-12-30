package com.gymmr.app.social

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText
import com.gymmr.app.food.HitchCard
import com.gymmr.app.home.formatted
import com.gymmr.app.training.Book
import com.gymmr.app.training.Catalog
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.StatusBarScrim
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.TextInput
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import com.gymmr.app.ui.veil
import java.time.Instant
import kotlinx.coroutines.delay

/** Whatever is open on top of the feed. Nothing is when [Social.trail] is empty. */
@Composable
fun SocialScreens(social: Social, book: Book, catalog: Catalog, account: String, now: Instant) {
    val place = social.trail.lastOrNull() ?: return
    BackHandler(onBack = social::back)
    val menu = rememberPostMenu(social)
    CompositionLocalProvider(LocalPictures provides social.pictures) {
        rememberSaveableStateHolder().SaveableStateProvider("${social.trail.size} $place") {
            when (place) {
                Place.Edit -> EditProfile(social, account)
                Place.Search -> SearchScreen(social)
                Place.News -> NewsScreen(social, now)
                Place.Blocked -> BlockedScreen(social)
                Place.Reports -> ReportsScreen(social)
                is Place.Somebody -> PersonScreen(social, place.id, catalog, now, menu)
                is Place.Follows -> FollowsScreen(social, place)
                is Place.Opened -> PostScreen(social, place.id, catalog, now, menu)
                is Place.Write -> WriteScreen(social, place.workout, book, catalog, now)
            }
        }
        menu.Sheets()
    }
}

/** A title, the way back, and whatever there is under it. */
@Composable
internal fun Plain(title: String, onBack: () -> Unit, scene: Scene = FeedScene, end: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalGround provides Color(scene.front)) {
        Column(Modifier.fillMaxSize().background(LocalGround.current).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.column().padding(top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                IconButton(Icons.Back, "Voltar", onBack)
                Text(title, Modifier.weight(1f).semantics { heading() }, Type.Title)
                end()
            }
            content()
        }
    }
}

// --- Somebody ---

@Composable
private fun PersonScreen(social: Social, id: String, catalog: Catalog, now: Instant, menu: PostMenu) {
    LaunchedEffect(id) { social.load(id, again = true) }
    val person = social.people[id]
    val stream = social.streams[id] ?: Stream()
    val list = rememberLazyListState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val scene = person?.scene ?: FeedScene
    CompositionLocalProvider(LocalGround provides Color(scene.front)) {
        Box(Modifier.fillMaxSize().background(LocalGround.current)) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 24.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()), horizontalAlignment = Alignment.CenterHorizontally) {
                item {
                    LivingScene(scene, Actor.Nobody, Modifier.fillMaxWidth().height(190.dp + statusBar), sun = { 0.8f }, ceiling = statusBar + 50.dp)
                    if (person != null) About(social, person, scene)
                }
                if (person != null && stream.loaded && stream.ids.isEmpty() && stream.hitch == null) item {
                    Text(
                        when {
                            person.me -> "Seus posts aparecem aqui."
                            social.mutual && !(person.follows && person.followsMe) -> "Os treinos de ${person.name} aparecem quando vocês dois se seguem."
                            else -> "${person.name} ainda não postou nenhum treino."
                        },
                        Modifier.column().padding(vertical = 24.dp), Type.Muted,
                    )
                }
                posts(social, id, catalog, now, menu)
            }
            StatusBarScrim { if (list.firstVisibleItemIndex > 0) 300 else list.firstVisibleItemScrollOffset }
            Row(Modifier.align(Alignment.TopCenter).column().padding(top = statusBar + 8.dp), Arrangement.SpaceBetween) {
                IconButton(Icons.Back, "Voltar", social::back, color = veil())
                if (person != null) {
                    if (person.me) Invite(person) else IconButton(Icons.More, "Mais opções", { menu.open(Suspect("profile", person.id, person.card), mine = false) }, color = veil())
                }
            }
        }
    }
}

/** Tells a friend outside the app where to find them. */
@Composable
private fun Invite(person: Person) {
    val context = LocalContext.current
    IconButton(Icons.Share, "Convidar amigos", {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Me segue no gymmr: procura @${person.handle} no feed do app.")
        context.startActivity(Intent.createChooser(send, null))
    }, color = veil())
}

@Composable
private fun About(social: Social, person: Person, scene: Scene) {
    Column(Modifier.column().offset(y = (-34).dp)) {
        Box(Modifier.background(LocalGround.current, androidx.compose.foundation.shape.RoundedCornerShape(33.dp)).padding(5.dp)) { Face(person.card, 96.dp) }
        Spacer(Modifier.height(10.dp))
        Text(person.name, Modifier.semantics { heading() }, Type.Display.copy(fontSize = 34.sp, lineHeight = 38.sp))
        Text(listOfNotNull("@${person.handle}", person.gym).joinToString("  ·  "), style = Type.Muted)
        if (person.bio.isNotBlank()) Text(person.bio, Modifier.padding(top = 10.dp))
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(26.dp)) {
            Count(person.posts, if (person.posts == 1) "post" else "posts")
            Count(person.followers, if (person.followers == 1) "seguidor" else "seguidores") { social.open(Place.Follows(person.id, followers = true)) }
            Count(person.following, "seguindo") { social.open(Place.Follows(person.id, followers = false)) }
        }
        when {
            person.me -> Button("Editar perfil", { social.open(Place.Edit) }, Modifier.fillMaxWidth(), outlined = true)
            person.follows -> Button("Seguindo", { social.follow(person.id, false) }, Modifier.fillMaxWidth(), outlined = true)
            else -> Button(if (person.followsMe) "Seguir de volta" else "Seguir", { social.follow(person.id, true) }, Modifier.fillMaxWidth(), color = scene.accent)
        }
        social.hitch?.let { HitchCard(it, Modifier.padding(top = 12.dp)) }
    }
}

@Composable
private fun Count(number: Int, what: String, onClick: (() -> Unit)? = null) {
    Column((if (onClick == null) Modifier else Modifier.pressable(onClick = onClick)).semantics(mergeDescendants = true) {}.padding(vertical = 4.dp)) {
        Text(number.formatted(), style = Type.Title.copy(fontSize = 22.sp, lineHeight = 26.sp))
        Text(what, style = Type.Small)
    }
}

// --- Lists of people ---

@Composable
internal fun PersonRow(card: Card, social: Social, end: @Composable () -> Unit = { FollowButton(card, social) }) {
    // Next to a big button there would be no room left for a name in large letters.
    val large = LocalDensity.current.fontScale > 1.3f
    val who = @Composable { modifier: Modifier ->
        Row(modifier.pressable(label = "Ver perfil") { social.open(Place.Somebody(card.id)) }.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Face(card, 48.dp)
            Column {
                One(card.name, Type.Strong)
                One("@${card.handle}" + if (card.followsMe) "  ·  segue você" else "", Type.Small)
            }
        }
    }
    if (large) Column(Modifier.column().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) { who(Modifier.fillMaxWidth()); end() }
    else Row(Modifier.column().padding(vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { who(Modifier.weight(1f)); end() }
}

@Composable
private fun FollowButton(card: Card, social: Social) {
    if (!card.me) Small(if (card.follows) "Seguindo" else "Seguir", quiet = card.follows) { social.follow(card.id, !card.follows) }
}

@Composable
private fun Small(text: String, quiet: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.pressable(shape = com.gymmr.app.ui.ChipShape, onClick = onClick).background(if (quiet) Colors.Card else Colors.White)
            .border(1.dp, if (quiet) Colors.Border else Color.Transparent, com.gymmr.app.ui.ChipShape).padding(16.dp, 11.dp),
        Alignment.Center,
    ) { Text(text, style = Type.Small.copy(color = if (quiet) Colors.White else Colors.Black, fontWeight = FontWeight(560))) }
}

@Composable
private fun SearchScreen(social: Social) {
    var words by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(words) {
        // Whoever is typing is not done with every letter.
        if (words.isNotBlank()) delay(250)
        social.search(words.trim())
    }
    Plain("Procurar pessoas", social::back) {
        TextInput(words, { words = it.take(60) }, "Nome ou @", Modifier.column(), action = ImeAction.Search)
        social.hitch?.let { HitchCard(it, Modifier.column().padding(top = 12.dp)) }
        val found = social.lists[words.trim()]
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (found != null && found.isEmpty()) item {
                Text(if (words.isBlank()) "Ainda não tem mais ninguém por aqui. Chame a galera pelo botão de convidar no seu perfil." else "Ninguém com esse nome.", Modifier.column().padding(vertical = 12.dp), Type.Muted)
            }
            if (words.isBlank() && !found.isNullOrEmpty()) item { Text("Pra você seguir", Modifier.column().padding(vertical = 8.dp), Type.Strong) }
            items(found.orEmpty(), key = { it.id }) { PersonRow(it, social) }
        }
    }
}

@Composable
private fun FollowsScreen(social: Social, place: Place.Follows) {
    LaunchedEffect(place) { social.follows(place.id, place.followers) }
    Plain(if (place.followers) "Seguidores" else "Seguindo", social::back) {
        social.hitch?.let { HitchCard(it, Modifier.column()) }
        val people = social.lists[social.key(place.id, place.followers)]
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (people != null && people.isEmpty()) item { Text("Ninguém ainda.", Modifier.column().padding(vertical = 12.dp), Type.Muted) }
            items(people.orEmpty(), key = { it.id }) { PersonRow(it, social) }
        }
    }
}

@Composable
private fun BlockedScreen(social: Social) {
    LaunchedEffect(Unit) { social.blocked() }
    Plain("Pessoas bloqueadas", social::back) {
        social.hitch?.let { HitchCard(it, Modifier.column()) }
        val people = social.lists[Social.BLOCKED]
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (people != null && people.isEmpty()) item { Text("Você não bloqueou ninguém.", Modifier.column().padding(vertical = 12.dp), Type.Muted) }
            items(people.orEmpty(), key = { it.id }) { card -> PersonRow(card, social) { Small("Desbloquear", quiet = true) { social.block(card.id, false) } } }
        }
    }
}

// --- One post, and what was said to it ---

@Composable
private fun PostScreen(social: Social, id: String, catalog: Catalog, now: Instant, menu: PostMenu) {
    LaunchedEffect(id) { social.read(id) }
    val post = social.posts[id]
    val comments = social.comments[id]
    var words by rememberSaveable { mutableStateOf("") }
    val scene = post?.scene(catalog) ?: FeedScene
    CompositionLocalProvider(LocalGround provides Color(scene.front)) {
        Column(Modifier.fillMaxSize().background(LocalGround.current).statusBarsPadding().navigationBarsPadding().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.column().padding(top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                IconButton(Icons.Back, "Voltar", social::back)
                Text("Treino", Modifier.semantics { heading() }, Type.Title)
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (post != null) item { PostView(post, catalog, now, PostActions(menu.actions.onPerson, {}, menu.actions.onCheer, menu.actions.onMenu), whole = true) }
                social.hitch?.let { item { HitchCard(it, Modifier.column().padding(vertical = 12.dp)) } }
                if (comments != null && comments.isEmpty()) item { Text("Seja a primeira pessoa a comentar.", Modifier.column().padding(vertical = 14.dp), Type.Muted) }
                items(comments.orEmpty(), key = { it.id }) { one ->
                    Said(one, now, onPerson = { social.open(Place.Somebody(one.by.id)) }) { menu.open(Suspect("comment", one.id, one.by, id), one.mine || post?.mine == true) }
                }
            }
            if (post != null) {
                Divider()
                Row(Modifier.column().padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
                    TextInput(words, { words = it.take(300) }, "Escreva um comentário", Modifier.weight(1f), singleLine = false, action = ImeAction.Default)
                    val ready = words.isNotBlank() && !social.busy
                    IconButton(Icons.Send, "Enviar", { social.comment(id, words) { words = "" } }, size = 52.dp, color = if (ready) scene.accent else Colors.Card, iconColor = if (ready) Colors.Black else Colors.Gray, enabled = ready)
                }
            }
        }
    }
}

@Composable
private fun Said(comment: Comment, now: Instant, onPerson: () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.column().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.pressable(label = "Ver perfil", onClick = onPerson).semantics { contentDescription = "Perfil de ${comment.by.name}" }) { Face(comment.by, 38.dp) }
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                One(comment.by.name, Type.Strong.copy(fontSize = 15.sp), Modifier.weight(1f, fill = false))
                Text(ago(comment.created, now), style = Type.Small)
            }
            Text(comment.text, style = Type.Body.copy(fontSize = 15.sp, lineHeight = 21.sp))
            if (comment.hidden) Text("Só você vê. Recebeu denúncias e vai ser revisto.", style = Type.Small)
        }
        Box(Modifier.size(40.dp).pressable(onClick = onMenu).semantics { contentDescription = "Opções do comentário" }, Alignment.Center) { com.gymmr.app.ui.Icon(Icons.More, color = Colors.Gray, size = 18.dp) }
    }
}

// --- What is new ---

@Composable
private fun NewsScreen(social: Social, now: Instant) {
    LaunchedEffect(Unit) { social.readNews() }
    Plain("Novidades", social::back) {
        social.hitch?.let { HitchCard(it, Modifier.column()) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val waiting = social.standing?.reports ?: 0
            if (waiting > 0) item {
                Button(if (waiting == 1) "1 denúncia para ver" else "$waiting denúncias para ver", { social.open(Place.Reports) }, Modifier.column().padding(bottom = 10.dp), outlined = true)
            }
            val news = social.news
            if (news != null && news.isEmpty()) item { Text("Quando alguém reagir, comentar ou seguir você, aparece aqui.", Modifier.column().padding(vertical = 12.dp), Type.Muted) }
            items(news.orEmpty()) { one -> Happened(one, now, social) }
        }
    }
}

@Composable
private fun Happened(one: News, now: Instant, social: Social) {
    val cheer = Cheer.of(one.cheer)
    Row(
        Modifier.column().pressable { social.open(if (one.post != null) Place.Opened(one.post) else Place.Somebody(one.by.id)) }.semantics(mergeDescendants = true) {}.padding(vertical = 11.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Face(one.by, 48.dp)
        Column(Modifier.weight(1f)) {
            BasicText(buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight(640))) { append(one.by.name) }
                append(when (one.kind) {
                    "cheer" -> " reagiu com ${cheer?.label ?: "Força"} ao seu treino ${one.title.orEmpty()}"
                    "comment" -> " comentou: ${one.text.orEmpty()}"
                    else -> " começou a seguir você"
                })
            }, style = Type.Body.copy(fontSize = 15.sp, lineHeight = 21.sp), maxLines = 3)
            Text(ago(one.created, now), style = Type.Small)
        }
        if (cheer != null) CheerIcon(cheer, 32.dp)
        if (one.kind == "follow" && !one.follows) Small("Seguir de volta", quiet = false) { social.follow(one.by.id, true) }
        if (one.fresh) Spacer(Modifier.size(8.dp).background(FeedScene.accent, CircleShape))
    }
}

// --- What the admin looks at ---

@Composable
private fun ReportsScreen(social: Social) {
    LaunchedEffect(Unit) { social.readReports() }
    Plain("Denúncias", social::back) {
        social.hitch?.let { HitchCard(it, Modifier.column()) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val reports = social.reports
            if (reports != null && reports.isEmpty()) item { Text("Nada para ver agora.", Modifier.column().padding(vertical = 12.dp), Type.Muted) }
            items(reports.orEmpty(), key = { it.kind + it.id }) { Suspicious(it, social) }
        }
    }
}

@Composable
private fun Suspicious(report: Report, social: Social) {
    var sure by rememberSaveable { mutableStateOf("") }
    Column(Modifier.column().padding(vertical = 14.dp)) {
        report.by?.let { by ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Face(by, 40.dp)
                Column {
                    One("${by.name}, @${by.handle}", Type.Strong)
                    Text(when (report.kind) { "post" -> "Post"; "comment" -> "Comentário"; else -> "Perfil" } + if (report.hidden) ", já fora do feed" else "", style = Type.Small)
                }
            }
        }
        report.photo?.let { id -> rememberPicture(id)?.let { androidx.compose.foundation.Image(it, "Foto denunciada", Modifier.padding(top = 10.dp).height(220.dp)) } }
        if (report.text.isNotBlank()) Text(report.text, Modifier.padding(top = 10.dp))
        Text(report.reasons.entries.sortedByDescending { it.value }.joinToString("\n") { (id, n) -> "$n× ${Reason.entries.find { it.id == id }?.label ?: id}" }, Modifier.padding(vertical = 10.dp), Type.Small)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Button("Deixar", { social.settle(report, "keep") }, Modifier.weight(1f), outlined = true, enabled = !social.busy)
            Button(if (sure == "remove") "Apagar?" else "Apagar", { if (sure == "remove") social.settle(report, "remove") else sure = "remove" }, Modifier.weight(1f), outlined = sure != "remove", enabled = !social.busy)
        }
        if (report.by?.barred != true) TextButton(if (sure == "bar") "Tirar mesmo? A pessoa sai do feed" else "Tirar a pessoa do feed", { if (sure == "bar") social.settle(report, "bar") else sure = "bar" }, color = if (sure == "bar") Warning else Colors.Gray)
    }
    Divider(Modifier.column())
}
