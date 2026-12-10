package org.neteinstein.wifidoctor.feature.router.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/** Logging in to the user's own router to read what it knows. */
@Serializable
data object RouterRoute : NavKey
