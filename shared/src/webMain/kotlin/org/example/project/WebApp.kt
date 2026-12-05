package org.example.project

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import org.example.project.ui.navigation.Navigator

private external object window {
    fun readWikidataTrail(): String
    fun pushWikidataTrail(trail: String)
    fun backWikidataTrail(fallback: String): Boolean
    fun listenWikidataTrail(listener: (String) -> Unit)
    fun stopWikidataTrailListener()
}

private val entityId = Regex("Q[1-9][0-9]*")

@Composable
fun WebApp() {
    val navigator = viewModel {
        Navigator().apply { restoreTrail(parseTrail(window.readWikidataTrail())) }
    }
    DisposableEffect(navigator) {
        navigator.onPush = { window.pushWikidataTrail(it.joinToString("/")) }
        navigator.onBrowserBack = { window.backWikidataTrail(it.joinToString("/")) }
        window.listenWikidataTrail { navigator.restoreTrail(parseTrail(it)) }
        onDispose {
            navigator.onPush = null
            navigator.onBrowserBack = null
            window.stopWikidataTrailListener()
        }
    }
    App(navigator)
}

private fun parseTrail(trail: String): List<String> =
    trail.split('/').filter(entityId::matches)
