package net.pekmen.one.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import net.pekmen.one.core.data.CompletedSessionItem
import net.pekmen.one.core.data.TopicPracticeHistory
import net.pekmen.one.core.designsystem.format.PekmenFormatters
import net.pekmen.one.core.model.BuiltInProfileSlug
import net.pekmen.one.core.model.SkillTargets
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.TemporalAdjusters

enum class InsightsPeriod { DAY, WEEK, MONTH }

data class InsightsPeriodSummary(
    val period: InsightsPeriod,
    val start: LocalDate,
    val end: LocalDate,
    val focusSeconds: Long,
    val breakSeconds: Long,
    val completed: Int,
    val categorySeconds: Map<BuiltInProfileSlug, Long>,
    val subjectSeconds: Map<String, Long>,
    val goalMinutes: Int,
    val calendarFocus: CalendarFocusComparison? = null,
    val skills: List<SkillPractice> = emptyList()
)

data class CalendarFocusComparison(val plannedSeconds: Long, val actualSeconds: Long)
data class SkillPractice(
    val id: String,
    val title: String,
    val focusSeconds: Long,
    val history: TopicPracticeHistory? = null,
    val periodShare: Double? = null,
    val targets: SkillTargets? = null
) {
    fun goalMinutes(period: InsightsPeriod): Int? = when (period) {
        InsightsPeriod.DAY -> targets?.dailyMinutes
        InsightsPeriod.WEEK -> targets?.weeklyMinutes
        InsightsPeriod.MONTH -> null
    }
}

internal data class SkillGoalProgress(
    val targetMinutes: Int,
    val remainingSeconds: Long,
    val displayFraction: BigDecimal
)

internal fun SkillPractice.goalProgress(period: InsightsPeriod): SkillGoalProgress? {
    val minutes = goalMinutes(period) ?: return null
    val targetSeconds = minutes * 60L
    val actualSeconds = focusSeconds.coerceAtLeast(0L)
    // Whole displayed percentages must not reach 100% before the actual duration does.
    val fraction = BigDecimal.valueOf(actualSeconds).divide(BigDecimal.valueOf(targetSeconds), 2, RoundingMode.DOWN)
    return SkillGoalProgress(minutes, (targetSeconds - actualSeconds).coerceAtLeast(0L), fraction)
}

internal fun InsightsPeriod.startOn(today: LocalDate): LocalDate = when (this) {
    InsightsPeriod.DAY -> today
    InsightsPeriod.WEEK -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    InsightsPeriod.MONTH -> today.withDayOfMonth(1)
}

internal fun periodSummary(
    period: InsightsPeriod,
    start: LocalDate,
    end: LocalDate,
    rows: List<CompletedSessionItem>,
    goalMinutes: Int,
    skills: Map<String, String> = emptyMap(),
    skillHistory: Map<String, TopicPracticeHistory> = emptyMap(),
    skillTargets: Map<String, SkillTargets> = emptyMap()
): InsightsPeriodSummary {
    val sessions = rows.filter { it.session.effectiveDayDate in start..end }
    return InsightsPeriodSummary(
        period = period,
        start = start,
        end = end,
        focusSeconds = sessions.sumOf { it.session.actualFocusSec },
        breakSeconds = sessions.sumOf { it.session.actualBreakSec },
        completed = sessions.size,
        categorySeconds = sessions.groupBy { it.profile.builtInSlug }
            .mapValues { (_, items) -> items.sumOf { it.session.actualFocusSec } },
        subjectSeconds = sessions.mapNotNull { row -> row.session.subjectId?.let { it to row.session.actualFocusSec } }
            .groupBy({ it.first }, { it.second }).mapValues { (_, durations) -> durations.sum() },
        goalMinutes = goalMinutes,
        calendarFocus = calendarComparison(sessions),
        skills = skillPractice(sessions, skills, skillHistory, skillTargets)
    )
}

internal fun skillPractice(
    rows: List<CompletedSessionItem>,
    skills: Map<String, String>,
    history: Map<String, TopicPracticeHistory> = emptyMap(),
    targets: Map<String, SkillTargets> = emptyMap()
): List<SkillPractice> {
    val totals = rows.mapNotNull { row ->
        row.session.topicId?.takeIf(skills::containsKey)?.let { it to row.session.actualFocusSec }
    }
        .groupBy({ it.first }, { it.second }).mapValues { (_, seconds) -> seconds.sum() }
    val totalTrackedSeconds = totals.values.sum().takeIf { it > 0 }
    return skills.map { (id, title) ->
        val focusSeconds = totals[id] ?: 0L
        val share = totalTrackedSeconds?.let { focusSeconds.toDouble() / it }
        SkillPractice(id, title, focusSeconds, history[id], share, targets[id])
    }
        .sortedWith(compareBy(SkillPractice::focusSeconds, SkillPractice::title, SkillPractice::id))
}

internal fun calendarComparison(rows: List<CompletedSessionItem>): CalendarFocusComparison? {
    val occurrences = rows.mapNotNull { item ->
        item.session.calendarOccurrence?.let { (it.eventId to it.beginWallMs) to item.session }
    }.groupBy({ it.first }, { it.second })
    if (occurrences.isEmpty()) return null
    val planned = occurrences.values.sumOf { sessions -> sessions.maxOf { it.plannedFocusSec ?: 0 } }
    val actual = occurrences.values.sumOf { sessions -> sessions.sumOf { it.actualFocusSec } }
    return CalendarFocusComparison(planned, actual)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InsightsPeriodCard(
    summary: InsightsPeriodSummary,
    subjectNames: Map<String, String>,
    change: (InsightsPeriod) -> Unit
) {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(stringResource(R.string.insights_period_title), style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                InsightsPeriod.entries.forEach { option ->
                    val title = when (option) {
                        InsightsPeriod.DAY -> R.string.insights_period_day
                        InsightsPeriod.WEEK -> R.string.insights_period_week
                        InsightsPeriod.MONTH -> R.string.insights_period_month
                    }
                    FilterChip(
                        selected = option == summary.period,
                        onClick = { change(option) },
                        label = { Text(stringResource(title)) }
                    )
                }
            }
            val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(LocalConfiguration.current.locales[0])
            Text(
                stringResource(R.string.insights_period_dates, summary.start.format(format), summary.end.format(format))
            )
            Text(
                stringResource(
                    R.string.insights_period_totals,
                    PekmenFormatters.formatHumanDuration(context, summary.focusSeconds),
                    PekmenFormatters.formatHumanDuration(context, summary.breakSeconds),
                    summary.completed
                )
            )
            if (summary.goalMinutes > 0) {
                Text(stringResource(R.string.insights_period_goal, summary.focusSeconds / 60L, summary.goalMinutes))
            }
            summary.calendarFocus?.let { calendar ->
                Text(stringResource(
                    R.string.insights_calendar_comparison,
                    PekmenFormatters.formatHumanDuration(context, calendar.plannedSeconds),
                    PekmenFormatters.formatHumanDuration(context, calendar.actualSeconds)
                ))
            }
            SkillPracticeRows(summary.skills, summary.period, format)
            summary.categorySeconds.entries.sortedByDescending { it.value }.forEach { (category, seconds) ->
                val name = when (category) {
                    BuiltInProfileSlug.STUDY -> R.string.insights_category_study
                    BuiltInProfileSlug.WORK -> R.string.insights_category_work
                    BuiltInProfileSlug.SLEEP -> R.string.insights_category_sleep
                    BuiltInProfileSlug.PERSONAL -> R.string.insights_category_personal
                    BuiltInProfileSlug.CUSTOM -> R.string.insights_category_custom
                }
                PeriodValue(stringResource(name), seconds)
            }
            summary.subjectSeconds.entries.sortedByDescending { it.value }.forEach { (subjectId, seconds) ->
                subjectNames[subjectId]?.let { name -> PeriodValue(name, seconds) }
            }
        }
    }
}

@Composable
private fun SkillPracticeRows(skills: List<SkillPractice>, period: InsightsPeriod, dateFormat: DateTimeFormatter) {
    if (skills.isEmpty()) return
    val context = LocalContext.current
    val percentFormat = NumberFormat.getPercentInstance(LocalConfiguration.current.locales[0])
    Text(stringResource(R.string.insights_skill_title), style = MaterialTheme.typography.titleMedium)
    skills.forEach { skill ->
        Column {
            val share = skill.periodShare
            if (share == null || skill.focusSeconds == 0L) {
                Text(stringResource(R.string.insights_skill_unpracticed, skill.title))
            } else {
                Text(stringResource(
                    R.string.insights_skill_period_share,
                    skill.title,
                    PekmenFormatters.formatHumanDuration(context, skill.focusSeconds),
                    percentFormat.format(share)
                ))
            }
            skill.history?.let { practice ->
                Text(
                    stringResource(
                        R.string.insights_skill_history,
                        PekmenFormatters.formatHumanDuration(context, practice.focusSeconds),
                        practice.lastDay.format(dateFormat)
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            SkillTargetFacts(skill, period, percentFormat)
        }
    }
}

@Composable
private fun SkillTargetFacts(skill: SkillPractice, period: InsightsPeriod, percentFormat: NumberFormat) {
    val context = LocalContext.current
    skill.goalProgress(period)?.let { progress ->
        val achieved = percentFormat.format(progress.displayFraction)
        Text(stringResource(R.string.insights_skill_goal_progress, progress.targetMinutes, achieved))
        if (progress.remainingSeconds == 0L) {
            Text(stringResource(R.string.insights_skill_goal_reached))
        } else {
            Text(stringResource(
                R.string.insights_skill_goal_remaining,
                PekmenFormatters.formatHumanDuration(context, progress.remainingSeconds)
            ))
        }
    }
    skill.targets?.selfRating?.let { rating ->
        Text(stringResource(R.string.insights_skill_self_rating, rating, SkillTargets.MAX_RATING))
    }
}

@Composable
private fun PeriodValue(label: String, seconds: Long) {
    val duration = PekmenFormatters.formatHumanDuration(LocalContext.current, seconds)
    Text(stringResource(R.string.insights_period_row, label, duration))
}
