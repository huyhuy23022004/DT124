package com.dt124.ml;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeatureSchemaExpandedTest {

    @Test
    void legacySchemaStaysAtThirtyAndExpandedAddsFifteen() {
        assertEquals(30, FeatureSchema.ALL.size());
        assertEquals(45, FeatureSchema.EXPANDED.size());
        assertTrue(FeatureSchema.EXPANDED.containsAll(FeatureSchema.ALL));
        for (String feature : FeatureSchema.TYPOSQUAT) {
            assertTrue(FeatureSchema.EXPANDED.contains(feature));
        }
        for (String feature : FeatureSchema.NLP) {
            assertTrue(FeatureSchema.EXPANDED.contains(feature));
        }
        assertEquals(35, FeatureSchema.allExceptExpanded(FeatureSchema.HEADER_AUTH).size());
    }

    @Test
    void schemaDoesNotContainTemporalYearOrDateFeature() {
        for (String feature : FeatureSchema.EXPANDED) {
            assertTrue(!feature.equalsIgnoreCase("Year"), "Year must not leak into the schema");
            assertTrue(!feature.equalsIgnoreCase("Date"), "Date must not leak into the schema");
        }
    }
}
