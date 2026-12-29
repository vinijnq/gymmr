package com.gymmr.app.social

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.gymmr.app.food.HitchCard
import com.gymmr.app.training.Catalog
import com.gymmr.app.ui.Actor
import com.gymmr.app.ui.Button
import com.gymmr.app.ui.Colors
import com.gymmr.app.ui.Divider
import com.gymmr.app.ui.Icon
import com.gymmr.app.ui.IconButton
import com.gymmr.app.ui.Icons
import com.gymmr.app.ui.LivingScene
import com.gymmr.app.ui.LocalGround
import com.gymmr.app.ui.Scene
import com.gymmr.app.ui.Text
import com.gymmr.app.ui.TextButton
import com.gymmr.app.ui.Type
import com.gymmr.app.ui.column
import com.gymmr.app.ui.pressable
import java.time.Instant
import kotlinx.coroutines.launch

/** What the feed has around it when no post says otherwise. */
val FeedScene = Scene.Dusk

/**
 * The workouts of everybody, or the way in for whoever is not in it.
 *
 * @param now goes on, so that what was just posted does not stay that way.
 * @param onScene tells the rest of the screen which landscape is up, so that all of it is in the same place.
 */
@Composable
fun FeedTab(social: Social, catalog: Catalog, now: Instant, onScene: (Scene) -> Unit) {
    LifecycleResumeEffect(social) {
        val asking = social.check()
        onPauseOrDispose { asking.cancel() }
    }
    CompositionLocalProvider(LocalPictures provides social.pictures) {
        val standing = social.standing
        when {
            standing == null -> Waiting(social)
            !standing.on -> Invitation(social, standing)
            else -> Feed(social, standing, catalog, now, onScene)
        }
    }
}

@Composable
internal fun Waiting(social: Social) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(20.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        val hitch = social.hitch
        if (hitch == null) Text("Abrindo o feed...", style = Type.Muted) else {
            HitchCard(hitch)
            TextButton("Tentar de novo", { social.check() }, color = Colors.White)
        }
    }
}

/** Nobody shows up to the others before this. */
@Composable
internal fun Invitation(social: Social, standing: Standing) {
    val hidden = standing.me != null && !standing.me.shown
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        LivingScene(FeedScene, Actor.Athlete, Modifier.fillMaxWidth().height(300.dp), sun = { 0.35f }, ceiling = 90.dp)
        Column(Modifier.column().padding(top = 8.dp, bottom = 24.dp)) {
            Text(
                when {
                    standing.barred -> "Perfil fora do feed"
                    hidden -> "Seu perfil está escondido"
                    standing.me != null -> "As regras mudaram"
                    else -> "Treine junto"
                },
                Modifier.semantics { heading() }, Type.Display,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    standing.barred -> "Ele foi tirado por quebrar as regras. Para pedir revisão, escreva para o suporte."
                    hidden -> "Ninguém vê você, seus posts nem seus comentários. Está tudo guardado para quando quiser voltar."
                    standing.me != null -> "Leia e aceite de novo para continuar no feed."
                    else -> "Poste os treinos que quiser, siga a galera e reaja aos treinos deles."
                },
                style = Type.Muted,
            )
            social.hitch?.let { HitchCard(it, Modifier.padding(top = 16.dp)) }
            if (standing.barred) return@Column
            Spacer(Modifier.height(22.dp))
            if (hidden) Button("Voltar a aparecer", { social.show(true) }, Modifier.fillMaxWidth(), enabled = !social.busy)
            else Button(if (standing.me == null) "Criar meu perfil" else "Ver as regras", { social.open(Place.Edit) }, Modifier.fillMaxWidth())
            if (standing.me == null) {
                Spacer(Modifier.height(22.dp))
                Fact(Icons.Person, "Você só aparece depois de criar o perfil", "Os treinos que já fez continuam só seus. Cada post é você que manda.")
                Divider()
                Fact(Icons.Heart, "Saúde fica de fora", "Peso, comida, dores, remédios e conversas com o treinador nunca vão para o feed.")
                Divider()
                Fact(Icons.Check, if (standing.mutual) "Só quem se segue vê" else "Quem tem perfil vê", if (standing.mutual) "Seus posts aparecem para quem você segue e segue você de volta." else "Seus posts aparecem para quem também ligou o perfil, e ninguém de fora do app.")
            }
        }
    }
}

@Composable
private fun Fact(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), Arrangement.spacedBy(16.dp)) {
        Icon(icon, Modifier.padding(top = 2.dp), FeedScene.accent, 24.dp)
        Column { Text(title, style = Type.Strong); Text(text, style = Type.Small) }
    }
}

@Composable
private fun Feed(social: Social, standing: Standing, catalog: Catalog, now: Instant, onScene: (Scene) -> Unit) {
    var following by rememberSaveable { mutableStateOf(false) }
    val key = if (following) Social.FOLLOWING else Social.ALL
    val list = rememberLazyListState()
    val stream = social.streams[key] ?: Stream()
    LaunchedEffect(key, stream.loaded) { if (!stream.loaded) social.load(key) }
    LifecycleResumeEffect(key) {
        social.freshen(key)
        onPauseOrDispose {}
    }
    val menu = rememberPostMenu(social)
    val scope = rememberCoroutineScope()
    // Tapping the one they are on goes back to the top, with whatever is new.
    val pick = { other: Boolean ->
        if (following == other) {
            social.load(key, again = true)
            scope.launch { list.animateScrollToItem(0) }
        }
        following = other
    }
    // The one that takes up the top of the screen.
    val up by remember(key) { derivedStateOf { social.streams[key]?.ids?.getOrNull(list.firstVisibleItemIndex)?.let(social.posts::get)?.scene(catalog) } }
    LaunchedEffect(up) { onScene(up ?: FeedScene) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().background(LocalGround.current).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                val titles = @Composable { modifier: Modifier ->
                    Row(modifier.selectableGroup(), Arrangement.spacedBy(16.dp)) {
                        // With only friends to see, the two would be the same.
                        if (standing.mutual) Heading("Feed", true) { pick(following) } else {
                            Heading("Todos", !following) { pick(false) }
                            Heading("Seguindo", following) { pick(true) }
                        }
                    }
                }
                val large = LocalDensity.current.fontScale > 1.3f
                Row(Modifier.column().padding(top = 6.dp, bottom = if (large) 0.dp else 8.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
                    if (large) Spacer(Modifier.weight(1f)) else titles(Modifier.weight(1f))
                    Quiet(Icons.Search, "Procurar pessoas") { social.open(Place.Search) }
                    Box {
                        Quiet(Icons.Bell, if (standing.news > 0) "Novidades, ${standing.news} novas" else "Novidades") { social.open(Place.News) }
                        if (standing.news > 0 || (standing.reports ?: 0) > 0) Spacer(Modifier.align(Alignment.TopEnd).offset((-11).dp, 11.dp).size(9.dp).background((up ?: FeedScene).accent, CircleShape))
                    }
                    Box(Modifier.pressable(label = "Ver meu perfil") { social.open(Place.Somebody(standing.me!!.id)) }.semantics { contentDescription = "Meu perfil" }.padding(4.dp)) { Face(standing.me!!.card, 40.dp) }
                }
                if (large) titles(Modifier.column().padding(bottom = 6.dp))
            }
            social.hitch?.let { HitchCard(it, Modifier.align(Alignment.CenterHorizontally).column().padding(bottom = 10.dp)) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, PaddingValues(bottom = 88.dp)) {
                posts(social, key, catalog, now, menu)
                if (stream.loaded && stream.ids.isEmpty() && stream.hitch == null) item { Quietness(social, following) }
            }
        }
        IconButton(
            Icons.Plus, "Postar um treino", { social.open(Place.Write(null)) }, Modifier.align(Alignment.BottomEnd).padding(16.dp).shadow(8.dp, CircleShape),
            size = 56.dp, color = Colors.White, iconColor = Colors.Black,
        )
    }
    menu.Sheets()
}

@Composable
private fun Heading(text: String, on: Boolean, onClick: () -> Unit) {
    Text(
        text, Modifier.pressable(role = Role.Tab, onClick = onClick).semantics { selected = on }.padding(vertical = 9.dp),
        Type.Title.copy(fontSize = 24.sp, lineHeight = 30.sp, color = if (on) Colors.White else Color.White.copy(alpha = 0.5f)),
    )
}

@Composable
private fun Quiet(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).pressable(shape = CircleShape, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Icon(icon) }
}

/** The posts of one list, which asks for more of them by itself before they are over. */
internal fun LazyListScope.posts(social: Social, key: String, catalog: Catalog, now: Instant, menu: PostMenu) {
    val stream = social.streams[key] ?: return
    items(stream.ids, key = { it }) { id ->
        val post = social.posts[id] ?: return@items
        PostView(post, catalog, now, menu.actions)
        if (id == stream.ids.getOrNull(stream.ids.size - 4) || id == stream.ids.last()) LaunchedEffect(key, stream.ids.size) { social.load(key) }
    }
    if (stream.hitch != null) item {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            HitchCard(stream.hitch)
            TextButton("Tentar de novo", { social.load(key) }, color = Colors.White)
        }
    } else if (stream.loading && stream.ids.isEmpty()) item { Text("Buscando treinos...", Modifier.padding(20.dp), Type.Muted) }
}

/** Nobody to see yet: somebody to follow is the way out of that. */
@Composable
private fun Quietness(social: Social, following: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        LivingScene(FeedScene, Actor.Dog, Modifier.fillMaxWidth().height(260.dp), sun = { 0.5f }, ceiling = 20.dp)
        Column(Modifier.column().padding(top = 8.dp)) {
            Text(if (following || social.mutual) "Ninguém por aqui ainda" else "O primeiro post pode ser seu", Modifier.semantics { heading() }, Type.Title)
            Spacer(Modifier.height(6.dp))
            Text(if (following || social.mutual) "Siga quem treina com você, e os treinos deles aparecem aqui." else "Poste um treino que já fez e chame a galera.", style = Type.Muted)
            Spacer(Modifier.height(18.dp))
            if (!following && !social.mutual) Button("Postar um treino", { social.open(Place.Write(null)) }, Modifier.fillMaxWidth())
            else Button("Procurar pessoas", { social.open(Place.Search) }, Modifier.fillMaxWidth())
        }
    }
}
