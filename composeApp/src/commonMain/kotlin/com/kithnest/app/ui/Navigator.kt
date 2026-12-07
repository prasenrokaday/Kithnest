package com.kithnest.app.ui

import androidx.compose.runtime.mutableStateListOf

sealed interface Screen {
    data object People : Screen
    data object Upcoming : Screen
    data object Settings : Screen
    data class Detail(val personId: Long) : Screen
    data class Edit(val personId: Long?) : Screen
    data class Avatar3D(val personId: Long) : Screen
}

/** A tiny back stack. The Android back button calls [pop]. */
class Navigator {
    private val stack = mutableStateListOf<Screen>(Screen.People)
    val current: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun push(screen: Screen) { stack.add(screen) }
    fun pop() { if (canGoBack) stack.removeAt(stack.lastIndex) }
    fun replace(screen: Screen) { stack[stack.lastIndex] = screen }
    fun tab(screen: Screen) { stack.clear(); stack.add(screen) }
}
