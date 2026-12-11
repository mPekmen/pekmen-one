package net.pekmen.one.core.model

data class PersonalSetup(
    val name: String = "",
    val username: String = "",
    val purpose: String = "",
    val categories: Set<String> = emptySet(),
    val dailyGoalMinutes: Int = 30,
    val weeklyGoalMinutes: Int = 150,
    val profileId: String = BuiltInProfiles.STUDY_ID,
    val firstLesson: String = "",
    val firstLessonId: String? = null,
    val step: Int = 0,
    val completed: Boolean = false
) {
    fun hasValidIdentity(): Boolean =
        name.trim().length in 1..80 && username.trim().matches(usernamePattern)

    fun hasValidDailyGoal(): Boolean = dailyGoalMinutes in 1..MAX_DAILY_MINUTES

    fun hasValidWeeklyGoal(): Boolean =
        weeklyGoalMinutes in 1..MAX_WEEKLY_MINUTES && weeklyGoalMinutes >= dailyGoalMinutes

    fun hasValidGoals(): Boolean = hasValidDailyGoal() && hasValidWeeklyGoal()

    companion object {
        const val MAX_DAILY_MINUTES = 1_440
        const val MAX_WEEKLY_MINUTES = 10_080
        private val usernamePattern = Regex("[a-zA-Z0-9_]{3,24}")
    }
}
