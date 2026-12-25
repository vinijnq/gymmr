package com.gymmr.app.onboarding

import com.gymmr.app.ui.Scene
import kotlinx.serialization.Serializable

/** How far somebody got. The names are stored. */
@Serializable
enum class Stage(val scene: Scene) {
    Goal(Scene.Sunset),
    You(Scene.Sunset),
    Measures(Scene.Dusk),
    Week(Scene.Dusk),
    Notice(Scene.Night),
    Chat(Scene.Night),
    Summary(Scene.Valley),
    Gym(Scene.Sunset),
    Done(Scene.Sunset),
}
