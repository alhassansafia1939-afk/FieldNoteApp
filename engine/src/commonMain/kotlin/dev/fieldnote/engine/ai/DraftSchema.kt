package dev.fieldnote.engine.ai

import kotlinx.serialization.Serializable

/*
 * The JSON shape the model is asked to produce. Every field is optional and loosely typed
 * so that slightly-off output can be repaired instead of rejected outright.
 */

@Serializable
internal data class DraftSurveyDto(
    val title: String? = null,
    val description: String? = null,
    val sections: List<DraftSectionDto> = emptyList(),
    val qualityRules: List<DraftRuleDto> = emptyList(),
)

@Serializable
internal data class DraftSectionDto(
    val title: String? = null,
    val questions: List<DraftQuestionDto> = emptyList(),
)

@Serializable
internal data class DraftQuestionDto(
    val id: String? = null,
    val type: String? = null,
    val label: String? = null,
    val hint: String? = null,
    val required: Boolean? = null,
    val choices: List<DraftChoiceDto> = emptyList(),
    val min: Double? = null,
    val max: Double? = null,
    val relevantIf: String? = null,
    val constraint: String? = null,
    val constraintMessage: String? = null,
)

@Serializable
internal data class DraftChoiceDto(
    val code: String? = null,
    val label: String? = null,
)

@Serializable
internal data class DraftRuleDto(
    val id: String? = null,
    val condition: String? = null,
    val message: String? = null,
    val severity: String? = null,
)

@Serializable
internal data class DraftRulesDto(
    val rules: List<DraftRuleDto> = emptyList(),
)
