package net.pekmen.one.core.model

enum class TopicStatus {
    TODO,
    IN_PROGRESS,
    MASTERED
}

data class SkillTargets(
    val dailyMinutes: Int? = null,
    val weeklyMinutes: Int? = null,
    val selfRating: Int? = null
) {
    init {
        require(dailyMinutes == null || dailyMinutes in 1..MAX_DAILY_MINUTES)
        require(weeklyMinutes == null || weeklyMinutes in 1..MAX_WEEKLY_MINUTES)
        require(selfRating == null || selfRating in 1..MAX_RATING)
    }

    companion object {
        const val MAX_DAILY_MINUTES = 1_440
        const val MAX_WEEKLY_MINUTES = 10_080
        const val MAX_RATING = 5

        fun fromValues(values: List<Int?>): SkillTargets {
            require(values.size == 3)
            return SkillTargets(values[0], values[1], values[2]).also { require(it != SkillTargets()) }
        }
    }

    fun toValues(): List<Int?> = listOf(dailyMinutes, weeklyMinutes, selfRating)
}

data class LearningSubject(
    val id: String,
    val ownerUserId: String? = null,
    val title: String,
    val colorHex: Long,
    val weeklyGoalMinutes: Int,
    val sortOrder: Int = 0,
    val isArchived: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val dailyGoalMinutes: Int = 0
)

data class LearningBook(
    val id: String,
    val ownerUserId: String? = null,
    val subjectId: String,
    val title: String,
    val author: String? = null,
    val totalPages: Int,
    val currentPage: Int = 0,
    val totalChapters: Int = 0,
    val completedChapters: Int = 0,
    val isCompleted: Boolean = false,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY
) {
    val pageProgressFraction: Float
        get() = if (totalPages > 0) (currentPage.toFloat() / totalPages.toFloat()).coerceIn(0f, 1f) else 0f
}

data class LearningTopic(
    val id: String,
    val ownerUserId: String? = null,
    val subjectId: String,
    val bookId: String? = null,
    val title: String,
    val status: TopicStatus = TopicStatus.TODO,
    val sortOrder: Int = 0,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
    val parentTopicId: String? = null
)

data class SubjectWeeklyProgress(
    val subject: LearningSubject,
    val netFocusSecondsThisWeek: Long,
    val completedSessionCount: Int,
    val books: List<LearningBook>,
    val topics: List<LearningTopic>,
    val netFocusSecondsToday: Long = 0
) {
    val goalProgressFraction: Float
        get() {
            val goalSec = subject.weeklyGoalMinutes * 60L
            return if (goalSec > 0) (netFocusSecondsThisWeek.toFloat() / goalSec).coerceIn(0f, 1f) else 0f
        }
}

data class SessionLearningLink(
    val subjectId: String? = null,
    val bookId: String? = null,
    val topicId: String? = null,
    val taskId: String? = null,
    val bookStartPage: Int? = null,
    val bookEndPage: Int? = null,
    val calendarFocus: CalendarFocusRequest? = null
)
