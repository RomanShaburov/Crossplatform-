package org.example.project.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import org.example.project.domain.repository.WikidataRepository
import org.example.project.domain.repository.LoadFailure
import org.example.project.ui.detail.EntityDetailScreen
import org.example.project.ui.detail.EntityDetailState
import org.example.project.ui.detail.EntityDetailViewModel
import org.example.project.ui.list.EntityListScreen
import org.example.project.ui.list.EntityListViewModel
import org.example.project.ui.model.Favorites

private const val TRANSITION_MS = 300

@Composable
internal fun AppNavDisplay(
    navigator: Navigator,
    repository: WikidataRepository,
    favorites: Favorites,
    modifier: Modifier = Modifier,
) {
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    NavDisplay(
        backStack = navigator.backStack,
        modifier = modifier,
        onBack = navigator::back,
        transitionSpec = { slide(forward = true) },
        popTransitionSpec = { slide(forward = false) },
        predictivePopTransitionSpec = { slide(forward = false) },
        entryProvider = entryProvider {
            entry<AppRoute.EntityList> {
                val viewModel = viewModel {
                    EntityListViewModel(repository, onOpenEntity = navigator::openEntity)
                }
                val state by viewModel.state.collectAsStateWithLifecycle()
                EntityListScreen(
                    state = state,
                    onIntent = viewModel::onIntent,
                    favorites = favorites.cards,
                    favoritesOnly = favoritesOnly,
                    onToggleFavorites = { favoritesOnly = !favoritesOnly },
                )
            }
            entry<AppRoute.EntityDetails> { route ->
                val viewModel = viewModel(key = "details-${route.entityId}") {
                    EntityDetailViewModel(route.entityId, repository, onOpenEntity = navigator::openEntity)
                }
                val state by viewModel.state.collectAsStateWithLifecycle()
                val saved = favorites.cards.any { it.id == route.entityId }
                val offline = remember(state, saved) {
                    if (saved && state == EntityDetailState.Error(LoadFailure.NETWORK)) {
                        favorites.detail(route.entityId)?.let { EntityDetailState.Content(it) }
                    } else {
                        null
                    }
                }
                EntityDetailScreen(
                    state = offline ?: state,
                    onIntent = viewModel::onIntent,
                    favorite = saved,
                    onToggleFavorite = favorites::toggle,
                )
            }
        },
    )
}

private fun slide(forward: Boolean): ContentTransform {
    val sign = if (forward) 1 else -1
    val enter = slideInHorizontally(tween(TRANSITION_MS)) { width -> sign * width } + fadeIn(tween(TRANSITION_MS))
    val exit = slideOutHorizontally(tween(TRANSITION_MS)) { width -> -sign * width } + fadeOut(tween(TRANSITION_MS))
    return enter togetherWith exit
}
