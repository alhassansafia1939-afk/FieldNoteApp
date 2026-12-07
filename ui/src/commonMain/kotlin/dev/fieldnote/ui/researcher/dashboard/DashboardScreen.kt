package dev.fieldnote.ui.researcher.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fieldnote.data.hub.CollectorStats
import dev.fieldnote.data.hub.DashboardStats
import dev.fieldnote.data.hub.Distribution
import dev.fieldnote.data.hub.FlagRow
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.record.ReviewDecision
import dev.fieldnote.engine.record.Source
import dev.fieldnote.engine.session.AnswerFormatter
import dev.fieldnote.ui.components.Banner
import dev.fieldnote.ui.components.BannerTone
import dev.fieldnote.ui.components.ColumnChart
import dev.fieldnote.ui.components.EmptyState
import dev.fieldnote.ui.components.FieldCard
import dev.fieldnote.ui.components.HorizontalBarChart
import dev.fieldnote.ui.components.LoadingState
import dev.fieldnote.ui.components.PrimaryButton
import dev.fieldnote.ui.components.QuietButton
import dev.fieldnote.ui.components.SecondaryButton
import dev.fieldnote.ui.components.SectionTitle
import dev.fieldnote.ui.components.StatTile
import dev.fieldnote.ui.components.StatusChip
import dev.fieldnote.ui.components.TimeFormat
import dev.fieldnote.ui.researcher.ExportResult
import dev.fieldnote.ui.researcher.PageHeader
import dev.fieldnote.ui.researcher.builder.Picker
import dev.fieldnote.ui.theme.FieldnoteTheme
import dev.fieldnote.ui.theme.Spacing

/** Progress, flagged responses and answer distributions for one survey. */
@Composable
internal fun DashboardScreen(viewModel: DashboardViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        PageHeader("Dashboard", "Responses arrive here when phones sync or respondents submit.") {
            val surveys = state.surveys
            if (surveys.isNotEmpty()) {
                Picker(
                    "Survey",
                    surveys.firstOrNull { it.id == state.selectedId },
                    surveys,
                    { it?.title ?: "Choose" },
                    { it?.let { survey -> viewModel.selectSurvey(survey.id) } },
                )
                PrimaryButton(
                    if (state.exporting) "Exporting…" else "Export CSV",
                    viewModel::export,
                    icon = Icons.Filled.Share,
                    enabled = state.survey != null && !state.exporting,
                )
            }
        }
        val stats = state.stats
        when {
            state.loading -> LoadingState("Loading responses…")
            state.surveys.isEmpty() -> EmptyState(
                Icons.AutoMirrored.Filled.List,
                "No surveys yet",
                "Create and publish a survey first. Its responses will appear here.",
            )
            stats == null -> EmptyState(
                Icons.AutoMirrored.Filled.List,
                "Choose a survey",
                "Pick a survey above to see its responses."
            )
            else -> DashboardContent(state, stats, viewModel)
        }
    }
}

@Composable
private fun DashboardContent(state: DashboardState, stats: DashboardStats, viewModel: DashboardViewModel) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        ExportBanner(state.export, viewModel)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            ProgressTile(stats, Modifier.weight(1f))
            StatTile(stats.flaggedResponses.toString(), "responses with flags", Modifier.weight(1f))
            StatTile(stats.selfFilled.toString(), "filled in by respondents", Modifier.weight(1f))
            StatTile(stats.refused.toString(), "declined consent", Modifier.weight(1f))
        }
        if (stats.completed + stats.refused == 0) {
            EmptyState(
                Icons.Filled.Refresh,
                "No responses yet",
                "Publish the survey, pair phones on the Team page, and sync them when they are back on this Wi-Fi.",
                Modifier.fillMaxWidth().padding(vertical = Spacing.xl),
            )
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                SectionTitle("By enumerator")
                CollectorsTable(stats.collectors)
                SectionTitle("Completed per day")
                FieldCard { ColumnChart(stats.perDay.map { TimeFormat.dayLabel(it.day) to it.count }) }
            }
            Column(Modifier.weight(1.4f), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                FlagsSection(stats, state.filter, viewModel)
            }
        }
        SectionTitle("Answers")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.m)
        ) {
            stats.distributions.forEach { DistributionCard(it) }
        }
    }
}

@Composable
private fun ProgressTile(stats: DashboardStats, modifier: Modifier) {
    FieldCard(modifier) {
        val target = stats.target
        Text(
            if (target > 0) "${stats.completed} of $target" else stats.completed.toString(),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            "completed interviews",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (target > 0) {
            LinearProgressIndicator(progress = {
                (stats.completed.toFloat() / target).coerceAtMost(1f)
            }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ExportBanner(export: ExportResult?, viewModel: DashboardViewModel) {
    when (export) {
        null -> Unit
        is ExportResult.Saved -> Banner(
            "Exported ${export.files.joinToString()} to ${export.folder}",
            BannerTone.Success
        ) {
            QuietButton("Open folder", { viewModel.openFolder(export.folder) })
        }
        is ExportResult.Failed -> Banner("Export failed: ${export.message}", BannerTone.Error)
    }
}

@Composable
private fun CollectorsTable(collectors: List<CollectorStats>) {
    FieldCard {
        Row {
            listOf(
                "Collected by" to 2f,
                "Done" to 1f,
                "Refused" to 1f,
                "Flagged" to 1f,
                "Last" to 1.5f
            ).forEach { (title, weight) ->
                Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(weight))
            }
        }
        HorizontalDivider()
        collectors.forEach { collector ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(collector.collector, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(2f))
                Text(collector.completed.toString(), modifier = Modifier.weight(1f))
                Text(collector.refused.toString(), modifier = Modifier.weight(1f))
                Text(collector.flagged.toString(), modifier = Modifier.weight(1f))
                Text(
                    TimeFormat.date(collector.lastAt),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1.5f)
                )
            }
        }
    }
}

@Composable
private fun FlagsSection(stats: DashboardStats, filter: FlagFilter, viewModel: DashboardViewModel) {
    val rules = stats.flags.map { it.flag.ruleId }.distinct()
    val collectors = stats.flags.map { it.collector }.distinct()
    val visible = stats.flags.filter {
        (filter.ruleId == null || it.flag.ruleId == filter.ruleId) && (filter.collector == null || it.collector == filter.collector)
    }
    SectionTitle("Flagged responses (${visible.size})")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Picker("Rule", filter.ruleId, listOf<String?>(null) + rules, { it ?: "All" }, viewModel::filterByRule)
        Picker("Collected by", filter.collector, listOf<String?>(null) + collectors, {
            it ?: "Everyone"
        }, viewModel::filterByCollector)
    }
    if (visible.isEmpty()) {
        Text(
            if (stats.flags.isEmpty()) "No flags. Every response passed the quality checks." else "No flags match these filters.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    visible.forEach { FlagCard(it, viewModel) }
}

@Composable
private fun FlagCard(row: FlagRow, viewModel: DashboardViewModel) {
    val status = FieldnoteTheme.status
    FieldCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            val isError = row.flag.severity == Severity.Error
            StatusChip(
                if (isError) "Error" else "Warning",
                Icons.Filled.Warning,
                if (isError) MaterialTheme.colorScheme.errorContainer else status.warningContainer,
                if (isError) MaterialTheme.colorScheme.onErrorContainer else status.onWarningContainer,
            )
            Text(row.flag.ruleId, style = MaterialTheme.typography.labelLarge)
            Text(
                listOfNotNull(row.respondent.ifEmpty { null }, row.collector, TimeFormat.dateTime(row.completedAt))
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
        Text(row.flag.message, style = MaterialTheme.typography.bodyMedium)
        val fieldNote = when {
            row.flag.confirmed -> "Confirmed in the field: “${row.flag.note.orEmpty()}”"
            row.source == Source.Self -> "Self-filled: the respondent did not see this flag."
            else -> "Not confirmed in the field."
        }
        Text(fieldNote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val review = row.review
        if (review == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                SecondaryButton("Accept", {
                    viewModel.review(row.responseId, row.flag.ruleId, ReviewDecision.Accepted)
                }, icon = Icons.Filled.Check)
                SecondaryButton("Mark for follow-up", {
                    viewModel.review(row.responseId, row.flag.ruleId, ReviewDecision.FollowUp)
                }, icon = Icons.Filled.Refresh)
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s)
            ) {
                if (review.decision == ReviewDecision.Accepted) {
                    StatusChip("Accepted", Icons.Filled.CheckCircle, status.successContainer, status.onSuccessContainer)
                } else {
                    StatusChip("Follow up", Icons.Filled.Refresh, status.warningContainer, status.onWarningContainer)
                }
                val other = if (review.decision == ReviewDecision.Accepted) ReviewDecision.FollowUp else ReviewDecision.Accepted
                QuietButton("Change", { viewModel.review(row.responseId, row.flag.ruleId, other) })
            }
        }
    }
}

@Composable
private fun DistributionCard(distribution: Distribution) {
    FieldCard(Modifier.width(420.dp)) {
        Text(distribution.label, style = MaterialTheme.typography.titleSmall, maxLines = 2)
        when (distribution) {
            is Distribution.Choices -> {
                Text(
                    "${distribution.answered} answered",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalBarChart(distribution.counts)
            }
            is Distribution.Numbers -> Text(
                "${distribution.answered} answered · min ${AnswerFormatter.formatNumber(distribution.min)} · " +
                    "median ${AnswerFormatter.formatNumber(distribution.median)} · max ${AnswerFormatter.formatNumber(distribution.max)}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
