package org.example.project.ui.navigation

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel

class Navigator : ViewModel() {
    val backStack = mutableStateListOf<AppRoute>(AppRoute.EntityList)

    val canGoBack: Boolean get() = backStack.size > 1

    fun openEntity(id: String) {
        val route = AppRoute.EntityDetails(id)
        if (backStack.last() != route) backStack.add(route)
    }

    fun back() {
        if (canGoBack) backStack.removeAt(backStack.lastIndex)
    }
}
