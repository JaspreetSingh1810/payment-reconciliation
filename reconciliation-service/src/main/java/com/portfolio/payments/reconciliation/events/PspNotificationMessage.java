package com.portfolio.payments.reconciliation.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.OffsetDateTime;

/** The provider-neutral message webhook-service publishes. Unknown fields are ignored, so it can grow. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PspNotificationMessage(String psp, String pspReference, String originalReference,
                                     String merchantReference, String eventCode, boolean success,
                                     long amountMinor, String currency, String reason, OffsetDateTime eventDate) {}
