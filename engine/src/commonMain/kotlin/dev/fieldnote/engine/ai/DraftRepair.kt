package dev.fieldnote.engine.ai

import dev.fieldnote.engine.expr.ExpressionChecker
import dev.fieldnote.engine.model.Choice
import dev.fieldnote.engine.model.QualityRule
import dev.fieldnote.engine.model.Question
import dev.fieldnote.engine.model.QuestionType
import dev.fieldnote.engine.model.Section
import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.model.Survey

/**
 * Converts a model's draft into a valid [Survey], fixing what can be fixed safely and
 * recording each fix so the researcher can see what changed.
 */
internal class DraftRepair(private val surveyId: String) {
    private val repairs = mutableListOf<String>()

    fun repair(dto: DraftSurveyDto): Pair<Survey, List<String>> {
        val usedIds = mutableSetOf<String>()
        val sections = dto.sections.mapIndexedNotNull { index, section ->
            val questions = section.questions.mapNotNull { convertQuestion(it, usedIds) }
            if (questions.isEmpty()) {
                null
            } else {
                Section(
                    "section_${index + 1}",
                    section.title?.trim().orEmpty()
                        .ifEmpty { "Section ${index + 1}" },
                    questions
                )
            }
        }
        var survey = Survey(
            id = surveyId,
            title = dto.title?.trim().orEmpty().ifEmpty { "Untitled survey" },
            description = dto.description?.trim().orEmpty(),
            sections = ensureConsentFirst(sections),
        )
        survey = survey.copy(
            sections = survey.sections.map { section ->
                section.copy(questions = section.questions.map { fixExpressions(it, survey) })
            }
        )
        survey = survey.copy(qualityRules = convertRules(dto.qualityRules, survey))
        return survey to repairs.toList()
    }

    fun convertRules(dtos: List<DraftRuleDto>, survey: Survey): List<QualityRule> {
        val usedIds = survey.qualityRules.map { it.id }.toMutableSet()
        return dtos.mapNotNull { dto ->
            val condition = dto.condition?.trim().orEmpty()
            val message = dto.message?.trim().orEmpty()
            val errors = ExpressionChecker.check(condition, survey).filter { it.isError }
            when {
                condition.isEmpty() || message.isEmpty() -> {
                    repairs += "Dropped a quality rule without a condition or message"
                    null
                }
                errors.isNotEmpty() -> {
                    repairs += "Dropped rule \"$condition\": ${errors.first().message}"
                    null
                }
                else -> QualityRule(
                    id = uniqueId(sanitizeId(dto.id, "rule"), usedIds),
                    condition = condition,
                    message = message,
                    severity = if (dto.severity.equals(
                            "error",
                            ignoreCase = true
                        )
                    ) {
                        Severity.Error
                    } else {
                        Severity.Warning
                    },
                    aiGenerated = true,
                )
            }
        }
    }

    private fun convertQuestion(dto: DraftQuestionDto, usedIds: MutableSet<String>): Question? {
        val label = dto.label?.trim().orEmpty()
        if (label.isEmpty()) {
            repairs += "Dropped a question without text"
            return null
        }
        val id = uniqueId(sanitizeId(dto.id ?: label, "question"), usedIds)
        if (dto.id != null && id != dto.id) repairs += "Renamed question id '${dto.id}' to '$id'"
        var type = parseType(dto.type, id)
        val choices = if (type == QuestionType.SingleChoice || type == QuestionType.MultipleChoice) {
            convertChoices(dto.choices, id)
        } else {
            emptyList()
        }
        if ((type == QuestionType.SingleChoice || type == QuestionType.MultipleChoice) && choices.size < 2) {
            repairs += "Question '$id' had fewer than two choices and became a text question"
            type = QuestionType.ShortText
        }
        val numeric = type.isNumeric
        return Question(
            id = id,
            type = type,
            label = label,
            hint = dto.hint?.trim().orEmpty(),
            required = dto.required ?: true,
            choices = if (type.isChoice) choices else emptyList(),
            min = if (numeric) dto.min else null,
            max = if (numeric) dto.max else null,
            relevantIf = dto.relevantIf?.trim()?.takeIf { it.isNotEmpty() },
            constraint = dto.constraint?.trim()?.takeIf { it.isNotEmpty() },
            constraintMessage = dto.constraintMessage?.trim()?.takeIf { it.isNotEmpty() },
            aiGenerated = true,
        ).let { question ->
            val min = question.min
            val max = question.max
            if (min != null && max != null && min > max) {
                repairs += "Swapped the minimum and maximum of '$id'"
                question.copy(min = max, max = min)
            } else {
                question
            }
        }
    }

    private fun convertChoices(dtos: List<DraftChoiceDto>, questionId: String): List<Choice> {
        val used = mutableSetOf<String>()
        return dtos.mapNotNull { dto ->
            val label = dto.label?.trim().orEmpty().ifEmpty { dto.code?.trim().orEmpty() }
            if (label.isEmpty()) return@mapNotNull null
            val code = sanitizeId(dto.code ?: label, "choice")
            if (!used.add(code)) {
                repairs += "Removed the duplicate choice '$code' of '$questionId'"
                null
            } else {
                Choice(code, label)
            }
        }
    }

    private fun fixExpressions(question: Question, survey: Survey): Question {
        val relevantIf = question.relevantIf?.takeIf { valid(it, survey, question.id, "show-if", allowSelf = false) }
        val constraint = question.constraint?.takeIf { valid(it, survey, question.id, "constraint", allowSelf = true) }
        return question.copy(
            relevantIf = relevantIf,
            constraint = constraint,
            constraintMessage = if (constraint == null) null else question.constraintMessage,
        )
    }

    private fun valid(source: String, survey: Survey, questionId: String, kind: String, allowSelf: Boolean): Boolean {
        val error = ExpressionChecker.check(source, survey, allowSelf).firstOrNull { it.isError } ?: return true
        repairs += "Removed the $kind of '$questionId' (\"$source\"): ${error.message}"
        return false
    }

    private fun ensureConsentFirst(sections: List<Section>): List<Section> {
        val withoutConsent = sections.map { section ->
            section.copy(questions = section.questions.filter { it.type != QuestionType.Consent })
        }.filter { it.questions.isNotEmpty() }
        val modelConsent = sections.flatMap { it.questions }.firstOrNull { it.type == QuestionType.Consent }
        if (modelConsent == null) repairs += "Added a consent question at the start"
        val consent = (
            modelConsent ?: Question(
                id = "consent",
                type = QuestionType.Consent,
                label = "Consent to take part",
                hint = "Read aloud: Taking part is voluntary and your answers are kept confidential. " +
                    "Do you agree to take part?",
                aiGenerated = true,
            )
            ).copy(required = true)
        return listOf(Section("consent_section", "Consent", listOf(consent))) + withoutConsent
    }

    private fun parseType(raw: String?, id: String): QuestionType {
        val normalized = raw?.lowercase()?.replace('-', '_')?.replace(' ', '_').orEmpty()
        val type = typeAliases[normalized]
        if (type == null) repairs += "Question '$id' had an unknown type '${raw.orEmpty()}' and became a text question"
        return type ?: QuestionType.ShortText
    }

    private fun uniqueId(base: String, used: MutableSet<String>): String {
        var candidate = base
        var counter = 2
        while (!used.add(candidate)) candidate = "${base}_${counter++}"
        return candidate
    }

    companion object {
        private const val MAX_ID_LENGTH = 40

        private val typeAliases: Map<String, QuestionType> = mapOf(
            "single_choice" to QuestionType.SingleChoice,
            "select_one" to QuestionType.SingleChoice,
            "single" to QuestionType.SingleChoice,
            "radio" to QuestionType.SingleChoice,
            "multiple_choice" to QuestionType.MultipleChoice,
            "select_multiple" to QuestionType.MultipleChoice,
            "multiple" to QuestionType.MultipleChoice,
            "checkbox" to QuestionType.MultipleChoice,
            "integer" to QuestionType.Integer,
            "int" to QuestionType.Integer,
            "number" to QuestionType.Integer,
            "decimal" to QuestionType.Decimal,
            "float" to QuestionType.Decimal,
            "short_text" to QuestionType.ShortText,
            "text" to QuestionType.ShortText,
            "long_text" to QuestionType.LongText,
            "paragraph" to QuestionType.LongText,
            "date" to QuestionType.Date,
            "yes_no" to QuestionType.YesNo,
            "boolean" to QuestionType.YesNo,
            "consent" to QuestionType.Consent,
        )

        /** Turns any text into a valid id: lower snake case starting with a letter. */
        fun sanitizeId(raw: String?, fallback: String): String {
            val snake = raw.orEmpty().trim().lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(MAX_ID_LENGTH)
                .trimEnd('_')
            return when {
                snake.isEmpty() -> fallback
                snake.first().isLetter() -> snake
                else -> "${fallback}_$snake"
            }
        }
    }
}
