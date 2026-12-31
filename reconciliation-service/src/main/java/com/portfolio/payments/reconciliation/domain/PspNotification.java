package com.portfolio.payments.reconciliation.domain;

import java.time.OffsetDateTime;

public record PspNotification(long id, String pspReference, String originalReference, String merchantReference,
                              String eventCode, boolean success, long amountMinor, String currency,
                              String reason, OffsetDateTime eventDate, OffsetDateTime receivedAt) {}
