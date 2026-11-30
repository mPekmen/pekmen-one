package net.pekmen.one.core.model

/** Canonical set measurements. Added load is in grams and excludes body mass. */
data class WorkoutSet(
    val repetitions: Int? = null,
    val holdSeconds: Int? = null,
    val addedLoadGrams: Int = 0,
    val rpeTenths: Int? = null,
    val repsInReserve: Int? = null
) {
    init {
        require((repetitions == null) != (holdSeconds == null))
        require(repetitions == null || repetitions in 1..10_000)
        require(holdSeconds == null || holdSeconds in 1..86_400)
        require(addedLoadGrams in 0..2_000_000)
        require(rpeTenths == null || rpeTenths in 10..100)
        require(repsInReserve == null || repsInReserve in 0..10)
    }

    val addedLoadVolumeGramReps: Long? get() = repetitions?.toLong()?.times(addedLoadGrams)
    val addedLoadExposureGramSeconds: Long? get() = holdSeconds?.toLong()?.times(addedLoadGrams)
}
