package org.neteinstein.wifidoctor.navigation

import androidx.navigation3.runtime.NavKey

/**
 * Navigation rules on top of a single Navigation 3 back stack:
 *  - the start destination (Dashboard) always stays at the bottom, so Back from any tab returns to it;
 *  - switching tabs replaces everything above the start destination;
 *  - detail screens are pushed on top of the current tab.
 */
class AppNavigator(val backStack: MutableList<NavKey>) {
    init {
        if (backStack.isEmpty()) backStack.add(TopLevelDestination.START.route)
    }

    /** The tab that owns the screen currently displayed. */
    val currentTopLevel: TopLevelDestination
        get() = backStack.asReversed().firstNotNullOfOrNull(TopLevelDestination::fromRoute) ?: TopLevelDestination.START

    fun navigateTo(destination: TopLevelDestination) {
        if (backStack.lastOrNull() == destination.route) return
        val start = TopLevelDestination.START.route
        backStack.retainAll { it == start }
        if (backStack.isEmpty()) backStack.add(start)
        if (destination.route != start) backStack.add(destination.route)
    }

    fun navigate(route: NavKey) {
        backStack.add(route)
    }

    /** @return `false` when already at the root, letting the system handle Back (e.g. exit the app). */
    fun goBack(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }
}
