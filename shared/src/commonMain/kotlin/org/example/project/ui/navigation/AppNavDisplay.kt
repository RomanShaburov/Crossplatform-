package org.example.project.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import org.jetbrains.compose.resources.stringResource
import wikidataentities.shared.generated.resources.Res
import wikidataentities.shared.generated.resources.detail_select_entity

private const val TRANSITION_MS = 300
private val TwoPaneMinWidth = 840.dp

@Composable
internal fun AppNavDisplay(
    navigator: Navigator,
    repository: WikidataRepository,
    favorites: Favorites,
    modifier: Modifier = Modifier,
) {
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    val catalogueScroll = rememberLazyListState()
    val favoritesScroll = rememberLazyListState()
    val list = viewModel { EntityListViewModel(repository, onOpenEntity = navigator::openEntity) }
    val listPane: @Composable (Modifier) -> Unit = { paneModifier ->
        val state by list.state.collectAsStateWithLifecycle()
        EntityListScreen(
            state = state,
            onIntent = list::onIntent,
            favorites = favorites.cards,
            favoritesOnly = favoritesOnly,
            onToggleFavorites = { favoritesOnly = !favoritesOnly },
            scroll = if (favoritesOnly) favoritesScroll else catalogueScroll,
            modifier = paneModifier,
        )
    }

    BoxWithConstraints(modifier) {
        val twoPane = maxWidth >= TwoPaneMinWidth
        Row(Modifier.fillMaxSize()) {
            if (twoPane) {
                listPane(Modifier.width(360.dp).fillMaxHeight())
                VerticalDivider()
            }
            NavDisplay(
                backStack = navigator.backStack,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onBack = navigator::back,
                transitionSpec = { slide(forward = true) },
                popTransitionSpec = { slide(forward = false) },
                predictivePopTransitionSpec = { slide(forward = false) },
                entryProvider = entryProvider {
                    entry<AppRoute.EntityList> {
                        if (twoPane) {
                            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    stringResource(Res.string.detail_select_entity),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            listPane(Modifier.fillMaxSize())
                        }
                    }
                    entry<AppRoute.EntityDetails> { route ->
                        DetailPane(route.entityId, navigator, repository, favorites)
                    }
                },
            )
        }
    }
}

@Composable
private fun DetailPane(
    id: String,
    navigator: Navigator,
    repository: WikidataRepository,
    favorites: Favorites,
) {
    val details = viewModel(key = "details-$id") {
        EntityDetailViewModel(id, repository, onOpenEntity = navigator::openEntity)
    }
    val state by details.state.collectAsStateWithLifecycle()
    val saved = favorites.cards.any { it.id == id }
    val offline = remember(id, state, saved) {
        if (saved && state == EntityDetailState.Error(LoadFailure.NETWORK)) {
            favorites.detail(id)?.let { EntityDetailState.Content(it) }
        } else {
            null
        }
    }
    EntityDetailScreen(
        state = offline ?: state,
        onIntent = details::onIntent,
        favorite = saved,
        onToggleFavorite = favorites::toggle,
        modifier = Modifier.fillMaxSize(),
    )
}

private fun slide(forward: Boolean): ContentTransform {
    val sign = if (forward) 1 else -1
    val enter = slideInHorizontally(tween(TRANSITION_MS)) { width -> sign * width } + fadeIn(tween(TRANSITION_MS))
    val exit = slideOutHorizontally(tween(TRANSITION_MS)) { width -> -sign * width } + fadeOut(tween(TRANSITION_MS))
    return enter togetherWith exit
}
