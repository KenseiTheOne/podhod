package dev.podhod.app.data

import dev.podhod.app.domain.Exercise
import dev.podhod.app.domain.Program
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExporterTest {

    private val zone = ZoneId.of("Europe/Moscow")
    private val now = LocalDate.of(2026, 12, 4).atTime(12, 0).atZone(zone).toInstant()
    private val clock = Clock.fixed(now, zone)

    /** The seed plus an archived exercise and an archived program, which the export must keep. */
    private fun repository(): InMemoryWorkoutRepository {
        val seed = SeedData.prototype(LocalDate.now(clock), zone)
        return InMemoryWorkoutRepository(
            seed.copy(
                exercises = seed.exercises + Exercise("old-ex", "Старое упражнение", archived = true),
                programs = seed.programs + Program("old-program", "Старая программа", archived = true, workouts = emptyList()),
            ),
            clock,
        )
    }

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `export has the documented shape and every record`() = runTest {
        val repo = repository()
        val out = ByteArrayOutputStream()
        Exporter(repo, clock).write(out)
        val root = parse(out.toString(Charsets.UTF_8))

        assertEquals(setOf("schemaVersion", "exportedAt", "exercises", "programs", "settings", "sessions"), root.keys)
        assertEquals(1, root.getValue("schemaVersion").jsonPrimitive.int)
        assertEquals(Instant.parse(root.getValue("exportedAt").jsonPrimitive.content), now)

        val exercises = root.getValue("exercises").jsonArray
        val programs = root.getValue("programs").jsonArray
        val sessions = root.getValue("sessions").jsonArray
        assertEquals(13, exercises.size)
        assertEquals(2, programs.size)
        assertEquals(repo.sessionsOfProgram(SeedData.PROGRAM_ID).first().size, sessions.size)
        assertEquals(14, sessions.size)
        assertTrue(exercises.any { it.jsonObject.getValue("archived").jsonPrimitive.boolean })
        assertTrue(programs.any { it.jsonObject.getValue("archived").jsonPrimitive.boolean })

        val settings = root.getValue("settings").jsonObject
        assertEquals(SeedData.PROGRAM_ID, settings.getValue("activeProgramId").jsonPrimitive.content)
        assertEquals(2.5, settings.getValue("weightStepKg").jsonPrimitive.double, 0.0)
    }

    @Test
    fun `sessions keep dates, letters and sets`() = runTest {
        val root = parse(Exporter.encode(repository().exportSnapshot(), now))
        val sessions = root.getValue("sessions").jsonArray.map { it.jsonObject }

        // Oldest first: the seed starts with C on Nov 2 and ends with A on Dec 2.
        assertEquals("2026-11-02", sessions.first().getValue("date").jsonPrimitive.content)
        assertEquals("2026-12-02", sessions.last().getValue("date").jsonPrimitive.content)
        assertEquals("A", sessions.last().getValue("workoutLetter").jsonPrimitive.content)
        assertEquals("done", sessions.last().getValue("status").jsonPrimitive.content)

        val bench = sessions.last().getValue("entries").jsonArray.first().jsonObject
        assertEquals("Жим лёжа", bench.getValue("exerciseName").jsonPrimitive.content)
        val firstSet = bench.getValue("sets").jsonArray.first().jsonObject
        assertEquals(80.0, firstSet.getValue("kg").jsonPrimitive.double, 0.0)
        assertEquals(8, firstSet.getValue("reps").jsonPrimitive.int)
        assertTrue(firstSet.getValue("done").jsonPrimitive.boolean)
    }

    @Test
    fun `export is pretty printed`() = runTest {
        val text = Exporter.encode(repository().exportSnapshot(), now)
        assertTrue(text.lines().size > 100)
        assertTrue(text.contains("\n    \"schemaVersion\": 1"))
    }

    @Test
    fun `default file name carries the date`() {
        assertEquals("podhod-export-2026-12-04.json", Exporter.defaultFileName(LocalDate.of(2026, 12, 4)))
    }
}
