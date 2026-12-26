package com.dt124.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PiiAnonymizerTest {

    @Test
    void anonymizesEmailsUrlsIpsAndNames() {
        String input = "From: John Smith <john.smith@example.com> http://evil.example/login 192.0.2.44";
        String result = PiiAnonymizer.anonymizeText(input);

        assertFalse(result.contains("john.smith@example.com"));
        assertFalse(result.contains("http://evil.example/login"));
        assertFalse(result.contains("192.0.2.44"));
        assertFalse(result.contains("John Smith"));
        assertTrue(result.contains("anon-"));
    }

    @Test
    void isDeterministic() {
        assertEquals(PiiAnonymizer.anonymizeEmail("a@b.com"), PiiAnonymizer.anonymizeEmail("a@b.com"));
        assertTrue(PiiAnonymizer.anonymizeEmail("a@b.com").startsWith("anon-"));
        assertTrue(PiiAnonymizer.anonymizeSubject("hello").startsWith("subject-"));
    }
}
