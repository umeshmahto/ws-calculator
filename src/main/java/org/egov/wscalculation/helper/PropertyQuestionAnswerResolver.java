package org.egov.wscalculation.helper;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves property-specific answers using stable questionCode values.
 *
 * Legacy sibling fields (numberOfDwellingUnits, numberOfBeds, numberOfRooms,
 * numberOfStudents, numberOfStaff, etc.) are deliberately ignored.
 */
public final class PropertyQuestionAnswerResolver {

    public static final String NUMBER_OF_DWELLING_UNITS = "numberOfDwellingUnits";
    public static final String TOTAL_STRENGTH_INCLUDING_STAFF_AND_STUDENTS = "totalStrengthIncludingStaffAndStudents";
    public static final String TOTAL_STRENGTH = "totalStrength";
    public static final String NUMBER_OF_BEDS = "numberOfBeds";
    public static final String NUMBER_OF_ROOMS = "numberOfRooms";
    public static final String PREMISES_HAS_RESIDENTIAL_UNITS = "PREMISES_HAS_RESIDENTIAL_UNITS";

    private PropertyQuestionAnswerResolver() {
    }

    /**
     * Returns all supported numeric answers as normalized calculation variables.
     * Unknown question codes are ignored here (they may be non-calculation form
     * questions); configured questions are separately validated by
     * validateRequiredQuestions.
     */
    public static Map<String, BigDecimal> extractNumericAnswers(Map<String, Object> additionalDetails) {
        Map<String, String> answers = extractAnswers(additionalDetails);
        Map<String, BigDecimal> values = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : answers.entrySet()) {
            String variable = calculationVariable(entry.getKey());
            if (variable == null) {
                continue;
            }
            BigDecimal value = parseNumericAnswer(entry.getValue(), entry.getKey(), variable);
            values.put(variable, value);
        }
        return values;
    }

    /** Returns the raw answer for a stable questionCode, or null when absent. */
    public static String getAnswer(Map<String, Object> additionalDetails, String questionCode) {
        if (questionCode == null || questionCode.trim().isEmpty()) {
            return null;
        }
        String normalizedCode = normalizeCode(questionCode);
        String questionAnswer = extractAnswers(additionalDetails).get(normalizedCode);
        if (questionAnswer != null || additionalDetails == null) {
            return questionAnswer;
        }

        // Some integrations persist the area as a named numeric attribute rather
        // than inside questions[]. Support both representations for the C-4 OPD
        // area, while extractContextVariablesForNormsV2 detects conflicting values.
        if ("OPDAREA".equals(normalizedCode) || "OPDEARMARKEDAREA".equals(normalizedCode)
                || "OPDBUILTUPAREA".equals(normalizedCode)) {
            Object opdArea = additionalDetails.containsKey("opdArea") ? additionalDetails.get("opdArea")
                    : (additionalDetails.containsKey("opd_area") ? additionalDetails.get("opd_area")
                    : additionalDetails.get("opdEarmarkedArea"));
            return opdArea == null ? null : opdArea.toString().trim();
        }
        if (!normalizeCode(PREMISES_HAS_RESIDENTIAL_UNITS).equals(normalizedCode)) {
            return null;
        }

        Object suppliedCode = additionalDetails.get("categoryTypeSelectionQuestionCode");
        if (suppliedCode != null && !normalizedCode.equals(normalizeCode(suppliedCode.toString()))) {
            throw new IllegalArgumentException("categoryTypeSelectionQuestionCode does not match configured questionCode '"
                    + questionCode + "'.");
        }
        Object suppliedAnswer = additionalDetails.get("categoryTypeSelectionAnswer");
        return suppliedAnswer == null ? null : suppliedAnswer.toString().trim();
    }

    /** Returns a numeric answer for a stable questionCode, or null when absent. */
    public static BigDecimal getNumericAnswer(Map<String, Object> additionalDetails, String questionCode) {
        String answer = getAnswer(additionalDetails, questionCode);
        if (answer == null || answer.trim().isEmpty()) {
            return null;
        }
        String variable = calculationVariable(normalizeCode(questionCode));
        return parseNumericAnswer(answer, questionCode, variable == null ? questionCode : variable);
    }

    /**
     * Every stable question code listed by PropertyType2.questions is mandatory.
     * The MDMS contract is a plain array of string codes; no per-question
     * required flag or optional question object is supported.
     */
    public static void validateRequiredQuestions(Map<String, Object> additionalDetails,
            Object configuredQuestions, String propertyTypeCode) {
        if (!(configuredQuestions instanceof Iterable<?>)) {
            throw new IllegalStateException("PropertyType2.questions must be an array of stable question codes for property type '"
                    + propertyTypeCode + "'. Use [] when no questions are required.");
        }
        for (Object configuredQuestion : (Iterable<?>) configuredQuestions) {
            String questionCode = questionCodeFromDefinition(configuredQuestion);
            if (questionCode == null || questionCode.trim().isEmpty()) {
                throw new IllegalStateException("PropertyType2.questions contains an empty/non-coded question for property type '"
                        + propertyTypeCode + "'. Store stable question codes, not display labels.");
            }
            String answer = getAnswer(additionalDetails, questionCode);
            if (answer == null || answer.trim().isEmpty()) {
                if ("OPDAREA".equals(normalizeCode(questionCode))
                        || "OPDEARMARKEDAREA".equals(normalizeCode(questionCode))
                        || "OPDBUILTUPAREA".equals(normalizeCode(questionCode))) {
                    throw new IllegalStateException("C-4 requires the OPD-earmarked area in square metres. "
                            + "Persist it on the authoritative Property Service record as "
                            + "property.additionalDetails.opdArea or "
                            + "property.additionalDetails.questions[{questionCode:'opdArea', answer:'...'}]. "
                            + "A value of 0 is valid only when the sanctioned plan has no separately earmarked OPD area. "
                            + "A value sent only in WaterConnection.additionalDetails is not used by IFC calculation.");
                }
                throw new IllegalStateException("Required property question answer is missing. propertyType='"
                        + propertyTypeCode + "', questionCode='" + questionCode + "'.");
            }
            String variable = calculationVariable(questionCode);
            if (variable != null) {
                parseNumericAnswer(answer, questionCode, variable);
            }
        }
    }

    /**
     * Validates conditional Domestic/Non-Domestic selection against the
     * questionCode-driven categoryTypeSelectionRule in PropertyType2.
     */
    @SuppressWarnings("unchecked")
    public static void validateCategoryTypeSelection(Map<String, Object> additionalDetails,
            Map<String, Object> propertyTypeEntry, String selectedCategoryType) {
        if (propertyTypeEntry == null || !(propertyTypeEntry.get("categoryTypeSelectionRule") instanceof Map<?, ?>)) {
            return;
        }
        Map<String, Object> selectionRule = (Map<String, Object>) propertyTypeEntry.get("categoryTypeSelectionRule");
        Object rawCode = selectionRule.get("questionCode");
        String questionCode = rawCode == null ? null : rawCode.toString().trim();
        if (questionCode == null || questionCode.isEmpty()) {
            throw new IllegalStateException("PropertyType2.categoryTypeSelectionRule is missing questionCode for property type '"
                    + propertyTypeEntry.get("code") + "'.");
        }
        String answer = getAnswer(additionalDetails, questionCode);
        if (answer == null || answer.trim().isEmpty()) {
            throw new IllegalStateException("Required category-selection answer is missing. propertyType='"
                    + propertyTypeEntry.get("code") + "', questionCode='" + questionCode + "'.");
        }

        Object rawRules = selectionRule.get("rules");
        if (!(rawRules instanceof Iterable<?>)) {
            throw new IllegalStateException("PropertyType2.categoryTypeSelectionRule.rules is missing for questionCode '"
                    + questionCode + "'.");
        }
        String expectedCategoryType = null;
        for (Object rawRule : (Iterable<?>) rawRules) {
            if (!(rawRule instanceof Map<?, ?>)) continue;
            Map<?, ?> rule = (Map<?, ?>) rawRule;
            Object ruleAnswer = rule.get("answer");
            if (ruleAnswer != null && ruleAnswer.toString().trim().equalsIgnoreCase(answer.trim())) {
                Object category = rule.get("categoryType");
                expectedCategoryType = category == null ? null : category.toString().trim();
                break;
            }
        }
        if (expectedCategoryType == null) {
            throw new IllegalStateException("Answer '" + answer + "' is not configured for questionCode '"
                    + questionCode + "' on property type '" + propertyTypeEntry.get("code") + "'.");
        }
        if (selectedCategoryType == null || !normalizeCategory(selectedCategoryType).equals(normalizeCategory(expectedCategoryType))) {
            throw new IllegalStateException("categoryType does not match the question answer. propertyType='"
                    + propertyTypeEntry.get("code") + "', questionCode='" + questionCode + "', answer='" + answer
                    + "', expectedCategoryType='" + expectedCategoryType + "', selectedCategoryType='"
                    + selectedCategoryType + "'.");
        }
    }

    /**
     * Builds a unique questionCode -> answer map. A label-only legacy item is
     * rejected instead of attempting language-dependent matching.
     */
    private static Map<String, String> extractAnswers(Map<String, Object> additionalDetails) {
        if (additionalDetails == null) {
            return Collections.emptyMap();
        }
        Object rawQuestions = additionalDetails.get("questions");
        if (rawQuestions == null) {
            return Collections.emptyMap();
        }
        if (!(rawQuestions instanceof Iterable<?>)) {
            throw new IllegalArgumentException("additionalDetails.questions must be an array of questionCode/answer objects.");
        }

        Map<String, String> answers = new LinkedHashMap<>();
        for (Object rawQuestion : (Iterable<?>) rawQuestions) {
            if (!(rawQuestion instanceof Map<?, ?>)) {
                throw new IllegalArgumentException("Each additionalDetails.questions item must contain questionCode and answer.");
            }
            Map<?, ?> item = (Map<?, ?>) rawQuestion;
            String rawCode = resolveQuestionCode(item);
            if (rawCode == null || rawCode.trim().isEmpty()) {
                throw new IllegalArgumentException("Each property question answer must contain questionCode, or a stable code in the question field. Display labels are not identifiers.");
            }
            String code = normalizeCode(rawCode);
            Object rawAnswer = item.get("answer");
            String answer = rawAnswer == null ? null : rawAnswer.toString().trim();
            if (answers.containsKey(code)) {
                String previous = answers.get(code);
                if (previous == null ? answer != null : !previous.equals(answer)) {
                    throw new IllegalArgumentException("Conflicting answers were supplied for questionCode '" + rawCode + "'.");
                }
                throw new IllegalArgumentException("Duplicate answer supplied for questionCode '" + rawCode + "'.");
            }
            answers.put(code, answer);
        }
        return answers;
    }

    private static String resolveQuestionCode(Map<?, ?> item) {
        Object rawCode = item.get("questionCode");
        if (rawCode != null && !rawCode.toString().trim().isEmpty()) {
            return rawCode.toString().trim();
        }

        Object rawQuestion = item.get("question");
        if (rawQuestion == null) {
            return null;
        }

        String candidate = rawQuestion.toString().trim();
        if (candidate.matches("[A-Za-z][A-Za-z0-9_]*")) {
            return candidate;
        }
        return null;
    }

    private static String questionCodeFromDefinition(Object definition) {
        if (!(definition instanceof String)) {
            throw new IllegalStateException("PropertyType2.questions must contain plain string question codes. "
                    + "Do not configure question objects or per-question required flags.");
        }
        String code = ((String) definition).trim();
        if (!code.matches("[A-Za-z][A-Za-z0-9_]*")) {
            throw new IllegalStateException("PropertyType2.questions must contain stable question codes, not display labels: '"
                    + code + "'.");
        }
        return code;
    }

    private static String calculationVariable(String normalizedCode) {
        switch (normalizeCode(normalizedCode)) {
            case "NUMBEROFDWELLINGUNITS":
                return "total_du";
            case "NUMBEROFBEDS":
                return "sanctioned_beds";
            case "NUMBEROFROOMS":
                return "total_rooms";
            case "TOTALSTRENGTHINCLUDINGSTAFFANDSTUDENTS":
            case "TOTALSTRENGTHINCLUDINGSTUDENTSANDSTAFFOFBOTHSHIFTS":
                return "total_strength_including_staff_and_students";
            case "TOTALSTRENGTH":
                return "total_strength";
            case "NUMBEROFSTUDENTS":
            case "TOTALSTUDENTS":
                return "total_students";
            case "NUMBEROFSTAFF":
            case "TOTALSTAFF":
                return "total_staff";
            case "NUMBEROFSEATS":
            case "TOTALSEATS":
                return "total_seats";
            case "OPDAREA":
            case "OPDEARMARKEDAREA":
            case "OPDBUILTUPAREA":
                return "opd_area";
            default:
                return null;
        }
    }

    private static BigDecimal parseNumericAnswer(String rawAnswer, String questionCode, String variable) {
        String raw = rawAnswer == null ? "" : rawAnswer.trim().replace(",", "");
        final BigDecimal parsed;
        try {
            parsed = new BigDecimal(raw);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Answer for questionCode '" + questionCode
                    + "' must be numeric; received '" + rawAnswer + "'.", ex);
        }
        if (parsed.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Answer for questionCode '" + questionCode + "' cannot be negative.");
        }
        if ("opd_area".equals(variable)) {
            return parsed;
        }
        if (parsed.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException("Answer for count questionCode '" + questionCode
                    + "' must be a whole number; received '" + rawAnswer + "'.");
        }
        return parsed;
    }

    private static String normalizeCode(String value) {
        return value == null ? "" : value.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
    }

    private static String normalizeCategory(String value) {
        return value == null ? "" : value.replaceAll("[^A-Za-z]", "").toUpperCase(Locale.ROOT);
    }
}
