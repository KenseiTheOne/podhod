package dev.podhod.app.domain

/** Picks the next workout of a program's A → B → C rotation from the session history. */
object NextWorkout {

    /**
     * The workout that follows the latest finished session of [program] (latest by `date`, then by `startedAt`).
     * Sessions of other programs and sessions still in progress are ignored. With no such session, or when its
     * workout has since been removed from the program, the first workout is suggested.
     *
     * @return `null` only when the program has no workouts.
     */
    fun suggest(program: Program, sessions: List<Session>): Workout? {
        val last = sessions
            .filter { it.programId == program.id && it.status == SessionStatus.DONE }
            .maxWithOrNull(compareBy<Session>({ it.date }, { it.startedAt }))
        return if (last == null) program.workouts.firstOrNull() else nextAfter(program, last.workoutId)
    }

    /**
     * The workout that comes after [workoutId] in the rotation, wrapping from the last back to the first.
     * Used for the "queue continues with …" hint after a manual pick. An unknown id yields the first workout.
     *
     * @return `null` only when the program has no workouts.
     */
    fun nextAfter(program: Program, workoutId: String): Workout? {
        val workouts = program.workouts
        if (workouts.isEmpty()) return null
        val index = workouts.indexOfFirst { it.id == workoutId }
        return if (index < 0) workouts.first() else workouts[(index + 1) % workouts.size]
    }
}
