package com.portfolio.payments.webhook;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.payments.webhook.AdyenNotification.Amount;
import com.portfolio.payments.webhook.AdyenNotification.NotificationRequestItem;
import java.time.OffsetDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AdyenHmacValidatorTest {

    static final String KEY = "7741F5CB712DC3C81A2AF4D7348D011FCECDC0440C4ABEB4444AD1360284B038";
    final AdyenHmacValidator validator = new AdyenHmacValidator(KEY);

    static NotificationRequestItem item(long value, String signature) {
        return new NotificationRequestItem(signature == null ? null : Map.of("hmacSignature", signature),
                new Amount("INR", value), "REFUND", OffsetDateTime.parse("2026-12-26T10:15:00+05:30"),
                "RetailStoresIN", "ORD-1001", "PSP-1001", "PSP-1001R", null, "true");
    }

    @Test
    void signingStringFollowsAdyensFieldOrder() {
        assertThat(AdyenHmacValidator.signingString(item(129900, null)))
                .isEqualTo("PSP-1001R:PSP-1001:RetailStoresIN:ORD-1001:129900:INR:REFUND:true");
    }

    @Test
    void acceptsACorrectSignature() {
        String sig = validator.sign(item(129900, null));
        assertThat(validator.isValid(item(129900, sig))).isTrue();
    }

    @Test
    void rejectsATamperedAmount() {
        String sig = validator.sign(item(129900, null));
        assertThat(validator.isValid(item(1, sig))).isFalse();
    }

    @Test
    void rejectsAMissingSignature() {
        assertThat(validator.isValid(item(129900, null))).isFalse();
    }
}
