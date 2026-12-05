package org.example.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.example.project.data.CachedWikidataRepository
import org.example.project.data.NetworkWikidataRepository
import org.example.project.data.network.WikidataApi
import org.example.project.data.network.BuildKonfig
import org.example.project.data.network.createHttpClient
import org.example.project.data.storage.rememberStringStore
import androidx.compose.runtime.DisposableEffect
import org.example.project.domain.repository.WikidataRepository
import org.example.project.ui.components.AppScaffold
import org.example.project.ui.locale.AppLanguage
import org.example.project.ui.locale.ProvideAppLocale
import org.example.project.ui.model.Favorites
import org.example.project.ui.navigation.AppNavDisplay
import org.example.project.ui.navigation.AppRoute
import org.example.project.ui.navigation.Navigator
import org.example.project.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import wikidataentities.shared.generated.resources.*

@Composable
fun App() {
    val store = rememberStringStore()
    var darkTheme by remember(store) { mutableStateOf(store.read("theme") == "dark") }
    var language by remember(store) {
        val tag = store.read("language")
        mutableStateOf(AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.RU)
    }
    val favorites = remember(store) { Favorites(store) }

    val client = remember { createHttpClient() }
    DisposableEffect(client) { onDispose { client.close() } }
    val repository: WikidataRepository = remember(client, store) {
        CachedWikidataRepository(NetworkWikidataRepository(WikidataApi(client, BuildKonfig.API_URL)), store)
    }
    val navigator = remember { Navigator() }

    AppTheme(darkTheme = darkTheme) {
        ProvideAppLocale(language) {
            val title = when (navigator.backStack.last()) {
                AppRoute.EntityList -> stringResource(Res.string.list_title)
                is AppRoute.EntityDetails -> stringResource(Res.string.details_title)
            }
            AppScaffold(
                title = title,
                onBack = navigator::back.takeIf { navigator.canGoBack },
                darkTheme = darkTheme,
                onToggleTheme = {
                    darkTheme = !darkTheme
                    store.write("theme", if (darkTheme) "dark" else "light")
                },
                onToggleLanguage = {
                    language = language.next()
                    store.write("language", language.tag)
                },
            ) { modifier ->
                AppNavDisplay(
                    navigator = navigator,
                    repository = repository,
                    favorites = favorites,
                    modifier = modifier,
                )
            }
        }
    }
}
