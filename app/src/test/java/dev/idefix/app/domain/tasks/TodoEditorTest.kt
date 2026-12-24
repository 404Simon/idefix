package dev.idefix.app.domain.tasks

import dev.idefix.app.domain.model.TodoConflictException
import dev.idefix.app.domain.model.TodoDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TodoEditorTest {

    private val content = """
        # TODO

        - [ ] First
          due: 2026-10-30 18:00
          Body.

        - [ ] Second
          Keep me.
    """.trimIndent() + "\n"

    @Test
    fun appendsATaskWithMetadataAndBody() {
        val outcome = TodoEditor.appendTask(
            "# TODO\n",
            TodoDraft("New", "Some details.", LocalDateTime.of(2026, 12, 24, 20, 0)),
        )

        assertEquals(
            "# TODO\n\n- [ ] New\n  due: 2026-12-24 20:00\n  Some details.\n",
            outcome,
        )
    }

    @Test
    fun updatesOnlyTheTargetedBlock() {
        val task = TodoParser.parse(content).first()

        val outcome = TodoEditor.updateTask(
            content,
            task,
            TodoDraft("Renamed", "New body.", LocalDateTime.of(2026, 11, 1, 9, 30)),
        )

        assertTrue(outcome.contains("- [ ] Renamed\n  due: 2026-11-01 09:30\n  New body."))
        assertTrue(outcome.contains("- [ ] Second\n  Keep me."))
        assertTrue(outcome.startsWith("# TODO\n"))
    }

    @Test
    fun togglingPreservesTheRestOfTheFileAndCrlf() {
        val crlf = "- [ ] First\r\n  Body.\r\n\r\n- [ ] Second\r\n"
        val task = TodoParser.parse(crlf).first()

        val outcome = TodoEditor.setCompleted(crlf, task, true)

        assertEquals("- [x] First\r\n  Body.\r\n- [ ] Second\r\n", outcome)
    }

    @Test
    fun deletesTheBlockAndItsTrailingBlankLine() {
        val task = TodoParser.parse(content).first()

        val outcome = TodoEditor.deleteTask(content, task)

        assertTrue(outcome.startsWith("# TODO\n\n- [ ] Second"))
        assertTrue(outcome.endsWith("- [ ] Second\n  Keep me.\n"))
    }

    @Test
    fun togglingKeepsExternalBodyAndDueChanges() {
        val task = TodoParser.parse(content).first()
        val externallyEdited = content
            .replace("Body.", "Edited on desktop.")
            .replace("2026-10-30 18:00", "2026-11-02 07:15")

        val outcome = TodoEditor.setCompleted(
            externallyEdited,
            task,
            true,
        )

        assertTrue(outcome.contains("- [x] First"))
        assertTrue(outcome.contains("  due: 2026-11-02 07:15"))
        assertTrue(outcome.contains("  Edited on desktop."))
    }

    @Test
    fun editingConflictsWhenTheBodyChangedExternally() {
        val task = TodoParser.parse(content).first()
        val externallyEdited = content.replace("Body.", "Edited on desktop.")

        assertThrows(TodoConflictException::class.java) {
            TodoEditor.updateTask(
            externallyEdited,
            task,
            TodoDraft("First", "New body.", null),
        )
        }
    }

    @Test
    fun normalisesMessySpacingAroundTheEditedBlock() {
        val messy = "- [ ] First\n\n\n\n- [ ] Second\n\n\n- [ ] Third\n"
        val task = TodoParser.parse(messy).first()

        val outcome = TodoEditor.setCompleted(messy, task, true)

        assertEquals("- [x] First\n- [ ] Second\n- [ ] Third\n", outcome)
    }

    @Test
    fun reportsAConflictWhenTheTaskTitleChanged() {
        val task = TodoParser.parse(content).first()
        val renamed = content.replace("First", "Renamed externally")

        assertThrows(TodoConflictException::class.java) { TodoEditor.setCompleted(renamed, task, true) }
    }

    @Test
    fun findsATaskThatMovedToAnotherLine() {
        val task = TodoParser.parse(content).last()
        val shifted = content.replace("# TODO\n", "# TODO\n\nA new intro.\n")

        assertTrue(TodoEditor.setCompleted(shifted, task, true).contains("- [x] Second"))
    }

    @Test
    fun refusesToGuessBetweenIdenticalTasksThatMoved() {
        val task = TodoParser.parse("- [ ] Same\n").first()

        assertThrows(TodoConflictException::class.java) {
            TodoEditor.setCompleted("# Intro\n- [ ] Same\n- [ ] Same\n", task, true)
        }
    }
}
