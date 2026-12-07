package dev.fieldnote.ui.researcher

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.fieldnote.ui.researcher.builder.BuilderScreen
import dev.fieldnote.ui.researcher.builder.BuilderViewModel
import dev.fieldnote.ui.researcher.dashboard.DashboardScreen
import dev.fieldnote.ui.researcher.dashboard.DashboardViewModel
import dev.fieldnote.ui.researcher.settings.SettingsScreen
import dev.fieldnote.ui.researcher.surveys.SurveysScreen
import dev.fieldnote.ui.researcher.surveys.SurveysViewModel
import dev.fieldnote.ui.researcher.team.TeamScreen
import dev.fieldnote.ui.researcher.team.TeamViewModel
import dev.fieldnote.ui.theme.Density
import dev.fieldnote.ui.theme.FieldnoteTheme

/** Top-level pages of the researcher app. */
public enum class ResearcherPage(public val title: String, internal val icon: ImageVector) {
    Surveys("Surveys", Icons.AutoMirrored.Filled.List),
    Dashboard("Dashboard", Icons.Filled.Home),
    Team("Team", Icons.Filled.Person),
    Settings("Settings", Icons.Filled.Settings),
}

/** The lead researcher's app: surveys, builder, dashboard, team and settings. */
@Composable
public fun ResearcherApp(dependencies: ResearcherDependencies, darkTheme: Boolean) {
    FieldnoteTheme(density = Density.Desk, darkTheme = darkTheme) {
        Surface(Modifier.fillMaxSize()) {
            ResearcherScreen(dependencies)
        }
    }
}

/**
 * The researcher app's content without its theme, opening on [initialPage] or, when
 * [initialSurveyId] is given, on the builder for that survey.
 */
@Composable
public fun ResearcherScreen(
    dependencies: ResearcherDependencies,
    initialPage: ResearcherPage = ResearcherPage.Surveys,
    initialSurveyId: String? = null,
) {
    var page by remember { mutableStateOf(initialPage) }
    var editing by remember { mutableStateOf(initialSurveyId) }
    var dashboardSurvey by remember { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxSize()) {
        NavigationRail(Modifier.fillMaxHeight()) {
            Text("Fieldnote", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            ResearcherPage.entries.forEach { item ->
                NavigationRailItem(
                    selected = page == item && editing == null,
                    onClick = {
                        page = item
                        editing = null
                    },
                    icon = { Icon(item.icon, contentDescription = null) },
                    label = { Text(item.title) },
                )
            }
        }
        VerticalDivider()
        val surveyId = editing
        when {
            surveyId != null -> BuilderScreen(
                viewModel(key = "builder-$surveyId") {
                    BuilderViewModel(surveyId, dependencies.store, dependencies.ai, dependencies.clock)
                },
                onBack = { editing = null },
            )
            page == ResearcherPage.Surveys -> SurveysScreen(
                viewModel { SurveysViewModel(dependencies.store, dependencies.ai, dependencies.newId) },
                onOpenBuilder = { editing = it },
                onOpenDashboard = {
                    dashboardSurvey = it
                    page = ResearcherPage.Dashboard
                },
            )
            page == ResearcherPage.Dashboard -> {
                val dashboard =
                    viewModel {
                        DashboardViewModel(
                            dashboardSurvey,
                            dependencies.store,
                            dependencies.host,
                            dependencies.clock
                        )
                    }
                LaunchedEffect(dashboardSurvey) { dashboardSurvey?.let(dashboard::selectSurvey) }
                DashboardScreen(dashboard)
            }
            page == ResearcherPage.Team -> TeamScreen(
                viewModel { TeamViewModel(dependencies.store, dependencies.service, dependencies.host) },
            )
            else -> SettingsScreen(dependencies.host, dependencies.ai)
        }
    }
}
