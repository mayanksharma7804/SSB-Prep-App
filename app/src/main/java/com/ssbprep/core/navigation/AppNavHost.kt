package com.ssbprep.core.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ssbprep.core.model.TestType
import com.ssbprep.feature.common.ComingSoonScreen
import com.ssbprep.feature.gallery.DesignGalleryScreen
import com.ssbprep.feature.home.HomeScreen
import com.ssbprep.feature.learn.LearnScreen
import com.ssbprep.feature.learn.LearnSearchScreen
import com.ssbprep.feature.learn.OlqAssessmentScreen
import com.ssbprep.feature.learn.SectionScreen
import com.ssbprep.feature.learn.TopicScreen
import com.ssbprep.feature.practice.DossierSetupScreen
import com.ssbprep.feature.practice.HistoryScreen
import com.ssbprep.feature.practice.PracticeScreen
import com.ssbprep.feature.practice.ReviewScreen
import com.ssbprep.feature.practice.SetListScreen
import com.ssbprep.feature.practice.UnlockScreen
import com.ssbprep.feature.profile.PhysicalsScreen
import com.ssbprep.feature.profile.ProfileScreen
import com.ssbprep.feature.session.SessionScreen
import com.ssbprep.feature.services.AssessorPanelScreen
import com.ssbprep.feature.services.BookServiceScreen
import com.ssbprep.feature.services.MyServicesScreen
import com.ssbprep.feature.services.ServiceRequestScreen
import com.ssbprep.core.model.Service

@Composable
fun AppNavHost(navController: NavHostController = rememberNavController()) {
    val backStack by navController.currentBackStackEntryAsState()
    val destination = backStack?.destination
    val showBottomBar = TopLevel.entries.any { tab -> destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true }

    fun openTest(t: TestType) {
        if (t == TestType.SDT) navController.navigate(SessionRoute(t.code, 1)) else navController.navigate(SetListRoute(t.code))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                        TopLevel.entries.forEach { tab ->
                            val selected = destination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navController.navigateToTab(tab) },
                                icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(bottom = padding.calculateBottomPadding()),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    onAvatar = { navController.navigateToTab(TopLevel.Profile) },
                    onStartTest = { t, set -> navController.navigate(SessionRoute(t.code, set)) },
                    onOpenTest = ::openTest,
                    onFullDossier = { navController.navigate(DossierSetupRoute) },
                    onMockInterview = { navController.navigate(BookServiceRoute(Service.MockInterview.code)) },
                    onDossierReview = { navController.navigate(BookServiceRoute(Service.DossierAnalysis.code)) },
                )
            }
            composable<PracticeRoute> {
                PracticeScreen(
                    onOpenTest = ::openTest,
                    onFullDossier = { navController.navigate(DossierSetupRoute) },
                    onUnlock = { navController.navigate(UnlockRoute(it)) },
                    onHistory = { navController.navigate(HistoryRoute) },
                )
            }
            composable<LearnRoute> {
                LearnScreen(
                    onOpen = { navController.navigate(LearnSectionRoute(it)) },
                    onSearch = { navController.navigate(LearnSearchRoute) },
                )
            }
            composable<LearnSectionRoute> { entry ->
                val r = entry.toRoute<LearnSectionRoute>()
                SectionScreen(
                    sectionId = r.sectionId,
                    onBack = { navController.popBackStack() },
                    onTopic = { navController.navigate(LearnTopicRoute(r.sectionId, it)) },
                    onPractice = ::openTest,
                    onOlqAssessment = { navController.navigate(OlqAssessmentRoute) },
                )
            }
            composable<LearnTopicRoute> { entry ->
                val r = entry.toRoute<LearnTopicRoute>()
                TopicScreen(r.sectionId, r.topicId, onBack = { navController.popBackStack() }, onPractice = ::openTest, onOlqAssessment = { navController.navigate(OlqAssessmentRoute) })
            }
            composable<OlqAssessmentRoute> { OlqAssessmentScreen(onBack = { navController.popBackStack() }) }
            composable<LearnSearchRoute> {
                LearnSearchScreen(onBack = { navController.popBackStack() }, onOpen = { s, t -> navController.navigate(LearnTopicRoute(s, t)) })
            }
            composable<ProfileRoute> {
                ProfileScreen(
                    onOpenGallery = { navController.navigate(DesignGalleryRoute) },
                    onComingSoon = { navController.navigate(ComingSoonRoute(it)) },
                    onMyServices = { navController.navigate(MyServicesRoute) },
                    onPhysicals = { navController.navigate(PhysicalsRoute) },
                    onAssessorPanel = { navController.navigate(AssessorPanelRoute) },
                )
            }

            composable<SetListRoute> { entry ->
                val test = TestType.from(entry.toRoute<SetListRoute>().test)
                SetListScreen(
                    test = test,
                    onBack = { navController.popBackStack() },
                    onStart = { set -> navController.navigate(SessionRoute(test.code, set)) },
                    onUnlock = { set -> navController.navigate(UnlockRoute(set)) },
                )
            }
            composable<DossierSetupRoute> {
                DossierSetupScreen(
                    onBack = { navController.popBackStack() },
                    onStart = { set, gender -> navController.navigate(SessionRoute(null, set, gender.name)) { popUpTo<DossierSetupRoute> { inclusive = true } } },
                    onUnlock = { navController.navigate(UnlockRoute(it)) },
                )
            }
            composable<SessionRoute> {
                SessionScreen(
                    onExit = { navController.popBackStack() },
                    onReview = { ids -> navController.navigate(ReviewRoute(ids.joinToString(","))) { popUpTo<SessionRoute> { inclusive = true } } },
                    onUnlock = { set -> navController.navigate(UnlockRoute(set)) { popUpTo<SessionRoute> { inclusive = true } } },
                )
            }
            composable<UnlockRoute> { entry ->
                UnlockScreen(
                    set = entry.toRoute<UnlockRoute>().set,
                    onBack = { navController.popBackStack() },
                    onStartPractice = { navController.navigateToTab(TopLevel.Practice) },
                )
            }
            composable<HistoryRoute> {
                HistoryScreen(onBack = { navController.popBackStack() }, onOpen = { ids -> navController.navigate(ReviewRoute(ids.joinToString(","))) })
            }
            composable<ReviewRoute> { ReviewScreen(onBack = { navController.popBackStack() }) }

            composable<BookServiceRoute> {
                BookServiceScreen(
                    onBack = { navController.popBackStack() },
                    // After payment, replace the booking form with the request page.
                    onOpenRequest = { service, id ->
                        navController.navigate(ServiceRequestRoute(service.code, id)) { popUpTo<BookServiceRoute> { inclusive = true } }
                    },
                )
            }
            composable<ServiceRequestRoute> {
                ServiceRequestScreen(
                    onBack = { navController.popBackStack() },
                    onBookAgain = { service -> navController.navigate(BookServiceRoute(service.code)) { popUpTo<ServiceRequestRoute> { inclusive = true } } },
                )
            }
            composable<MyServicesRoute> {
                MyServicesScreen(
                    onBack = { navController.popBackStack() },
                    onOpen = { r -> navController.navigate(ServiceRequestRoute(r.service.code, r.id)) },
                    onBook = { service -> navController.navigate(BookServiceRoute(service.code)) },
                )
            }
            composable<PhysicalsRoute> { PhysicalsScreen(onBack = { navController.popBackStack() }) }
            composable<AssessorPanelRoute> { AssessorPanelScreen(onBack = { navController.popBackStack() }) }
            composable<DesignGalleryRoute> { DesignGalleryScreen(onBack = { navController.popBackStack() }) }
            composable<ComingSoonRoute> { entry -> ComingSoonScreen(entry.toRoute<ComingSoonRoute>().title, onBack = { navController.popBackStack() }) }
        }
    }
}

fun NavHostController.navigateToTab(tab: TopLevel) {
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
