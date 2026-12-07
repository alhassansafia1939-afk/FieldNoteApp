package dev.fieldnote.engine.expr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EvaluatorTest {
    private val values = mapOf(
        "age" to Value.Number(15.0),
        "marital" to Value.Text("married_20y"),
        "phones" to Value.ListOf(listOf(Value.Text("basic"), Value.Text("smart"))),
        "visit" to Value.Text("2026-12-04"),
        "zero" to Value.Number(0.0),
    )
    private val context = object : EvaluationContext {
        override fun valueOf(name: String): Value = values[name] ?: Value.Missing
        override fun selfValue(): Value = Value.Number(7.0)
    }

    private fun eval(source: String): Value =
        Evaluator.evaluate(requireNotNull(Expression.parse(source).getOrNull()) { "parse $source" }, context)

    private fun isTrue(source: String) = eval(source).isTrue()

    @Test
    fun comparesNumbers() {
        assertTrue(isTrue("age < 18"))
        assertTrue(isTrue("age >= 15 && age <= 15"))
        assertFalse(isTrue("age > 15"))
        assertTrue(isTrue("age != 16"))
    }

    @Test
    fun comparesText() {
        assertTrue(isTrue("marital == \"married_20y\""))
        assertTrue(isTrue("marital != 'never'"))
        assertTrue(isTrue("visit >= \"2026-01-01\""))
    }

    @Test
    fun theContradictionRuleFires() {
        assertTrue(isTrue("age < 18 && marital == \"married_20y\""))
    }

    @Test
    fun logicShortCircuitsAndNegates() {
        assertTrue(isTrue("true || missing > 1"))
        assertFalse(isTrue("false && true"))
        assertTrue(isTrue("!(age > 20)"))
        assertTrue(isTrue("!!true"))
    }

    @Test
    fun missingValuesNeverSatisfyComparisons() {
        assertFalse(isTrue("unknown < 5"))
        assertFalse(isTrue("unknown >= 5"))
        assertFalse(isTrue("unknown == \"x\""))
        assertTrue(isTrue("unknown != \"x\""))
        assertFalse(isTrue("unknown"))
        assertTrue(isTrue("!unknown"))
    }

    @Test
    fun mismatchedTypesAreNotEqualAndNotOrdered() {
        assertFalse(isTrue("age == \"15\""))
        assertFalse(isTrue("marital < 3"))
    }

    @Test
    fun inChecksMembership() {
        assertTrue(isTrue("marital in [\"never\", \"married_20y\"]"))
        assertFalse(isTrue("marital in [\"never\"]"))
        assertTrue(isTrue("age in [14, 15]"))
        assertTrue(isTrue("phones in [\"smart\"]"))
        assertFalse(isTrue("unknown in [\"a\"]"))
        assertFalse(isTrue("marital in []"))
    }

    @Test
    fun functionsWork() {
        assertEquals(Value.Number(2.0), eval("count_selected(phones)"))
        assertEquals(Value.Number(1.0), eval("count_selected(marital)"))
        assertEquals(Value.Number(0.0), eval("count_selected(unknown)"))
        assertTrue(isTrue("is_answered(age)"))
        assertFalse(isTrue("is_answered(unknown)"))
        assertTrue(isTrue("selected(phones, \"smart\")"))
        assertFalse(isTrue("selected(phones, \"tablet\")"))
        assertTrue(isTrue("selected(marital, \"married_20y\")"))
    }

    @Test
    fun unknownFunctionsAndWrongArityYieldMissing() {
        assertEquals(Value.Missing, eval("nope(age)"))
        assertEquals(Value.Missing, eval("is_answered(age, age)"))
    }

    @Test
    fun arithmeticComputes() {
        assertEquals(Value.Number(35.0), eval("age * 2 + 5"))
        assertEquals(Value.Number(-15.0), eval("-age"))
        assertEquals(Value.Number(7.5), eval("age / 2"))
        assertTrue(isTrue("age - 5 == 10"))
    }

    @Test
    fun divisionByZeroAndMissingArithmeticYieldMissing() {
        assertEquals(Value.Missing, eval("age / zero"))
        assertEquals(Value.Missing, eval("age + unknown"))
        assertEquals(Value.Missing, eval("-marital"))
        assertEquals(Value.Missing, eval("marital + 1"))
    }

    @Test
    fun selfRefersToTheValidatedAnswer() {
        assertTrue(isTrue(". < 10"))
        assertTrue(isTrue(". * 2 == 14"))
    }

    @Test
    fun listsCompareAsSets() {
        assertTrue(isTrue("phones == [\"smart\", \"basic\"]"))
        assertFalse(isTrue("phones == [\"smart\"]"))
    }
}
