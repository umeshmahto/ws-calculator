package org.egov.wscalculation.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PropertyQuestionAnswerResolverTest {

    @Test
    void resolvesDwellingUnitsOnlyFromQuestionCodeAnswer() {
        Map<String, Object> details = details(
                question("numberOfDwellingUnits", "2"));
        // Deprecated field is deliberately different and must be ignored.
        details.put("numberOfDwellingUnits", "99");

        Map<String, BigDecimal> values = PropertyQuestionAnswerResolver.extractNumericAnswers(details);

        assertEquals(new BigDecimal("2"), values.get("total_du"));
    }

    @Test
    void acceptsStableCodeInCurrentUiQuestionProperty() {
        Map<String, Object> question = new LinkedHashMap<>();
        question.put("answer", "760");
        question.put("question", "totalStrengthIncludingStaffAndStudents");
        Map<String, Object> details = details(question);

        Map<String, BigDecimal> values = PropertyQuestionAnswerResolver.extractNumericAnswers(details);

        assertEquals(new BigDecimal("760"),
                values.get("total_strength_including_staff_and_students"));
        PropertyQuestionAnswerResolver.validateRequiredQuestions(details,
                Arrays.asList("totalStrengthIncludingStaffAndStudents"), "College");
    }

    @Test
    void canonicalQuestionCodeTakesPrecedenceOverLocalizedQuestionLabel() {
        Map<String, Object> question = new LinkedHashMap<>();
        question.put("answer", "2");
        question.put("questionCode", "numberOfDwellingUnits");
        question.put("question", "Number of dwelling units");
        Map<String, Object> details = details(question);

        Map<String, BigDecimal> values = PropertyQuestionAnswerResolver.extractNumericAnswers(details);

        assertEquals(new BigDecimal("2"), values.get("total_du"));
    }

    @Test
    void doesNotResolveAnAnswerFromLocalizedDisplayText() {
        Map<String, Object> legacy = new LinkedHashMap<>();
        legacy.put("question", "Number of dwelling units");
        legacy.put("answer", "2");
        Map<String, Object> details = details(legacy);

        assertThrows(IllegalArgumentException.class,
                () -> PropertyQuestionAnswerResolver.extractNumericAnswers(details));
    }

    @Test
    void mapsBedsRoomsAndSchoolStrengthByStableCodes() {
        Map<String, Object> details = details(
                question("numberOfBeds", "30"),
                question("numberOfRooms", "12"),
                question("totalStrengthIncludingStaffAndStudents", "250"),
                question("totalStrength", "75"));

        Map<String, BigDecimal> values = PropertyQuestionAnswerResolver.extractNumericAnswers(details);

        assertEquals(new BigDecimal("30"), values.get("sanctioned_beds"));
        assertEquals(new BigDecimal("12"), values.get("total_rooms"));
        assertEquals(new BigDecimal("250"), values.get("total_strength_including_staff_and_students"));
        assertEquals(new BigDecimal("75"), values.get("total_strength"));
    }

    @Test
    void configuredQuestionMustHaveAnAnswer() {
        Map<String, Object> details = details(question("numberOfRooms", "10"));
        List<String> configured = Arrays.asList("numberOfDwellingUnits");

        assertThrows(IllegalStateException.class,
                () -> PropertyQuestionAnswerResolver.validateRequiredQuestions(details, configured, "ApartmentComplex"));
    }

    @Test
    void everyListedQuestionCodeIsRequiredAndQuestionObjectsAreRejected() {
        Map<String, Object> missingAnswerDetails = details();
        assertThrows(IllegalStateException.class,
                () -> PropertyQuestionAnswerResolver.validateRequiredQuestions(
                        missingAnswerDetails, Arrays.asList("numberOfBeds"), "Hospital"));

        Map<String, Object> validDetails = details(question("numberOfBeds", "30"));
        PropertyQuestionAnswerResolver.validateRequiredQuestions(
                validDetails, Arrays.asList("numberOfBeds"), "Hospital");

        Map<String, Object> questionObject = new LinkedHashMap<>();
        questionObject.put("questionCode", "numberOfBeds");
        questionObject.put("required", false);
        assertThrows(IllegalStateException.class,
                () -> PropertyQuestionAnswerResolver.validateRequiredQuestions(
                        validDetails, Arrays.asList(questionObject), "Hospital"));
    }

    @Test
    void mapsOpdAreaAndSeatQuestionsFromStableCodes() {
        Map<String, Object> details = details(
                question("opdArea", "125.5"),
                question("numberOfSeats", "40"));

        Map<String, BigDecimal> values = PropertyQuestionAnswerResolver.extractNumericAnswers(details);

        assertEquals(new BigDecimal("125.5"), values.get("opd_area"));
        assertEquals(new BigDecimal("40"), values.get("total_seats"));
    }

    @Test
    void directOpdAreaSatisfiesConfiguredQuestionAndIsStillNumericValidated() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("opdArea", new BigDecimal("125.5"));

        PropertyQuestionAnswerResolver.validateRequiredQuestions(
                details, Arrays.asList("opdArea"), "Hospital");
        assertEquals("125.5", PropertyQuestionAnswerResolver.getAnswer(details, "opdArea"));
    }

    @Test
    void categorySelectionAcceptsDedicatedSiblingAnswerWhenQuestionListIsNotSent() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("categoryTypeSelectionQuestionCode", "PREMISES_HAS_RESIDENTIAL_UNITS");
        details.put("categoryTypeSelectionAnswer", "NO");
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("questionCode", "PREMISES_HAS_RESIDENTIAL_UNITS");
        rule.put("rules", Arrays.asList(rule("YES", "Domestic"), rule("NO", "Non-Domestic")));
        Map<String, Object> propertyType = new LinkedHashMap<>();
        propertyType.put("code", "StationaryShop");
        propertyType.put("categoryTypeSelectionRule", rule);

        PropertyQuestionAnswerResolver.validateCategoryTypeSelection(details, propertyType, "Non-Domestic");
    }

    @Test
    void rejectsMismatchedConditionalQuestionCodeInSiblingPayload() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("categoryTypeSelectionQuestionCode", "SOME_OTHER_QUESTION");
        details.put("categoryTypeSelectionAnswer", "NO");
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("questionCode", "PREMISES_HAS_RESIDENTIAL_UNITS");
        rule.put("rules", Arrays.asList(rule("YES", "Domestic"), rule("NO", "Non-Domestic")));
        Map<String, Object> propertyType = new LinkedHashMap<>();
        propertyType.put("code", "StationaryShop");
        propertyType.put("categoryTypeSelectionRule", rule);

        assertThrows(IllegalArgumentException.class,
                () -> PropertyQuestionAnswerResolver.validateCategoryTypeSelection(details, propertyType, "Non-Domestic"));
    }

    @Test
    void categorySelectionIsResolvedByQuestionCodeAndAnswer() {
        Map<String, Object> details = details(question("PREMISES_HAS_RESIDENTIAL_UNITS", "NO"));
        details.put("categoryType", "Non-Domestic");

        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("questionCode", "PREMISES_HAS_RESIDENTIAL_UNITS");
        rule.put("rules", Arrays.asList(
                rule("YES", "Domestic"), rule("NO", "Non-Domestic")));
        Map<String, Object> propertyType = new LinkedHashMap<>();
        propertyType.put("code", "KiranaGroceryShop");
        propertyType.put("categoryTypeSelectionRule", rule);

        PropertyQuestionAnswerResolver.validateCategoryTypeSelection(details, propertyType, "Non-Domestic");
        assertThrows(IllegalStateException.class,
                () -> PropertyQuestionAnswerResolver.validateCategoryTypeSelection(details, propertyType, "Domestic"));
    }

    private Map<String, Object> details(Map<String, Object>... questionAnswers) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("questions", Arrays.asList(questionAnswers));
        return details;
    }

    private Map<String, Object> question(String code, String answer) {
        Map<String, Object> question = new LinkedHashMap<>();
        question.put("questionCode", code);
        question.put("answer", answer);
        return question;
    }

    private Map<String, Object> rule(String answer, String categoryType) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("answer", answer);
        rule.put("categoryType", categoryType);
        return rule;
    }
}
