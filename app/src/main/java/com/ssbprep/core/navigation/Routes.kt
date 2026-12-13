package com.ssbprep.core.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

// Top-level tabs
@Serializable data object HomeRoute
@Serializable data object PracticeRoute
@Serializable data object LearnRoute
@Serializable data object ProfileRoute

// Practice
@Serializable data class SetListRoute(val test: String)
@Serializable data object DossierSetupRoute
/** [test] null = full dossier (TAT → WAT → SRT → SDT). */
@Serializable data class SessionRoute(val test: String?, val set: Int, val gender: String? = null)
@Serializable data class UnlockRoute(val set: Int)
@Serializable data class ReviewRoute(val attemptIds: String)
@Serializable data object HistoryRoute

// Learn
@Serializable data class LearnSectionRoute(val sectionId: String)
@Serializable data class LearnTopicRoute(val sectionId: String, val topicId: String)
@Serializable data object LearnSearchRoute
@Serializable data object OlqAssessmentRoute

// Services (₹599 mock interview, ₹199 dossier analysis) — [service] is Service.code
@Serializable data class BookServiceRoute(val service: String)
@Serializable data class ServiceRequestRoute(val service: String, val id: String)
@Serializable data object MyServicesRoute
@Serializable data object AssessorPanelRoute

// Profile
@Serializable data object PhysicalsRoute
@Serializable data object LegalRoute

// Other
@Serializable data object DesignGalleryRoute
@Serializable data class ComingSoonRoute(val title: String)

enum class TopLevel(
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val icon: ImageVector,
) {
    Home(HomeRoute, "Home", Icons.Rounded.Home, Icons.Outlined.Home),
    Practice(PracticeRoute, "Practice", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    Learn(LearnRoute, "Learn", Icons.AutoMirrored.Rounded.MenuBook, Icons.AutoMirrored.Outlined.MenuBook),
    Profile(ProfileRoute, "Profile", Icons.Rounded.Person, Icons.Outlined.Person),
}
