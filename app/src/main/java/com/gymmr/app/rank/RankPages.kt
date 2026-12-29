package com.gymmr.app.rank

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.social.LocalPictures
import com.gymmr.app.social.Pictures
import com.gymmr.app.social.Social
import com.gymmr.app.social.Place as Page
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Refused
import com.gymmr.app.training.Trainer
import kotlinx.coroutines.launch

private enum class Place { Mine, Climb, Board }

private val Social?.seen: Seen get() {
    val standing = this?.standing ?: return Seen.Unknown
    return when {
        standing.barred -> Seen.Barred
        standing.me == null -> Seen.Missing
        !standing.me.shown -> Seen.Hidden
        else -> Seen.On
    }
}

/**
 * Everything about the divisions: somebody's own, the mountain and the board. The board shows people the way the feed
 * does, so it goes by the same profile, and without one it leads to where one is made.
 */
@Composable
fun RankPages(store: AthleteStore, trainer: Trainer, social: Social?, catalog: Catalog, onBack: () -> Unit) {
    val rank = store.climb.rank ?: Rank(missing = ENOUGH)
    val scope = rememberCoroutineScope()
    var place by rememberSaveable { mutableStateOf(Place.Mine) }
    var among by rememberSaveable { mutableStateOf(Among.Everyone) }
    // They asked to be on the board, and have been to make the profile that it takes.
    var joining by rememberSaveable { mutableStateOf(false) }
    var board by remember { mutableStateOf<Board?>(null) }
    var trouble by remember { mutableStateOf<String?>(null) }
    val seen = social.seen

    fun show(shown: Boolean) = scope.launch {
        trouble = if (trainer.showOnBoard(shown)) null else "Não consegui mudar isso agora. Verifique a internet e tente de novo."
    }

    // What was seen before may be old by now.
    LaunchedEffect(Unit) {
        trainer.sync()
        if (social?.standing == null) social?.check()
    }
    LaunchedEffect(seen) {
        if (joining && seen == Seen.On) show(true)
        // It holds for that one visit, not for a profile made some other day.
        joining = false
    }
    LaunchedEffect(among, seen, rank.shown, rank.overall) {
        trainer.board(among).fold({ board = it; trouble = null }) { why ->
            board = null
            // Without a profile there is an invitation in its place.
            if ((why as? Refused)?.why != "off") trouble = "Não consegui buscar o placar. Verifique a internet e tente de novo."
        }
    }
    CompositionLocalProvider(LocalPictures provides (social?.pictures ?: remember { Pictures(null) })) {
        when (place) {
            Place.Mine -> RankScreen(
                rank, store.profile[Fields.SexField], catalog,
                place = board?.takeIf { among == Among.Everyone }?.let { all -> all.people.find { it.me }?.let { "${it.place}º lugar entre ${all.count} ${if (all.count == 1) "pessoa" else "pessoas"}" } },
                onClimb = { place = Place.Climb }, onBoard = { place = Place.Board }, onBack = onBack,
            )
            Place.Climb -> ClimbScreen(rank) { place = Place.Mine }
            Place.Board -> BoardScreen(
                board?.people, among, gym = board?.gym == true, shown = rank.shown, ranked = rank.overall != null, seen = seen, trouble = trouble ?: social?.hitch,
                onAmong = { among = it },
                onShow = { shown ->
                    if (seen == Seen.On) show(shown)
                    else {
                        joining = true
                        if (seen == Seen.Hidden) social?.show(true) else social?.visit(Page.Edit)
                    }
                },
                onPerson = { social?.visit(Page.Somebody(it.id)) },
                onBack = { among = Among.Everyone; place = Place.Mine },
            )
        }
    }
}

/** How many muscles make the division. The same as in `server/src/rank.ts`. */
private const val ENOUGH = 8
