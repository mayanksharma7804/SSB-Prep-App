package com.ssbprep.core.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

// Type-safe destinations. Top-level tabs:
@Serializable data object HomeRoute
@Serializable data object PracticeRoute
@Serializable data object LearnRoute
@Serializable data object ProfileRoute

// Secondary destinations:
@Serializable data object DesignGalleryRoute

enum class TopLevel(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
) {
    Home(HomeRoute, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    Practice(PracticeRoute, "Practice", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    Learn(LearnRoute, "Learn", Icons.Rounded.MenuBook, Icons.Outlined.MenuBook),
    Profile(ProfileRoute, "Profile", Icons.Rounded.Person, Icons.Outlined.Person),
}
