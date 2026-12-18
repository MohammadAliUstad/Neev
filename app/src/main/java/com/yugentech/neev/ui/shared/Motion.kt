package com.yugentech.neev.ui.shared

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalScreenScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** Text that travels to the matching text on the next screen, as a name does from a list to its page. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedText(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    return with(shared) { this@sharedText.sharedBounds(rememberSharedContentState(key), screen) }
}

/** [sharedText] for a page's title, joining in once the title has loaded and has a size to travel to. */
@Composable
fun sharedTitle(title: String?, key: String): Modifier =
    if (title.isNullOrEmpty()) Modifier else Modifier.sharedText(key)

/** Slides forward when the value goes up and back when it goes down. */
@Composable
fun <T : Comparable<T>> Sliding(value: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState > initialState) 1 else -1
            (slideInHorizontally { it / 6 * direction } + fadeIn())
                .togetherWith(slideOutHorizontally { -it / 6 * direction } + fadeOut())
                .using(SizeTransform(clip = false))
        },
        label = "sliding"
    ) { content(it) }
}
