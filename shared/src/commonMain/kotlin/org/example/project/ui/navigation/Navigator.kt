package org.example.project.ui.navigation

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel

class Navigator : ViewModel() {
    val backStack = mutableStateListOf<AppRoute>(AppRoute.EntityList)

    val canGoBack: Boolean get() = backStack.size > 1
    internal var onPush: ((List<String>) -> Unit)? = null
    internal var onBrowserBack: ((List<String>) -> Boolean)? = null

    fun openEntity(id: String) {
        val route = AppRoute.EntityDetails(id)
        if (backStack.last() == route) return
        backStack.add(route)
        onPush?.invoke(detailTrail())
    }

    fun back() {
        if (!canGoBack) return
        if (onBrowserBack?.invoke(detailTrail().dropLast(1)) == true) return
        backStack.removeAt(backStack.lastIndex)
    }

    internal fun restoreTrail(ids: List<String>) {
        if (ids == detailTrail()) return
        backStack.clear()
        backStack.add(AppRoute.EntityList)
        backStack.addAll(ids.map { AppRoute.EntityDetails(it) })
    }

    private fun detailTrail() = backStack.filterIsInstance<AppRoute.EntityDetails>().map { it.entityId }
}
