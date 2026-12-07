package dev.fieldnote.engine.templates

import dev.fieldnote.engine.model.Severity
import dev.fieldnote.engine.model.Survey
import dev.fieldnote.engine.model.SurveySettings
import dev.fieldnote.engine.templates.SurveyDsl.consent
import dev.fieldnote.engine.templates.SurveyDsl.date
import dev.fieldnote.engine.templates.SurveyDsl.decimal
import dev.fieldnote.engine.templates.SurveyDsl.integer
import dev.fieldnote.engine.templates.SurveyDsl.longText
import dev.fieldnote.engine.templates.SurveyDsl.multiple
import dev.fieldnote.engine.templates.SurveyDsl.rule
import dev.fieldnote.engine.templates.SurveyDsl.satisfaction
import dev.fieldnote.engine.templates.SurveyDsl.section
import dev.fieldnote.engine.templates.SurveyDsl.single
import dev.fieldnote.engine.templates.SurveyDsl.text
import dev.fieldnote.engine.templates.SurveyDsl.yesNo

/** The starting points offered when creating a survey without AI. */
public enum class SurveyTemplate(
    public val title: String,
    public val summary: String,
) {
    /** Living conditions survey; contains a deliberate contradiction rule for the walkthrough. */
    Household(
        "Household survey",
        "Household size, water, phones and services, with an age/marriage contradiction check"
    ),

    /** Customer satisfaction after a visit. */
    Customer("Customer survey", "Visit details, a satisfaction grid and likelihood to recommend"),

    /** Basic health screening with measurements. */
    HealthScreening("Health screening", "Age, sex, weight, height, blood pressure and symptoms with range checks"),
}

/** Builds surveys from [SurveyTemplate]s. */
public object SurveyTemplates {
    private const val STANDARD_CONSENT =
        "Read aloud: We are collecting information for a research study. Taking part is voluntary, you can " +
            "skip any question or stop at any time, and your answers are kept confidential. Do you agree to take part?"

    /** Creates a fresh survey from [template] with the given [id]. */
    public fun create(template: SurveyTemplate, id: String): Survey = when (template) {
        SurveyTemplate.Household -> household(id)
        SurveyTemplate.Customer -> customer(id)
        SurveyTemplate.HealthScreening -> healthScreening(id)
    }

    /** The bundled sample used in the README walkthrough. */
    public fun sample(): Survey = household("household_sample")

    private fun household(id: String) = Survey(
        id = id,
        title = "Household living conditions",
        description = "A short household survey about living conditions and satisfaction with local services.",
        sections = listOf(
            section("intro", "Consent", consent(STANDARD_CONSENT)),
            section(
                "respondent",
                "About the respondent",
                text("respondent_id", "Respondent ID", hint = "Copy it from the household list, for example H-014"),
                integer("age", "How old are you?", min = 12.0, max = 110.0, hint = "Age in completed years"),
                single(
                    "gender",
                    "Gender",
                    "female" to "Female",
                    "male" to "Male",
                    "other" to "Other",
                    "no_answer" to "Prefers not to say"
                ),
                single(
                    "marital_status",
                    "What is your marital status?",
                    "never_married" to "Never married",
                    "married_lt5" to "Married, less than 5 years",
                    "married_5_19" to "Married, 5 to 19 years",
                    "married_20y" to "Married, 20 years or more",
                    "widowed" to "Widowed",
                    "divorced" to "Divorced or separated",
                ),
            ),
            section(
                "household",
                "The household",
                integer(
                    "household_size",
                    "How many people live in this household, including you?",
                    min = 1.0,
                    max = 30.0
                ),
                integer("children_under_5", "How many of them are children under 5?", min = 0.0, max = 20.0)
                    .copy(
                        constraint = ". < household_size",
                        constraintMessage = "Must be fewer than the household size"
                    ),
                single(
                    "water_source",
                    "What is the main source of drinking water?",
                    "piped" to "Piped into the home or yard",
                    "borehole" to "Borehole or tube well",
                    "well" to "Protected or unprotected well",
                    "surface" to "River, lake or pond",
                    "vendor" to "Water vendor or bottled water",
                ),
                yesNo("owns_phone", "Does anyone in the household own a mobile phone?"),
                multiple(
                    "phone_types",
                    "Which kinds of phone does the household have?",
                    "basic" to "Basic phone",
                    "smartphone" to "Smartphone",
                    "tablet" to "Tablet",
                    hint = "Select all that apply",
                ).copy(relevantIf = "owns_phone == \"yes\""),
                decimal(
                    "monthly_income",
                    "Approximate monthly household income",
                    min = 0.0,
                    hint = "In local currency. Leave empty if the respondent does not know."
                ).copy(required = false),
            ),
            section(
                "services",
                "Local services",
                satisfaction("sat_water", "How satisfied are you with the water supply?", grid = "services"),
                satisfaction("sat_health", "How satisfied are you with the health clinic?", grid = "services"),
                satisfaction("sat_school", "How satisfied are you with the schools?", grid = "services"),
                satisfaction("sat_roads", "How satisfied are you with the roads?", grid = "services"),
                longText("comments", "Anything else the respondent would like to add?"),
            ),
        ),
        qualityRules = householdRules,
        settings = SurveySettings(
            minDurationSeconds = 180,
            respondentIdQuestion = "respondent_id",
            targetResponses = 100
        ),
    )

    /** Includes the deliberate contradiction rule used in the README walkthrough. */
    private val householdRules = listOf(
        rule(
            "age_vs_marriage",
            "age < 30 && marital_status == \"married_20y\"",
            "Age is {age} but marital status says married for 20 years or more. Please confirm or correct.",
            Severity.Error,
        ),
        rule(
            "large_household_low_income",
            "household_size >= 8 && monthly_income < 50",
            "A household of {household_size} reports a monthly income of only {monthly_income}.",
        ),
    )

    private fun customer(id: String) = Survey(
        id = id,
        title = "Customer experience",
        description = "Satisfaction of customers after a visit.",
        sections = listOf(
            section("intro", "Consent", consent(STANDARD_CONSENT)),
            section(
                "visit",
                "The visit",
                date("visit_date", "When did you last visit?"),
                multiple(
                    "visit_purpose",
                    "What did you come for?",
                    "buy" to "To buy something",
                    "service" to "For a service or repair",
                    "info" to "To ask for information",
                    "other" to "Other",
                    hint = "Select all that apply"
                ),
                integer("visits_per_month", "How many times a month do you usually visit?", min = 0.0, max = 60.0),
            ),
            section(
                "satisfaction",
                "Satisfaction",
                satisfaction("sat_staff", "How satisfied were you with the staff?", grid = "experience"),
                satisfaction("sat_speed", "How satisfied were you with the waiting time?", grid = "experience"),
                satisfaction("sat_price", "How satisfied were you with the prices?", grid = "experience"),
                satisfaction("sat_overall", "Overall, how satisfied were you?", grid = "experience"),
                integer(
                    "recommend",
                    "How likely are you to recommend us to a friend, from 0 to 10?",
                    min = 0.0,
                    max = 10.0
                ),
                longText("improve", "What one thing should we improve?"),
            ),
        ),
        qualityRules = listOf(
            rule(
                "recommend_vs_satisfaction",
                "recommend >= 9 && sat_overall == \"1\"",
                "Very likely to recommend ({recommend} of 10) but very dissatisfied overall. Please confirm.",
            ),
        ),
        settings = SurveySettings(minDurationSeconds = 90, targetResponses = 200),
    )

    private fun healthScreening(id: String) = Survey(
        id = id,
        title = "Health screening",
        description = "Basic adult health screening with measurements.",
        sections = listOf(
            section("intro", "Consent", consent(STANDARD_CONSENT)),
            section(
                "participant",
                "Participant",
                text("participant_id", "Participant ID"),
                integer("age", "Age in years", min = 0.0, max = 120.0),
                single("sex", "Sex", "female" to "Female", "male" to "Male"),
                yesNo("pregnant", "Is the participant pregnant?")
                    .copy(relevantIf = "sex == \"female\" && age >= 12 && age <= 55"),
            ),
            section(
                "measurements",
                "Measurements",
                decimal("weight_kg", "Weight (kg)", min = 2.0, max = 300.0),
                decimal("height_cm", "Height (cm)", min = 40.0, max = 250.0),
                integer("systolic", "Systolic blood pressure (mmHg)", min = 60.0, max = 260.0),
                integer("diastolic", "Diastolic blood pressure (mmHg)", min = 30.0, max = 160.0)
                    .copy(constraint = ". < systolic", constraintMessage = "Diastolic must be lower than systolic"),
            ),
            section(
                "lifestyle",
                "Lifestyle and symptoms",
                yesNo("smokes", "Does the participant smoke?"),
                integer("cigarettes_per_day", "Cigarettes per day", min = 1.0, max = 100.0)
                    .copy(relevantIf = "smokes == \"yes\""),
                multiple(
                    "symptoms",
                    "Symptoms in the last two weeks",
                    "cough" to "Cough",
                    "fever" to "Fever",
                    "fatigue" to "Fatigue",
                    "chest_pain" to "Chest pain",
                    "none" to "None of these"
                )
                    .copy(
                        constraint = "!(selected(., \"none\") && count_selected(.) > 1)",
                        constraintMessage = "\"None of these\" cannot be combined with other symptoms",
                    ),
            ),
        ),
        qualityRules = listOf(
            rule(
                "bp_crisis",
                "systolic >= 180 || diastolic >= 120",
                "Blood pressure {systolic}/{diastolic} is in the crisis range. Re-measure, then confirm.",
                Severity.Error,
            ),
            rule(
                "adult_height",
                "age >= 18 && height_cm < 120",
                "An adult height of {height_cm} cm is unusual. Check the unit was centimetres.",
            ),
            rule(
                "extreme_bmi",
                "weight_kg / ((height_cm / 100) * (height_cm / 100)) > 60",
                "Weight {weight_kg} kg and height {height_cm} cm give a BMI above 60. Check both measurements.",
            ),
        ),
        settings = SurveySettings(
            minDurationSeconds = 150,
            respondentIdQuestion = "participant_id",
            targetResponses = 150
        ),
    )
}
