package com.gymmr.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val SheetShape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

/** One thing over whatever is on the screen, closed by tapping the dark around it. */
@Composable
fun Sheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onClose)
    BoxWithConstraints(Modifier.fillMaxSize().imePadding(), Alignment.BottomCenter) {
        val tallest = maxHeight * 0.86f
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickableQuietly(onClose))
        Column(
            Modifier.fillMaxWidth().heightIn(max = tallest).clip(SheetShape).background(LocalGround.current).background(Colors.Card)
                .clickableQuietly {}.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(vertical = Space.Section),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.column()) {
                Text(title, Modifier.semantics { heading() }, Type.Title)
                Spacer(Modifier.height(20.dp))
                content()
            }
        }
    }
}
