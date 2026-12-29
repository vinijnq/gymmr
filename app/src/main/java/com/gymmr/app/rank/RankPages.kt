package com.gymmr.app.rank

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.gymmr.app.athlete.AthleteStore
import com.gymmr.app.athlete.Fields
import com.gymmr.app.training.Catalog
import com.gymmr.app.training.Refused
import com.gymmr.app.training.Trainer
import kotlinx.coroutines.launch

private enum class Place { Mine, Climb, Board }

/**
 * Everything about the divisions: somebody's own, the mountain and the board.
 *
 * @param onProfile where to make the profile others see, or null in an app that has none.
 */
@Composable
fun RankPages(store: AthleteStore, trainer: Trainer, catalog: Catalog, onProfile: (() -> Unit)?, onBack: () -> Unit) {
    val rank = store.climb.rank ?: Rank(missing = ENOUGH)
    val scope = rememberCoroutineScope()
    var place by rememberSaveable { mutableStateOf(Place.Mine) }
    var among by rememberSaveable { mutableStateOf(Among.Everyone) }
    var board by remember { mutableStateOf<Board?>(null) }
    var profile by remember { mutableStateOf(true) }
    var trouble by remember { mutableStateOf(false) }
    // Goes up to ask again, for the same people.
    var turn by remember { mutableIntStateOf(0) }

    // What was seen before may be old by now.
    LaunchedEffect(Unit) { trainer.sync() }
    LaunchedEffect(among, turn, rank.shown, rank.overall) {
        trainer.board(among).fold({ board = it; trouble = false; profile = true }) { why ->
            board = null
            profile = (why as? Refused)?.why != "off"
            trouble = profile
        }
    }
    val back = { place = Place.Mine }
    when (place) {
        Place.Mine -> RankScreen(
            rank, store.profile[Fields.SexField], catalog,
            place = board?.takeIf { among == Among.Everyone }?.let { all -> all.people.find { it.me }?.let { "${it.place}º lugar entre ${all.count} ${if (all.count == 1) "pessoa" else "pessoas"}" } },
            onClimb = { place = Place.Climb }, onBoard = { place = Place.Board }, onBack = onBack,
        )
        Place.Climb -> ClimbScreen(rank, back)
        Place.Board -> BoardScreen(
            board?.people, among, gym = board?.gym == true, shown = rank.shown, ranked = rank.overall != null, profile = profile, trouble = trouble, ready = onProfile != null,
            onAmong = { among = it; board = board?.copy(people = emptyList()) },
            onShow = { shown -> if (!profile) onProfile?.invoke() else scope.launch { if (trainer.showOnBoard(shown)) turn++ else trouble = true } },
            onBack = { among = Among.Everyone; back() },
        )
    }
}

/** How many muscles make the division. The same as in `server/src/rank.ts`. */
private const val ENOUGH = 8
