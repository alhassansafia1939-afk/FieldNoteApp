package dev.fieldnote.engine.design

import dev.fieldnote.engine.model.Choice
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Survey

/**
 * Pure editing operations used by the survey builder. Each returns a new survey, so the builder
 * keeps unidirectional data flow and every operation is unit-tested.
 */
public object SurveyEdits {
    /** Adds a question of [type] at the end of [sectionId], with a unique id. */
    public fun addQuestion(survey: Survey, sectionId: String, type: QuestionType): Pair<Survey, String> {
        val id = uniqueId(survey.questions.map { it.id }, "question")
        val question = Question(
            id = id,
            type = type,
            label = "New question",
            choices = if (type == QuestionType.SingleChoice || type == QuestionType.MultipleChoice) {
                listOf(Choice("option_1", "Option 1"), Choice("option_2", "Option 2"))
            } else {
                emptyList()
            },
        )
        return mapSection(survey, sectionId) { it.copy(questions = it.questions + question) } to id
    }

    /** Replaces the question [id] with [transform]'s result and clears its AI label, since a person edited it. */
    public fun updateQuestion(survey: Survey, id: String, transform: (Question) -> Question): Survey =
        mapQuestions(survey) { if (it.id == id) transform(it).copy(aiGenerated = false) else it }

    /**
     * Renames a question and every reference to it in expressions, the respondent id setting and
     * message placeholders, so renaming never breaks skip logic or rules.
     */
    public fun renameQuestion(survey: Survey, oldId: String, newId: String): Survey {
        if (oldId == newId || survey.question(newId) != null) return survey
        val reference = Regex("""(?<![A-Za-z0-9_"'])${Regex.escape(oldId)}(?![A-Za-z0-9_])""")
        val placeholder = "{$oldId}"
        fun rewrite(expression: String?) = expression?.replace(reference, newId)
        val renamed = mapQuestions(survey) { question ->
            question.copy(
                id = if (question.id == oldId) newId else question.id,
                relevantIf = rewrite(question.relevantIf),
                constraint = rewrite(question.constraint),
                aiGenerated = if (question.id == oldId) false else question.aiGenerated,
            )
        }
        return renamed.copy(
            sections = renamed.sections.map { it.copy(relevantIf = rewrite(it.relevantIf)) },
            qualityRules = renamed.qualityRules.map { rule ->
                rule.copy(
                    condition = rewrite(rule.condition).orEmpty(),
                    message = rule.message.replace(placeholder, "{$newId}")
                )
            },
            settings = if (renamed.settings.respondentIdQuestion == oldId) {
                renamed.settings.copy(respondentIdQuestion = newId)
            } else {
                renamed.settings
            },
        )
    }

    /** Removes a question. */
    public fun removeQuestion(survey: Survey, id: String): Survey = survey.copy(
        sections = survey.sections.map { section ->
            section.copy(
                questions = section.questions.filterNot { it.id == id }
            )
        },
        settings = if (survey.settings.respondentIdQuestion == id) {
            survey.settings.copy(
                respondentIdQuestion = null
            )
        } else {
            survey.settings
        },
    )

    /** Moves a question up ([delta] < 0) or down, crossing into the neighbouring section at the edges. */
    public fun moveQuestion(survey: Survey, id: String, delta: Int): Survey {
        val sectionIndex = survey.sections.indexOfFirst { section -> section.questions.any { it.id == id } }
        if (sectionIndex < 0 || delta == 0) return survey
        val section = survey.sections[sectionIndex]
        val index = section.questions.indexOfFirst { it.id == id }
        val target = index + delta
        val sections = survey.sections.toMutableList()
        when {
            target in section.questions.indices -> {
                val questions = section.questions.toMutableList()
                questions.add(target, questions.removeAt(index))
                sections[sectionIndex] = section.copy(questions = questions)
            }
            target < 0 && sectionIndex > 0 -> {
                val question = section.questions[index]
                sections[sectionIndex] = section.copy(questions = section.questions - question)
                val previous = sections[sectionIndex - 1]
                sections[sectionIndex - 1] = previous.copy(questions = previous.questions + question)
            }
            target >= section.questions.size && sectionIndex < sections.lastIndex -> {
                val question = section.questions[index]
                sections[sectionIndex] = section.copy(questions = section.questions - question)
                val next = sections[sectionIndex + 1]
                sections[sectionIndex + 1] = next.copy(questions = listOf(question) + next.questions)
            }
            else -> return survey
        }
        return survey.copy(sections = sections)
    }

    /** Adds an empty section at the end. */
    public fun addSection(survey: Survey): Pair<Survey, String> {
        val id = uniqueId(survey.sections.map { it.id }, "section")
        return survey.copy(sections = survey.sections + Section(id, "New section")) to id
    }

    /** Renames a section. */
    public fun renameSection(survey: Survey, id: String, title: String): Survey = mapSection(survey, id) {
        it.copy(title = title)
    }

    /** Sets a section's skip condition. */
    public fun setSectionRelevance(survey: Survey, id: String, relevantIf: String?): Survey =
        mapSection(survey, id) { it.copy(relevantIf = relevantIf?.takeIf { condition -> condition.isNotBlank() }) }

    /** Removes a section and its questions. */
    public fun removeSection(survey: Survey, id: String): Survey {
        val removed = survey.sections.firstOrNull { it.id == id }?.questions?.map { it.id }.orEmpty()
        return removed.fold(survey) { current, questionId -> removeQuestion(current, questionId) }
            .let { it.copy(sections = it.sections.filterNot { section -> section.id == id }) }
    }

    /** Adds a quality rule with a unique id. */
    public fun addRule(survey: Survey): Pair<Survey, String> {
        val id = uniqueId(survey.qualityRules.map { it.id }, "rule")
        val rule = QualityRule(id, condition = "", message = "Please check these answers")
        return survey.copy(qualityRules = survey.qualityRules + rule) to id
    }

    /** Replaces the rule [id] and clears its AI label. */
    public fun updateRule(survey: Survey, id: String, transform: (QualityRule) -> QualityRule): Survey =
        survey.copy(
            qualityRules = survey.qualityRules.map { if (it.id == id) transform(it).copy(aiGenerated = false) else it }
        )

    /** Removes the rule [id]. */
    public fun removeRule(
        survey: Survey,
        id: String
    ): Survey = survey.copy(
        qualityRules = survey.qualityRules.filterNot {
            it.id == id
        }
    )

    /** Adds rules (for example AI suggestions), renaming ids that clash with existing rules. */
    public fun addRules(survey: Survey, rules: List<QualityRule>): Survey {
        val ids = survey.qualityRules.map { it.id }.toMutableList()
        val added = rules.map { rule ->
            val id = if (rule.id in ids) uniqueId(ids, rule.id) else rule.id
            ids += id
            rule.copy(id = id)
        }
        return survey.copy(qualityRules = survey.qualityRules + added)
    }

    /** Clears every AI label, when the researcher accepts the whole draft. */
    public fun acceptAll(survey: Survey): Survey = mapQuestions(survey) { it.copy(aiGenerated = false) }
        .let { it.copy(qualityRules = it.qualityRules.map { rule -> rule.copy(aiGenerated = false) }) }

    /** Returns `base_N` with the smallest N not in [existing]. */
    public fun uniqueId(existing: Collection<String>, base: String): String {
        var counter = existing.size + 1
        while ("${base}_$counter" in existing) counter++
        return "${base}_$counter"
    }

    private fun mapSection(survey: Survey, id: String, transform: (Section) -> Section): Survey =
        survey.copy(sections = survey.sections.map { if (it.id == id) transform(it) else it })

    private fun mapQuestions(survey: Survey, transform: (Question) -> Question): Survey =
        survey.copy(
            sections = survey.sections.map { section -> section.copy(questions = section.questions.map(transform)) }
        )
}
