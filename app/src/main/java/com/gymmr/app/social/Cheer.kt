package com.gymmr.app.social

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * What can be said to a post with one tap, each drawn by us in pixels.
 *
 * @param id how the server keeps it, see `CHEERS` in `server/src/social.ts`.
 * @param drawing a square of 16, in the letters of [Paint].
 */
enum class Cheer(val id: String, val label: String, drawing: String) {
    Strong(
        "strong", "Força",
        """
        ................
        ...kkkkkk.......
        ..kysyysyk......
        ..ksyyyyyok.....
        ..kyyyykkkk.....
        ..kyyykkyyk.....
        ..kyyyokkk......
        ..kyyyok.kkkk...
        ..kyyyokksssykk.
        ..kyyyyoyyyyyyyk
        ..kyyyyyyyyyyyyk
        ..koyyyyyyyyyyyk
        ..koyyyyyyyyyook
        ...kooooooooook.
        ....kkkkkkkkkk..
        ................
        """,
    ),
    Beast(
        "beast", "Monstro",
        """
        ................
        ..kk........kk..
        .kwwk......kwwk.
        .kwwkkkkkkkkwwk.
        ..kwpppppppqwk..
        ..kpppppppppqk..
        .kppkkppppkkpqk.
        .kppwkkppkkwpqk.
        .kppwwkppkwwpqk.
        .kpppppppppppqk.
        .kpkkkkkkkkkpqk.
        .kpkwkwkkwkwkqk.
        .kppkrrrrrrkpqk.
        ..kppkkkkkkpqk..
        ...kqqqqqqqqk...
        ....kkkkkkkk....
        """,
    ),
    Respect(
        "respect", "Respeito",
        """
        ................
        ...kkkkkkkkkk...
        ..kssksskssksk..
        ..ksykyykyykyok.
        ..kyykyykyykyok.
        ..kyykyykyykyok.
        .kkkkkkkkkykyok.
        .kssyyyyyykkook.
        .kyyyyyyyyokyok.
        .kkooooooookyok.
        ..kkkkkkkkkyyok.
        ..koyyyyyyyyook.
        ...kooyyyyyook..
        ....kwwwwwwwk...
        ....kccccccck...
        ....kkkkkkkkk...
        """,
    ),
    Laugh(
        "laugh", "KKKK",
        """
        ................
        .....kkkkkk.....
        ...kkssyyyykk...
        ..kssyyyyyyyok..
        ..ksyyyyyyyyok..
        .ksykkyyyykkyok.
        .kyykykyykykyok.
        .kbyyyyyyyyyybk.
        kbbykkkkkkkkybbk
        kbbykwwwwwwkybbk
        .kkyokrrrrkoykk.
        ..kyokrrrrkook..
        ..kooyokkyoodk..
        ...kkooooodkk...
        .....kkkkkk.....
        ................
        """,
    ),
    ;

    val image by lazy {
        val rows = drawing.trimIndent().trim().lines()
        val pixels = IntArray(SIDE * SIDE) { at -> Paint[rows[at / SIDE][at % SIDE]]?.toInt() ?: 0 }
        Bitmap.createBitmap(pixels, SIDE, SIDE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    companion object {
        const val SIDE = 16
        fun of(id: String?) = entries.find { it.id == id }
    }
}

private val Paint = mapOf(
    'k' to 0xFF2A1420, 'y' to 0xFFFFC94A, 's' to 0xFFFFE08A, 'o' to 0xFFF08A34, 'd' to 0xFFB9541F, 'w' to 0xFFFFF7DF,
    'r' to 0xFFE8483F, 'p' to 0xFFA97BFF, 'q' to 0xFF6D45C9, 'b' to 0xFF6FC3FF, 'c' to 0xFF2F7FC4,
)

/** Never blurred: each of its pixels takes a whole number of the screen's. */
@Composable
fun CheerIcon(cheer: Cheer, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val side = (this.size.width / Cheer.SIDE).toInt().coerceAtLeast(1) * Cheer.SIDE
        val at = ((this.size.width - side) / 2).roundToInt()
        drawImage(cheer.image, dstOffset = IntOffset(at, at), dstSize = IntSize(side, side), filterQuality = FilterQuality.None)
    }
}
