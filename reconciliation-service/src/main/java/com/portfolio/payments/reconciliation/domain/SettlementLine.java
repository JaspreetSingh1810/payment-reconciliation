package com.portfolio.payments.reconciliation.domain;

import java.time.LocalDate;

public record SettlementLine(long id, LocalDate batchDate, String merchantReference, String pspReference,
                             String recordType, long grossMinor, long feeMinor, String currency) {}
