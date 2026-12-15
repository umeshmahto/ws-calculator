package org.egov.wscalculation.helper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import org.egov.wscalculation.web.models.Property;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class PropertyContextExtractorTest {

    @Test
    void readsDedicatedOpdAreaAndMarksItAsProvided() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("demandNormCode", "C-4");
        details.put("opdArea", new BigDecimal("125.5"));
        Property property = new Property();
        property.setAdditionalDetails(details);

        Map<String, BigDecimal> context = new PropertyContextExtractor(new ObjectMapper())
                .extractContextVariablesForNormsV2(property);

        assertEquals(new BigDecimal("125.5"), context.get("opd_area"));
        assertEquals(BigDecimal.ONE, context.get("opd_area_provided"));
    }
    @Test
    void c4BuiltUpAreaDoesNotFallbackToSuperBuiltUpArea() {
        Property property = new Property();
        property.setSuperBuiltUpArea(new BigDecimal("1500"));
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("opdArea", BigDecimal.ZERO);
        property.setAdditionalDetails(details);

        Map<String, BigDecimal> context = new PropertyContextExtractor(new ObjectMapper())
                .extractContextVariablesForNormsV2(property);

        assertEquals(BigDecimal.ZERO, context.get("c4_built_up_area"));
        assertEquals(new BigDecimal("1500"), context.get("built_up_area"));
    }


    @Test
    void extractsBuiltUpAreaAndAllNewPropertyType2QuestionVariables() {
        Map<String, Object> q1 = new LinkedHashMap<>();
        q1.put("questionCode", "numberOfDwellingUnits");
        q1.put("answer", "3");
        Map<String, Object> q2 = new LinkedHashMap<>();
        q2.put("questionCode", "numberOfRooms");
        q2.put("answer", "25");
        Map<String, Object> q3 = new LinkedHashMap<>();
        q3.put("questionCode", "numberOfBeds");
        q3.put("answer", "40");
        Map<String, Object> q4 = new LinkedHashMap<>();
        q4.put("questionCode", "totalStrength");
        q4.put("answer", "60");
        Map<String, Object> q5 = new LinkedHashMap<>();
        q5.put("questionCode", "totalStrengthIncludingStaffAndStudents");
        q5.put("answer", "500");

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("builtUpArea", new BigDecimal("1200"));
        details.put("questions", java.util.Arrays.asList(q1, q2, q3, q4, q5));

        Property property = new Property();
        property.setLandArea(1500.0);
        property.setAdditionalDetails(details);

        Map<String, BigDecimal> context = new PropertyContextExtractor(new ObjectMapper())
                .extractContextVariablesForNormsV2(property);

        assertEquals(new BigDecimal("1200"), context.get("built_up_area"));
        assertEquals(new BigDecimal("1500.0"), context.get("plot_area"));
        assertEquals(new BigDecimal("3"), context.get("total_du"));
        assertEquals(new BigDecimal("25"), context.get("total_rooms"));
        assertEquals(new BigDecimal("40"), context.get("sanctioned_beds"));
        assertEquals(new BigDecimal("60"), context.get("total_strength"));
        assertEquals(new BigDecimal("500"), context.get("total_strength_including_staff_and_students"));
    }
}
