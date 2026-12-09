package com.agentgate.agentgate.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RedactorTest {

    private static final Map<String, Object> PROFILE = Map.of(
            "email", "rahim@example.com",
            "phone", "Call +8801712345678 or 01812-345678",
            "nid", "1990123456789",
            "nested", List.of(Map.of("contact", "karim@shop.com.bd")),
            "orderCount", 12);

    @Test
    @SuppressWarnings("unchecked")
    void publicClearanceRedactsEverything() {
        Map<String, Object> out = (Map<String, Object>) Redactor.redact(PROFILE, Clearance.PUBLIC);
        assertEquals(Redactor.EMAIL_MASK, out.get("email"));
        assertEquals("Call " + Redactor.PHONE_MASK + " or " + Redactor.PHONE_MASK, out.get("phone"));
        assertEquals(Redactor.NID_MASK, out.get("nid"));
        assertEquals(Redactor.EMAIL_MASK,
                ((Map<String, Object>) ((List<Object>) out.get("nested")).get(0)).get("contact"));
        assertEquals(12, out.get("orderCount"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void internalClearanceRedactsOnlyNationalId() {
        Map<String, Object> out = (Map<String, Object>) Redactor.redact(PROFILE, Clearance.INTERNAL);
        assertEquals("rahim@example.com", out.get("email"));
        assertEquals("Call +8801712345678 or 01812-345678", out.get("phone"));
        assertEquals(Redactor.NID_MASK, out.get("nid"));
    }

    @Test
    void confidentialClearanceSeesEverything() {
        assertEquals(PROFILE, Redactor.redact(PROFILE, Clearance.CONFIDENTIAL));
    }

    @Test
    void seventeenAndTenDigitNationalIdsAreRedacted() {
        assertEquals("id " + Redactor.NID_MASK, Redactor.redactText("id 19901234567890123", Clearance.INTERNAL));
        assertEquals("id " + Redactor.NID_MASK, Redactor.redactText("id 1234567890", Clearance.INTERNAL));
        assertEquals("order 12345", Redactor.redactText("order 12345", Clearance.PUBLIC));
    }
}
