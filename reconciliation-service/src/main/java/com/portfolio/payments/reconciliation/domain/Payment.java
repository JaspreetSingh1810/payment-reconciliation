package com.portfolio.payments.reconciliation.domain;

import java.time.OffsetDateTime;

/** The POS ledger entry for one order. */
public record Payment(String merchantReference, String storeId, String pspReference, long amountMinor,
                      String currency, String status, OffsetDateTime capturedAt, OffsetDateTime updatedAt) {}
