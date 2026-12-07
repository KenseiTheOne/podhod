package dev.podhod.app.domain

/** Builds the initial sets of an exercise when a session starts. */
object Prefill {

    /**
     * Returns [WorkoutItem.sets] sets, none of them done. Weight and reps come from [last], the exercise's entry
     * in its latest finished session (from any program): set `i` copies set `i` of last time, and when last time
     * had fewer sets its final set is repeated. Without history every set is `0 kg × item.reps`.
     */
    fun build(item: WorkoutItem, last: Entry?): List<SetEntry> {
        val previous = last?.sets.orEmpty()
        return List(item.sets.coerceAtLeast(0)) { index ->
            val source = previous.getOrNull(index) ?: previous.lastOrNull()
            if (source == null) {
                SetEntry(kg = 0.0, reps = item.reps, done = false)
            } else {
                SetEntry(kg = source.kg, reps = source.reps, done = false)
            }
        }
    }
}
