package dev.fieldnote.engine.expr

import dev.fieldnote.engine.Fixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExpressionCheckerTest {
    private fun check(source: String, allowSelf: Boolean = false) =
        ExpressionChecker.check(source, Fixtures.survey, allowSelf)

    @Test
    fun acceptsAValidRule() {
        assertTrue(check("age < 30 && marital == \"married_20y\"").isEmpty())
    }

    @Test
    fun reportsSyntaxErrorsWithPosition() {
        val issue = check("age <").single()
        assertTrue(issue.isError)
        assertEquals(5, issue.position)
    }

    @Test
    fun reportsUnknownQuestionIds() {
        val issue = check("agee > 3").single()
        assertEquals("There is no question with the id 'agee'", issue.message)
        assertEquals(0, issue.position)
        assertTrue(issue.isError)
    }

    @Test
    fun warnsAboutUnknownChoiceCodes() {
        val issue = check("marital == \"maried\"").single()
        assertTrue(!issue.isError)
        assertEquals(11, issue.position)
        assertTrue(issue.message.startsWith("'maried' is not a choice of marital"))
    }

    @Test
    fun warnsAboutUnknownCodesInListsAndSelected() {
        assertEquals(1, check("marital in [\"never\", \"x\"]").size)
        assertEquals(1, check("selected(phone_types, \"tablet\")").size)
        assertTrue(check("owns_phone == \"yes\"").isEmpty())
    }

    @Test
    fun rejectsSelfOutsideConstraints() {
        assertEquals(1, check(". > 3").size)
        assertTrue(check(". > 3", allowSelf = true).isEmpty())
    }

    @Test
    fun rejectsUnknownFunctionsAndWrongArity() {
        assertTrue(check("length(age) > 3").single().message.startsWith("Unknown function 'length'"))
        assertEquals("selected takes 2 arguments", check("selected(age)").single().message)
        assertEquals("is_answered takes 1 argument", check("is_answered(age, marital)").single().message)
    }

    @Test
    fun requiresAQuestionAsFunctionSubject() {
        assertEquals(
            "count_selected needs a question id as its first argument",
            check("count_selected(3) > 1").single().message
        )
    }
}
