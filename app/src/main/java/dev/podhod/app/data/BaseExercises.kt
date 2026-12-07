package dev.podhod.app.data

import java.util.Locale

/**
 * The base exercise directory every account gets once, on its first sign-in (see
 * [WorkoutRepository.ensureBaseExercises]). The ids are stable, so two devices seeding the same account at once
 * write the same documents instead of duplicates.
 */
object BaseExercises {

    data class Base(val id: String, val name: String)

    val all: List<Base> = listOf(
        // Chest
        Base("base-bench-press", "Жим лёжа"),
        Base("base-incline-bench-press", "Жим лёжа на наклонной скамье"),
        Base("base-dumbbell-press", "Жим гантелей лёжа"),
        Base("base-incline-dumbbell-press", "Жим гантелей на наклонной скамье"),
        Base("base-dumbbell-fly", "Разведение гантелей лёжа"),
        Base("base-dips", "Отжимания на брусьях"),
        Base("base-push-ups", "Отжимания"),
        // Back
        Base("base-deadlift", "Становая тяга"),
        Base("base-pull-ups", "Подтягивания"),
        Base("base-barbell-row", "Тяга штанги в наклоне"),
        Base("base-dumbbell-row", "Тяга гантели в наклоне"),
        Base("base-lat-pulldown", "Тяга верхнего блока"),
        Base("base-seated-cable-row", "Тяга горизонтального блока"),
        Base("base-back-extension", "Гиперэкстензия"),
        // Legs
        Base("base-back-squat", "Приседания со штангой"),
        Base("base-front-squat", "Фронтальные приседания"),
        Base("base-leg-press", "Жим ногами"),
        Base("base-romanian-deadlift", "Румынская тяга"),
        Base("base-dumbbell-lunge", "Выпады с гантелями"),
        Base("base-bulgarian-split-squat", "Болгарские сплит-приседания"),
        Base("base-leg-curl", "Сгибание ног в тренажёре"),
        Base("base-leg-extension", "Разгибание ног в тренажёре"),
        Base("base-standing-calf-raise", "Подъём на носки стоя"),
        // Shoulders
        Base("base-overhead-press", "Жим штанги стоя"),
        Base("base-seated-dumbbell-press", "Жим гантелей сидя"),
        Base("base-lateral-raise", "Махи гантелями в стороны"),
        Base("base-rear-delt-raise", "Махи гантелями в наклоне"),
        Base("base-face-pull", "Тяга каната к лицу"),
        // Arms
        Base("base-barbell-curl", "Подъём штанги на бицепс"),
        Base("base-hammer-curl", "Молотковые сгибания"),
        Base("base-french-press", "Французский жим"),
        Base("base-triceps-pushdown", "Разгибание рук на блоке"),
        // Abs
        Base("base-crunches", "Скручивания"),
        Base("base-hanging-leg-raise", "Подъём ног в висе"),
        Base("base-ab-wheel", "Ролик для пресса"),
    )

    /**
     * The base exercises to add to a directory that already holds [existingIds] and [existingNames]: an id already
     * present (archived ones included) is never rewritten, and a name the user already has is not duplicated.
     * Names match ignoring case, surrounding spaces and ё/е.
     */
    fun missing(existingIds: Collection<String>, existingNames: Collection<String>): List<Base> {
        val ids = existingIds.toSet()
        val names = existingNames.mapTo(HashSet(), ::nameKey)
        return all.filter { it.id !in ids && nameKey(it.name) !in names }
    }

    private fun nameKey(name: String): String = name.trim().lowercase(Locale.ROOT).replace('ё', 'е')
}
