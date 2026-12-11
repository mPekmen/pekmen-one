package net.pekmen.one.feature.insights

import net.pekmen.one.core.data.CompletedSessionItem
import net.pekmen.one.core.data.TopicPracticeHistory
import net.pekmen.one.core.model.BuiltInProfileSlug
import net.pekmen.one.core.model.BuiltInProfiles
import net.pekmen.one.core.model.CalendarOccurrence
import net.pekmen.one.core.model.FocusPhase
import net.pekmen.one.core.model.FocusSession
import net.pekmen.one.core.model.FocusSessionMode
import net.pekmen.one.core.model.FocusSessionStatus
import net.pekmen.one.core.model.SkillTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate

class InsightsPeriodsTest {
    @Test
    fun skillDistributionUsesOnlyTrackedTopicsAndShowsUnpracticedSkillsFirst() {
        val fixture = row(LocalDate.of(2026, 11, 27))
        val practiced = fixture.copy(session = fixture.session.copy(topicId = "reading"))
        val writing = fixture.copy(session = fixture.session.copy(topicId = "writing", actualFocusSec = 200L))
        val untracked = fixture.copy(session = fixture.session.copy(topicId = "other"))
        val stats = skillPractice(
            listOf(untracked, practiced, writing),
            mapOf("reading" to "Reading", "writing" to "Writing", "speaking" to "Speaking")
        )
        assertEquals(listOf(
            SkillPractice("speaking", "Speaking", 0L, periodShare = 0.0),
            SkillPractice("writing", "Writing", 200L, periodShare = 0.25),
            SkillPractice("reading", "Reading", 600L, periodShare = 0.75)
        ), stats)
    }

    @Test
    fun skillHistoryRemainsVisibleWhenTheSelectedPeriodHasNoPractice() {
        val date = LocalDate.of(2026, 11, 27)
        val history = TopicPracticeHistory(900L, date.minusDays(3L))
        val summary = periodSummary(
            InsightsPeriod.DAY, date, date, emptyList(), goalMinutes = 0,
            skills = mapOf("reading" to "Reading"), skillHistory = mapOf("reading" to history)
        )
        assertEquals(listOf(SkillPractice("reading", "Reading", 0L, history)), summary.skills)
    }

    @Test
    fun skillGoalsUseTheSelectedPeriodWithoutInferringProficiency() {
        val date = LocalDate.of(2026, 11, 27)
        val first = row(date).let { it.copy(session = it.session.copy(topicId = "reading")) }
        val earlier = row(date.minusDays(2L)).let { it.copy(session = it.session.copy(topicId = "reading")) }
        val targets = SkillTargets(dailyMinutes = 25, weeklyMinutes = 90, selfRating = 2)
        val summaries = InsightsPeriod.entries.associateWith { period ->
            periodSummary(
                period, period.startOn(date), date, listOf(first, earlier), goalMinutes = 0,
                skills = mapOf("reading" to "Reading"), skillTargets = mapOf("reading" to targets)
            ).skills.single()
        }
        assertEquals(600L, summaries.getValue(InsightsPeriod.DAY).focusSeconds)
        assertEquals(1200L, summaries.getValue(InsightsPeriod.WEEK).focusSeconds)
        assertEquals(25, summaries.getValue(InsightsPeriod.DAY).goalMinutes(InsightsPeriod.DAY))
        assertEquals(90, summaries.getValue(InsightsPeriod.WEEK).goalMinutes(InsightsPeriod.WEEK))
        assertNull(summaries.getValue(InsightsPeriod.MONTH).goalMinutes(InsightsPeriod.MONTH))
        assertTrue(summaries.values.all { it.targets?.selfRating == 2 })
    }

    @Test
    fun skillGoalProgressDoesNotRoundUpToCompletion() {
        val skill = SkillPractice("reading", "Reading", 0L, targets = SkillTargets(1, 120, 3))
        assertEquals(SkillGoalProgress(1, 60L, BigDecimal("0.00")), skill.goalProgress(InsightsPeriod.DAY))
        assertEquals(
            SkillGoalProgress(120, 1L, BigDecimal("0.99")),
            skill.copy(focusSeconds = 7199L).goalProgress(InsightsPeriod.WEEK)
        )
        assertEquals(
            SkillGoalProgress(120, 0L, BigDecimal("1.00")),
            skill.copy(focusSeconds = 7200L).goalProgress(InsightsPeriod.WEEK)
        )
        assertEquals(
            SkillGoalProgress(1, 0L, BigDecimal("1.50")),
            skill.copy(focusSeconds = 90L).goalProgress(InsightsPeriod.DAY)
        )
        assertNull(skill.goalProgress(InsightsPeriod.MONTH))
        assertNull(skill.copy(targets = SkillTargets(selfRating = 3)).goalProgress(InsightsPeriod.DAY))
    }

    @Test
    fun recurringOccurrencesCountTheirPlanOnceAndAllCompletedFocus() {
        val fixture = row(LocalDate.of(2026, 11, 27))
        val first = CalendarOccurrence(12, 100, "Synthetic recurring event")
        val second = first.copy(beginWallMs = 200)
        val results = calendarComparison(listOf(
            fixture.copy(session = fixture.session.copy(calendarOccurrence = first, plannedFocusSec = 900)),
            fixture.copy(session = fixture.session.copy(calendarOccurrence = first, plannedFocusSec = 600)),
            fixture.copy(session = fixture.session.copy(calendarOccurrence = second, plannedFocusSec = 900)),
            fixture
        ))
        assertEquals(CalendarFocusComparison(1_800, 1_800), results)
    }

    @Test
    fun localPeriodBoundariesOnlyCountSessionsInTheSelectedDates() {
        val today = LocalDate.of(2026, 11, 19)
        val rows = listOf(row(today.minusDays(21)), row(today.minusDays(14)), row(today.minusDays(3)), row(today))
        val periods = InsightsPeriod.entries.associateWith { period ->
            periodSummary(period, period.startOn(today), today, rows, goalMinutes = 30)
        }
        val day = periods.getValue(InsightsPeriod.DAY)
        val week = periods.getValue(InsightsPeriod.WEEK)
        val month = periods.getValue(InsightsPeriod.MONTH)

        assertEquals(today, day.start)
        assertEquals(LocalDate.of(2026, 11, 16), week.start)
        assertEquals(LocalDate.of(2026, 11, 1), month.start)
        assertEquals(1, day.completed)
        assertEquals(2, week.completed)
        assertEquals(3, month.completed)
        assertEquals(1_800L, month.focusSeconds)
        assertEquals(180L, month.breakSeconds)
        assertEquals(1_800L, month.categorySeconds[BuiltInProfileSlug.STUDY])
        assertEquals(1_800L, month.subjectSeconds["subject"])
    }

    private fun row(date: LocalDate): CompletedSessionItem {
        val profile = BuiltInProfiles.defaults().first { it.builtInSlug == BuiltInProfileSlug.STUDY }
        val session = FocusSession(
            id = date.toString(),
            profileId = profile.id,
            subjectId = "subject",
            sessionMode = FocusSessionMode.POMODORO,
            status = FocusSessionStatus.COMPLETED,
            currentPhase = FocusPhase.FOCUS,
            completedFocusCycles = 1,
            startedAtWallMs = 0,
            effectiveDayDate = date,
            actualFocusSec = 600,
            actualBreakSec = 60,
            pauseCount = 0
        )
        return CompletedSessionItem(session, profile)
    }
}
